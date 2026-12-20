package my.edu.um.rainready

import my.edu.um.rainready.alerts.AlertKeyValueStore
import my.edu.um.rainready.alerts.ForecastDecision
import my.edu.um.rainready.alerts.RainWarningDedupeStore
import my.edu.um.rainready.alerts.RainWarningLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for [RainWarningLogic] (parity with `robot/rain-logic.test.js`) and
 * [RainWarningDedupeStore] (10-topic burst & FCM-vs-backup dedupe).
 */
class RainWarningLogicTest {

    private val hour = RainWarningLogic.HOUR_MS
    private val min = 60_000L

    // 20 Nov 2026, 14:20 MYT = 06:20 UTC (mirrors robot/rain-logic.test.js)
    private val now = 1_795_155_600_000L // exact offset does not affect relative hour math
    private val hourStart = now - 20 * min // 14:00
    private val e14 = hourStart
    private val e15 = hourStart + hour
    private val e16 = hourStart + 2 * hour
    private val e17 = hourStart + 3 * hour

    private fun forecastJson(endsMs: List<Long>, mms: List<String>): String {
        val times = endsMs.joinToString(",") { (it / 1000L).toString() }
        val precip = mms.joinToString(",")
        return """{"hourly":{"time":[$times],"precipitation":[$precip]}}"""
    }

    private class InMemoryAlertStore : AlertKeyValueStore {
        private val sets = mutableMapOf<String, Set<String>>()
        private val longs = mutableMapOf<String, Long>()
        val extraFlags = mutableMapOf<String, Boolean>()

        override fun getStringSet(key: String): Set<String> = sets[key].orEmpty()

        override fun putStringSetSync(key: String, value: Set<String>) {
            sets[key] = value.toSet()
        }

        override fun getLong(key: String, defaultValue: Long): Long = longs[key] ?: defaultValue

        override fun putLongSync(key: String, value: Long) {
            longs[key] = value
        }

        override fun removeSync(vararg keys: String) {
            keys.forEach { key ->
                sets.remove(key)
                longs.remove(key)
            }
        }

        override fun clearSync() {
            sets.clear()
            longs.clear()
            extraFlags.clear()
        }
    }

    @Test
    fun rw01_belowThreshold_noWarning() {
        val eval = RainWarningLogic.evaluateForecastJson(
            forecastJson(listOf(e15, e16), listOf("10", "10")),
            now,
        )
        assertEquals(ForecastDecision.NO_WARNING, eval.decision)
        assertNull(eval.eventId)
    }

    @Test
    fun rw02_exactlyAtThreshold_noWarning() {
        val eval = RainWarningLogic.evaluateForecastJson(
            forecastJson(listOf(e15, e16), listOf("15.0", "15.0")),
            now,
        )
        assertEquals(ForecastDecision.NO_WARNING, eval.decision)
        assertNull(eval.eventId)
    }

    @Test
    fun rw03_aboveThreshold_warns() {
        val eval = RainWarningLogic.evaluateForecastJson(
            forecastJson(listOf(e15, e16), listOf("15.1", "0")),
            now,
        )
        assertEquals(ForecastDecision.WARN, eval.decision)
        assertEquals("rain_${e15 / 1000L}", eval.eventId)
    }

    @Test
    fun rw04_bothOverlappingHoursCount_secondHourTriggers() {
        val eval = RainWarningLogic.evaluateForecastJson(
            forecastJson(listOf(e15, e16), listOf("5", "16")),
            now,
        )
        assertEquals(ForecastDecision.WARN, eval.decision)
        assertEquals("rain_${e16 / 1000L}", eval.eventId)
    }

    @Test
    fun rw05_hourOutsideNext60MinutesIgnored() {
        val eval = RainWarningLogic.evaluateForecastJson(
            forecastJson(listOf(e15, e16, e17), listOf("5", "5", "50")),
            now,
        )
        assertEquals(ForecastDecision.NO_WARNING, eval.decision)
    }

    @Test
    fun rw06_atExactHour_justEndedIntervalExcluded() {
        val eval = RainWarningLogic.evaluateForecastJson(
            forecastJson(listOf(e14, e15, e16), listOf("30", "5", "40")),
            hourStart,
        )
        assertEquals(ForecastDecision.NO_WARNING, eval.decision)
        assertEquals(1, eval.intervals.size)
    }

    @Test
    fun rw07_missingForecast_allNullOrEmpty() {
        val allNull = RainWarningLogic.evaluateForecastJson(
            forecastJson(listOf(e15, e16), listOf("null", "null")),
            now,
        )
        assertEquals(ForecastDecision.MISSING, allNull.decision)
        assertNull(allNull.eventId)

        val empty = RainWarningLogic.evaluateForecastJson("""{}""", now)
        assertEquals(ForecastDecision.MISSING, empty.decision)
        assertNull(empty.eventId)
    }

    @Test
    fun rw07c_oneHourMissingOtherAbove15_warnsAndMarkedPartial() {
        val eval = RainWarningLogic.evaluateForecastJson(
            forecastJson(listOf(e15, e16), listOf("null", "20")),
            now,
        )
        assertEquals(ForecastDecision.WARN, eval.decision)
        assertTrue(eval.partial)
        assertEquals("rain_${e16 / 1000L}", eval.eventId)
    }

    @Test
    fun ev01ToEv06_eventIdUsesEarliestTriggeringEndAndExcludesEndedHour() {
        val both = RainWarningLogic.evaluateForecastJson(
            forecastJson(listOf(e15, e16), listOf("20", "30")),
            now,
        )
        assertEquals("rain_${e15 / 1000L}", both.eventId)

        val exactHour = RainWarningLogic.evaluateForecastJson(
            forecastJson(listOf(e14, e15), listOf("30", "20")),
            hourStart,
        )
        assertEquals("rain_${e15 / 1000L}", exactHour.eventId)

        val sameWindowA = RainWarningLogic.evaluateForecastJson(
            forecastJson(listOf(e15, e16), listOf("20", "0")),
            now,
        )
        val sameWindowB = RainWarningLogic.evaluateForecastJson(
            forecastJson(listOf(e15, e16), listOf("20", "0")),
            now + 15 * min,
        )
        assertEquals(sameWindowA.eventId, sameWindowB.eventId)

        val nextHour = RainWarningLogic.evaluateForecastJson(
            forecastJson(listOf(e16, e17), listOf("20", "0")),
            hourStart + hour + 5 * min,
        )
        assertEquals("rain_${e16 / 1000L}", nextHour.eventId)
        assertTrue(nextHour.eventId!!.matches(Regex("^rain_\\d+$")))
    }

    @Test
    fun effectiveFollowedZonesAndTopicSyncPlan() {
        val all = RainWarningLogic.ALL_ZONES.toSet()
        assertEquals(all, RainWarningLogic.effectiveFollowedZones(emptySet()))
        assertEquals(setOf("Z1", "Z6"), RainWarningLogic.effectiveFollowedZones(setOf("z1", "Z6", "Z99")))

        val emptyPlan = RainWarningLogic.computeTopicSyncPlan(emptySet())
        assertEquals(10, emptyPlan.toSubscribe.size)
        assertTrue("rain_z1" in emptyPlan.toSubscribe)
        assertTrue("rain_z10" in emptyPlan.toSubscribe)
        assertTrue(emptyPlan.toUnsubscribe.isEmpty())

        val subsetPlan = RainWarningLogic.computeTopicSyncPlan(setOf("Z2", "Z6"))
        assertEquals(setOf("rain_z2", "rain_z6"), subsetPlan.toSubscribe)
        assertEquals(8, subsetPlan.toUnsubscribe.size)
        assertFalse("rain_z2" in subsetPlan.toUnsubscribe)
    }

    @Test
    fun shouldDeliverFcmZone_respectsFollowedZonesAndAllowsTest() {
        assertTrue(RainWarningLogic.shouldDeliverFcmZone("Z3", emptySet()))
        assertTrue(RainWarningLogic.shouldDeliverFcmZone("Z6", setOf("Z6", "Z8")))
        assertFalse(RainWarningLogic.shouldDeliverFcmZone("Z1", setOf("Z6", "Z8")))
        assertTrue(RainWarningLogic.shouldDeliverFcmZone("TEST", setOf("Z6")))
        assertTrue(RainWarningLogic.shouldDeliverFcmZone(null, setOf("Z6")))
    }

    @Test
    fun shouldClaimFcmEvent_skipsTestZoneAndBlankEventId() {
        assertFalse(RainWarningLogic.shouldClaimFcmEvent("TEST", "rain_1795158000"))
        assertFalse(RainWarningLogic.shouldClaimFcmEvent(" test ", "rain_1795158000"))
        assertFalse(RainWarningLogic.shouldClaimFcmEvent("Z6", ""))
        assertFalse(RainWarningLogic.shouldClaimFcmEvent("Z6", null))
        assertTrue(RainWarningLogic.shouldClaimFcmEvent("Z6", "rain_1795158000"))
        assertTrue(RainWarningLogic.shouldClaimFcmEvent(null, "rain_1795158000"))
    }

    @Test
    fun dedupeStore_handlesBurstFcmBackupRaceCooldownPruningAndClear() {
        val store = RainWarningDedupeStore(InMemoryAlertStore())
        val event1 = "rain_1795158000"
        val event2 = "rain_1795161600"

        // 10-topic FCM burst: only the first claim succeeds.
        assertTrue(store.tryClaimEvent(event1, nowMs = now, isBackup = false))
        repeat(9) {
            assertFalse(store.tryClaimEvent(event1, nowMs = now + it, isBackup = false))
        }
        // Backup for same eventId is also blocked.
        assertTrue(store.isEventSeen(event1, now + 5 * min))
        assertFalse(store.tryClaimEvent(event1, nowMs = now + 5 * min, isBackup = true))

        // Reverse order (on a fresh store): backup wins first, then FCM is blocked.
        val reverseStore = RainWarningDedupeStore(InMemoryAlertStore())
        assertTrue(reverseStore.tryClaimEvent(event2, nowMs = now + 10 * min, isBackup = true))
        assertFalse(reverseStore.tryClaimEvent(event2, nowMs = now + 11 * min, isBackup = false))

        // 60-min local backup cooldown blocks another backup for a new eventId within 60 min.
        val event3 = "rain_1795165200"
        assertFalse(reverseStore.tryClaimEvent(event3, nowMs = now + 69 * min, isBackup = true))
        assertTrue(reverseStore.tryClaimEvent(event3, nowMs = now + 70 * min, isBackup = true))

        // Pruning removes event1 after 24 hours.
        assertFalse(store.isEventSeen(event1, now + RainWarningLogic.DEDUPE_RETENTION_MS))

        // Clear resets everything.
        reverseStore.clearAll()
        assertFalse(reverseStore.isEventSeen(event2, now + 12 * min))
        assertFalse(reverseStore.isBackupInCooldown(now + 12 * min))
    }

    @Test
    fun dedupeStore_fcmCooldownBlocksRolloverBackupWithin60MinButNotNewFcmOrTestPush() {
        val kv = InMemoryAlertStore().apply {
            extraFlags[RainWarningDedupeStore.KEY_PERMISSION_PROMPTED] = true
        }
        val store = RainWarningDedupeStore(kv)
        val fcmEvent1 = "rain_1795158000"
        val rolloverEvent2 = "rain_1795161600"
        val nextFcmEvent3 = "rain_1795165200"

        // TEST push (recordCooldown = false) does not start the 60-min backup cooldown.
        assertTrue(store.tryClaimEvent("rain_test", nowMs = now, isBackup = false, recordCooldown = false))
        assertFalse(store.isBackupInCooldown(now + 5 * min))

        // Real FCM push starts the 60-min backup cooldown.
        assertTrue(store.tryClaimEvent(fcmEvent1, nowMs = now + 10 * min, isBackup = false, recordCooldown = true))
        assertTrue(store.isBackupInCooldown(now + 62 * min))
        // Backup cannot double-warn on hour rollover within 60 min of FCM warning.
        assertFalse(store.tryClaimEvent(rolloverEvent2, nowMs = now + 62 * min, isBackup = true))
        // A live FCM warning for a new eventId is NOT blocked by the local backup cooldown.
        assertTrue(store.tryClaimEvent(nextFcmEvent3, nowMs = now + 63 * min, isBackup = false, recordCooldown = true))
        // Backup is allowed again >= 60 min after the latest warning.
        assertTrue(store.tryClaimEvent("rain_1795168800", nowMs = now + 123 * min, isBackup = true))

        // clearAll preserves unrelated preference keys such as KEY_PERMISSION_PROMPTED.
        store.clearAll()
        assertTrue(kv.extraFlags[RainWarningDedupeStore.KEY_PERMISSION_PROMPTED] == true)
        assertFalse(store.isBackupInCooldown(now + 124 * min))
    }

    @Test
    fun shouldSuppressForRobotCooldown_usesFiveMinuteGraceWindowAcrossAllFollowedZones() {
        val followed = setOf("Z1", "Z6")
        assertTrue(
            RainWarningLogic.shouldSuppressForRobotCooldown(
                followedZones = followed,
                robotLastSentByZoneMs = mapOf("Z1" to now - 4 * min, "Z6" to now - 60_000L),
                nowMs = now,
            ),
        )
        // Small negative clock skew (device up to 60s behind Firestore server time) still suppresses.
        assertTrue(
            RainWarningLogic.shouldSuppressForRobotCooldown(
                followedZones = followed,
                robotLastSentByZoneMs = mapOf("Z1" to now + 30_000L, "Z6" to now - 30_000L),
                nowMs = now,
            ),
        )
        assertFalse(
            RainWarningLogic.shouldSuppressForRobotCooldown(
                followedZones = followed,
                robotLastSentByZoneMs = mapOf("Z1" to now + 61_000L, "Z6" to now - 30_000L),
                nowMs = now,
            ),
        )
        // Exactly 5 minutes -> not suppressed (backup can cover missed FCM).
        assertFalse(
            RainWarningLogic.shouldSuppressForRobotCooldown(
                followedZones = followed,
                robotLastSentByZoneMs = mapOf("Z1" to now - 5 * min, "Z6" to now - 60_000L),
                nowMs = now,
            ),
        )
        // Missing/unreadable zone timestamp -> not suppressed.
        assertFalse(
            RainWarningLogic.shouldSuppressForRobotCooldown(
                followedZones = followed,
                robotLastSentByZoneMs = mapOf("Z1" to now - 60_000L, "Z6" to null),
                nowMs = now,
            ),
        )
        assertFalse(
            RainWarningLogic.shouldSuppressForRobotCooldown(
                followedZones = followed,
                robotLastSentByZoneMs = emptyMap(),
                nowMs = now,
            ),
        )
        assertFalse(
            RainWarningLogic.shouldSuppressForRobotCooldown(
                followedZones = emptySet(),
                robotLastSentByZoneMs = mapOf("Z1" to now - 60_000L),
                nowMs = now,
            ),
        )
    }

    @Test
    fun bilingualFormattingAndSimulatedForecastWork() {
        assertEquals(RainWarningLogic.DEFAULT_TITLE, RainWarningLogic.formatBilingualTitle(null))
        assertEquals(RainWarningLogic.DEFAULT_TITLE, RainWarningLogic.formatBilingualTitle("RainReady"))

        val body = RainWarningLogic.formatBilingualBody(RainWarningLogic.DEFAULT_BODY_EN)
        assertTrue(body.contains(RainWarningLogic.DEFAULT_BODY_EN))
        assertTrue(body.contains(RainWarningLogic.DEFAULT_BODY_MS))

        val simJson = RainWarningLogic.buildSimulatedForecastJson(now, 20.0)
        val simEval = RainWarningLogic.evaluateForecastJson(simJson, now)
        assertEquals(ForecastDecision.WARN, simEval.decision)
        assertEquals(20.0, simEval.maxMm!!, 0.0)
    }
}
