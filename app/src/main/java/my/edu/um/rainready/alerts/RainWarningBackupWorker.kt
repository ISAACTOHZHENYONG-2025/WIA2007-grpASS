package my.edu.um.rainready.alerts

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import my.edu.um.rainready.BuildConfig
import my.edu.um.rainready.data.FirestoreSetup
import my.edu.um.rainready.data.OpenMeteo
import java.util.concurrent.TimeUnit

private const val TAG = "RainWarningBackupWorker"
private const val FIRESTORE_TIMEOUT_SECONDS = 10L
private const val MAX_RETRY_ATTEMPTS = 2

/**
 * Periodic phone backup check (FR4.1): fetches the shared UM Open-Meteo forecast every 15 minutes
 * and posts a bilingual warning only if forecast > 15 mm, the event hasn't already been shown on
 * this phone, and the GitHub robot didn't just warn all followed zones within the 5-minute grace window.
 */
class RainWarningBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        RainWarningNotifier.ensureChannel(applicationContext)
        if (!RainWarningNotifier.hasNotificationPermission(applicationContext)) {
            Log.i(TAG, "Skipping backup rain check: POST_NOTIFICATIONS not granted.")
            return Result.success()
        }

        val nowMs = System.currentTimeMillis()
        val forecastJson = fetchForecastJson(nowMs)
            ?: return if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.success()

        val evaluation = RainWarningLogic.evaluateForecastJson(forecastJson, nowMs)
        val eventId = evaluation.eventId
        if (evaluation.decision != ForecastDecision.WARN || eventId == null) {
            return Result.success()
        }

        val dedupeStore = RainWarningDedupeStore.forContext(applicationContext)
        if (dedupeStore.isEventSeen(eventId, nowMs) || dedupeStore.isBackupInCooldown(nowMs)) {
            Log.d(TAG, "Skipping backup rain check: eventId=$eventId already handled locally.")
            return Result.success()
        }

        val effectiveZones = RainWarningLogic.effectiveFollowedZones(
            ZoneTopicSync.readSavedFollowedZones(applicationContext),
        )
        val skipCooldownCheck = BuildConfig.DEBUG &&
            inputData.getBoolean(KEY_SKIP_ROBOT_COOLDOWN, false)

        if (!skipCooldownCheck) {
            val robotCooldowns = readRobotCooldowns(effectiveZones)
            if (RainWarningLogic.shouldSuppressForRobotCooldown(effectiveZones, robotCooldowns, nowMs)) {
                Log.d(TAG, "Skipping backup rain check: robot warned all followed zones within grace window.")
                return Result.success()
            }
        }

        if (dedupeStore.tryClaimEvent(eventId = eventId, nowMs = nowMs, isBackup = true)) {
            RainWarningNotifier.showRainWarning(applicationContext)
        }
        return Result.success()
    }

    private suspend fun fetchForecastJson(nowMs: Long): String? {
        if (BuildConfig.DEBUG) {
            val simulatedMm = inputData.getDouble(KEY_SIMULATED_MM, -1.0)
            if (simulatedMm >= 0.0) {
                return RainWarningLogic.buildSimulatedForecastJson(nowMs, simulatedMm)
            }
        }
        return withContext(Dispatchers.IO) {
            runCatching { OpenMeteo.downloadForecast() }
                .onFailure { e -> Log.w(TAG, "Failed to fetch Open-Meteo forecast", e) }
                .getOrNull()
        }
    }

    private suspend fun readRobotCooldowns(zones: Set<String>): Map<String, Long?> =
        coroutineScope {
            runCatching {
                FirestoreSetup.useEmulatorIfAsked()
                val db = FirebaseFirestore.getInstance()
                zones.map { zoneId ->
                    async(Dispatchers.IO) {
                        val timestamp = runCatching {
                            val snap = Tasks.await(
                                db.collection("zoneWarningCooldowns").document(zoneId).get(Source.SERVER),
                                FIRESTORE_TIMEOUT_SECONDS,
                                TimeUnit.SECONDS,
                            )
                            (snap.get("lastWarningSentAt") as? Timestamp)?.toDate()?.time
                        }.getOrNull()
                        zoneId to timestamp
                    }
                }.awaitAll().toMap()
            }.getOrElse { error ->
                Log.w(TAG, "Could not read zoneWarningCooldowns; proceeding with backup check.", error)
                emptyMap()
            }
        }

    companion object {
        const val KEY_SIMULATED_MM = "simulated_mm"
        const val KEY_SKIP_ROBOT_COOLDOWN = "skip_robot_cooldown"
    }
}
