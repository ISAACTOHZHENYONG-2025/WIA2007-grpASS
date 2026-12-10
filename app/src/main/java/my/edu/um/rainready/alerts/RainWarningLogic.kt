package my.edu.um.rainready.alerts

import com.google.gson.JsonParser
import java.util.Locale

enum class ForecastDecision {
    WARN,
    NO_WARNING,
    MISSING,
}

data class RainInterval(
    val endMs: Long,
    val mm: Double?,
)

data class RainForecastEvaluation(
    val decision: ForecastDecision,
    val maxMm: Double?,
    val eventId: String?,
    val intervals: List<RainInterval>,
    val partial: Boolean,
)

data class TopicSyncPlan(
    val toSubscribe: Set<String>,
    val toUnsubscribe: Set<String>,
)

/**
 * Pure rain-warning, topic-sync, cooldown, and dedupe rules matching `robot/rain-logic.js`
 * and `docs/RAIN_WARNING.md`. Kept free of Android/Firebase imports for JVM unit testing.
 */
object RainWarningLogic {
    const val THRESHOLD_MM = 15.0
    const val HOUR_MS = 60 * 60 * 1000L
    const val COOLDOWN_MS = 60 * 60 * 1000L
    const val ROBOT_GRACE_WINDOW_MS = 5 * 60 * 1000L
    const val CLOCK_SKEW_TOLERANCE_MS = 60_000L
    const val DEDUPE_RETENTION_MS = 24 * 60 * 60 * 1000L

    const val NOTIFICATION_CHANNEL_ID = "rainready_rain_warnings"
    const val NOTIFICATION_TAG = "rain_warning"
    const val NOTIFICATION_ID = 2001

    const val DEFAULT_TITLE = "RainReady · Heavy rain / Hujan lebat"
    const val DEFAULT_BODY_EN =
        "Heavy rain forecast around UM soon. Check conditions before travelling."
    const val DEFAULT_BODY_MS =
        "Hujan lebat diramalkan di sekitar UM tidak lama lagi. Semak keadaan sebelum bergerak."

    val ALL_ZONES: List<String> = (1..10).map { "Z$it" }
    private val ALL_ZONES_SET: Set<String> = ALL_ZONES.toSet()

    fun evaluateForecastJson(json: String, nowMs: Long): RainForecastEvaluation {
        return try {
            val root = JsonParser.parseString(json).asJsonObject
            val hourly = root.getAsJsonObject("hourly")
                ?: return missingEvaluation()
            val timesArray = hourly.getAsJsonArray("time")
                ?: return missingEvaluation()
            val precipArray = hourly.getAsJsonArray("precipitation")
                ?: return missingEvaluation()

            val count = minOf(timesArray.size(), precipArray.size())
            val times = ArrayList<Long>(count)
            val mms = ArrayList<Double?>(count)

            for (i in 0 until count) {
                val timeEl = timesArray[i]
                val endSec = if (timeEl.isJsonPrimitive && timeEl.asJsonPrimitive.isNumber) {
                    timeEl.asLong
                } else {
                    continue
                }
                val mmEl = precipArray[i]
                val mm = if (mmEl.isJsonPrimitive && mmEl.asJsonPrimitive.isNumber) {
                    mmEl.asDouble
                } else {
                    null
                }
                times.add(endSec)
                mms.add(mm)
            }
            evaluateIntervals(times, mms, nowMs)
        } catch (_: Exception) {
            missingEvaluation()
        }
    }

    fun evaluateIntervals(
        timesUnixSec: List<Long>,
        precipitationMm: List<Double?>,
        nowMs: Long,
    ): RainForecastEvaluation {
        val count = minOf(timesUnixSec.size, precipitationMm.size)
        val intervals = ArrayList<RainInterval>()
        for (i in 0 until count) {
            val endMs = timesUnixSec[i] * 1000L
            if (endMs > nowMs && endMs < nowMs + 2 * HOUR_MS) {
                intervals.add(RainInterval(endMs = endMs, mm = precipitationMm[i]))
            }
        }

        val valid = intervals.filter { it.mm != null && it.mm.isFinite() && it.mm >= 0.0 }
        val expected = if (nowMs % HOUR_MS == 0L) 1 else 2
        if (valid.isEmpty()) {
            return RainForecastEvaluation(
                decision = ForecastDecision.MISSING,
                maxMm = null,
                eventId = null,
                intervals = intervals,
                partial = false,
            )
        }

        val maxMm = valid.maxOf { it.mm!! }
        val triggering = valid.filter { it.mm!! > THRESHOLD_MM }
        val eventId = triggering.minOfOrNull { it.endMs }?.let { "rain_${it / 1000L}" }
        val decision = if (eventId != null) ForecastDecision.WARN else ForecastDecision.NO_WARNING

        return RainForecastEvaluation(
            decision = decision,
            maxMm = maxMm,
            eventId = eventId,
            intervals = intervals,
            partial = valid.size < expected,
        )
    }

    /**
     * FR1.2: If no zones are ticked, warnings cover the whole campus (all 10 zones).
     */
    fun effectiveFollowedZones(saved: Set<String>): Set<String> {
        val normalized = saved.asSequence()
            .map { it.trim().uppercase(Locale.ROOT) }
            .filter { it in ALL_ZONES_SET }
            .toSet()
        return normalized.ifEmpty { ALL_ZONES_SET }
    }

    fun topicForZone(zoneId: String): String = "rain_${zoneId.trim().lowercase(Locale.ROOT)}"

    fun computeTopicSyncPlan(savedFollowedZones: Set<String>): TopicSyncPlan {
        val desiredZones = effectiveFollowedZones(savedFollowedZones)
        val toSubscribe = desiredZones.map(::topicForZone).toSet()
        val toUnsubscribe = (ALL_ZONES_SET - desiredZones).map(::topicForZone).toSet()
        return TopicSyncPlan(toSubscribe = toSubscribe, toUnsubscribe = toUnsubscribe)
    }

    /**
     * Guards against an in-flight FCM message arriving right after a user unfollows a zone.
     * Allows `TEST` (or blank zoneId) so Ker Li's manual `test_topic` workflow runs always display.
     */
    fun shouldDeliverFcmZone(zoneId: String?, savedFollowedZones: Set<String>): Boolean {
        val trimmed = zoneId?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("TEST", ignoreCase = true)) {
            return true
        }
        return trimmed.uppercase(Locale.ROOT) in effectiveFollowedZones(savedFollowedZones)
    }

    /**
     * `TEST` pushes (from manual `test_topic` runs) must not claim `eventId` in the dedupe store,
     * otherwise a test push during real heavy rain would suppress the real warning for that hour.
     */
    fun shouldClaimFcmEvent(zoneId: String?, eventId: String?): Boolean {
        if (zoneId?.trim().equals("TEST", ignoreCase = true)) return false
        return !eventId.isNullOrBlank()
    }

    /**
     * Suppresses the backup check only when ALL effective followed zones were warned by the robot
     * within [graceWindowMs] (default 5 min), meaning the robot's FCM push is likely in flight.
     * Missing, unreadable, or older timestamps allow the phone backup to proceed.
     */
    fun shouldSuppressForRobotCooldown(
        followedZones: Set<String>,
        robotLastSentByZoneMs: Map<String, Long?>,
        nowMs: Long,
        graceWindowMs: Long = ROBOT_GRACE_WINDOW_MS,
    ): Boolean {
        if (followedZones.isEmpty()) return false
        return followedZones.all { zoneId ->
            val sentAt = robotLastSentByZoneMs[zoneId] ?: return@all false
            val elapsed = nowMs - sentAt
            elapsed in -CLOCK_SKEW_TOLERANCE_MS until graceWindowMs
        }
    }

    fun isLocalBackupInCooldown(
        lastBackupShownAtMs: Long?,
        nowMs: Long,
        cooldownMs: Long = COOLDOWN_MS,
    ): Boolean {
        if (lastBackupShownAtMs == null) return false
        val elapsed = nowMs - lastBackupShownAtMs
        return elapsed in 0 until cooldownMs
    }

    fun formatBilingualTitle(incomingTitle: String? = null): String {
        val trimmed = incomingTitle?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("RainReady", ignoreCase = true)) {
            return DEFAULT_TITLE
        }
        return trimmed
    }

    fun formatBilingualBody(incomingBody: String? = null): String {
        val trimmed = incomingBody?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed == DEFAULT_BODY_EN) {
            return "$DEFAULT_BODY_EN\n$DEFAULT_BODY_MS"
        }
        if (trimmed.contains(DEFAULT_BODY_MS)) {
            return trimmed
        }
        return "$trimmed\n$DEFAULT_BODY_MS"
    }

    /**
     * Generates synthetic Open-Meteo hourly JSON for debug backup testing, matching
     * `simulatedHourly` in `robot/rain-warning.js`.
     */
    fun buildSimulatedForecastJson(nowMs: Long, mm: Double): String {
        val firstEndMs = (nowMs / HOUR_MS) * HOUR_MS + HOUR_MS
        val timesSec = (0..2).map { (firstEndMs + it * HOUR_MS) / 1000L }
        val mms = timesSec.joinToString(",") { mm.toString() }
        return """{"hourly":{"time":[${timesSec.joinToString(",")}],"precipitation":[$mms]}}"""
    }

    private fun missingEvaluation() = RainForecastEvaluation(
        decision = ForecastDecision.MISSING,
        maxMm = null,
        eventId = null,
        intervals = emptyList(),
        partial = false,
    )
}
