package my.edu.um.rainready

import android.content.SharedPreferences
import my.edu.um.rainready.alerts.RainWarningDedupeStore
import my.edu.um.rainready.alerts.RainWarningLogic
import my.edu.um.rainready.alerts.SharedPreferencesAlertStore
import my.edu.um.rainready.alerts.ZoneTopicSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Pure JVM unit tests for FR1.2 & FR4.1 followed-zone -> FCM topic sync rules (used by
 * `ZoneTopicSync.kt` via [RainWarningLogic]) and [RainWarningDedupeStore] /
 * [SharedPreferencesAlertStore] persistence, edge cases, and burst concurrency.
 *
 * Note on `ZoneTopicSync.kt`: `readSavedFollowedZones(Context)` and `syncFromPreferences(Context)`
 * depend directly on Android `Context.applicationContext`, `FirebaseMessaging.getInstance()`, and
 * `android.util.Log.w`, which cannot be invoked directly on a plain JVM without DI or Robolectric.
 */
class ZoneTopicAndDedupeStoreTest {

    private val now = 1_795_155_600_000L
    private val allTopics = (1..10).map { "rain_z$it" }.toSet()

    private class FakeSharedPreferences(
        private val returnNullOnMissingStringSet: Boolean = false,
    ) : SharedPreferences {
        private val lock = Any()
        private val values = LinkedHashMap<String, Any?>()

        var commitCount: Int = 0
            private set
        var applyCount: Int = 0
            private set

        fun seedRaw(key: String, value: Any?) {
            synchronized(lock) {
                values[key] = value
            }
        }

        fun storedStringSetRef(key: String): Set<String>? = synchronized(lock) {
            @Suppress("UNCHECKED_CAST")
            values[key] as? Set<String>
        }

        override fun getAll(): MutableMap<String, *> = synchronized(lock) { LinkedHashMap(values) }

        override fun getString(key: String?, defValue: String?): String? = synchronized(lock) {
            (values[key] as? String) ?: defValue
        }

        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            synchronized(lock) {
                if (key !in values) {
                    return if (returnNullOnMissingStringSet) null else defValues
                }
                @Suppress("UNCHECKED_CAST")
                (values[key] as? Set<String>)?.toMutableSet()
            }

        override fun getInt(key: String?, defValue: Int): Int = synchronized(lock) {
            (values[key] as? Int) ?: defValue
        }

        override fun getLong(key: String?, defValue: Long): Long = synchronized(lock) {
            (values[key] as? Long) ?: defValue
        }

        override fun getFloat(key: String?, defValue: Float): Float = synchronized(lock) {
            (values[key] as? Float) ?: defValue
        }

        override fun getBoolean(key: String?, defValue: Boolean): Boolean = synchronized(lock) {
            (values[key] as? Boolean) ?: defValue
        }

        override fun contains(key: String?): Boolean = synchronized(lock) { key in values }

        override fun edit(): SharedPreferences.Editor = FakeEditor()

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        private inner class FakeEditor : SharedPreferences.Editor {
            private val pendingPuts = LinkedHashMap<String, Any?>()
            private val pendingRemovals = LinkedHashSet<String>()
            private var clearRequested = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pendingPuts[key] = value
            }

            override fun putStringSet(key: String?, value: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) pendingPuts[key] = value
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) pendingPuts[key] = value
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) pendingPuts[key] = value
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) pendingPuts[key] = value
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) pendingPuts[key] = value
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) {
                    pendingRemovals += key
                    pendingPuts.remove(key)
                }
            }

            override fun clear(): SharedPreferences.Editor = apply {
                clearRequested = true
                pendingPuts.clear()
                pendingRemovals.clear()
            }

            private fun flush() {
                synchronized(lock) {
                    if (clearRequested) values.clear()
                    pendingRemovals.forEach(values::remove)
                    for ((k, v) in pendingPuts) {
                        if (v == null) values.remove(k) else values[k] = v
                    }
                }
            }

            override fun commit(): Boolean {
                flush()
                synchronized(lock) { commitCount += 1 }
                return true
            }

            override fun apply() {
                flush()
                synchronized(lock) { applyCount += 1 }
            }
        }
    }

    // --- FR1.2 & FR4.1 followed-zone -> FCM topic sync ---

    @Test
    fun zoneTopicSync_readsFollowedZonesAndBuildsSyncPlanFromSharedPreferences() {
        val emptyPrefs = FakeSharedPreferences(returnNullOnMissingStringSet = true)
        assertEquals(emptySet<String>(), ZoneTopicSync.readSavedFollowedZones(emptyPrefs))
        val emptyPlan = ZoneTopicSync.planFromPreferences(emptyPrefs)
        assertEquals(allTopics, emptyPlan.toSubscribe)
        assertTrue(emptyPlan.toUnsubscribe.isEmpty())

        val prefs = FakeSharedPreferences()
        prefs.seedRaw("followed_zones", setOf("Z2", "z6", "INVALID"))
        assertEquals(setOf("Z2", "z6", "INVALID"), ZoneTopicSync.readSavedFollowedZones(prefs))
        val subsetPlan = ZoneTopicSync.planFromPreferences(prefs)
        assertEquals(setOf("rain_z2", "rain_z6"), subsetPlan.toSubscribe)
        assertEquals(allTopics - setOf("rain_z2", "rain_z6"), subsetPlan.toUnsubscribe)
    }

    @Test
    fun topicForZone_formatsAllTenZonesLowercaseAndTrimmed() {
        for (i in 1..10) {
            assertEquals("rain_z$i", RainWarningLogic.topicForZone("Z$i"))
            assertEquals("rain_z$i", RainWarningLogic.topicForZone(" z$i "))
        }
    }

    @Test
    fun computeTopicSyncPlan_emptyAndInvalidOnlyFollowedZonesSubscribeWholeCampus() {
        val emptyPlan = RainWarningLogic.computeTopicSyncPlan(emptySet())
        assertEquals(allTopics, emptyPlan.toSubscribe)
        assertTrue(emptyPlan.toUnsubscribe.isEmpty())

        val invalidOnlyPlan = RainWarningLogic.computeTopicSyncPlan(
            setOf("", "   ", "Z0", "Z11", "Z99", "Z05", "zone1", "TEST"),
        )
        assertEquals(allTopics, invalidOnlyPlan.toSubscribe)
        assertTrue(invalidOnlyPlan.toUnsubscribe.isEmpty())
    }

    @Test
    fun computeTopicSyncPlan_allTenZonesSubscribesAllAndUnsubscribesNone() {
        val plan = RainWarningLogic.computeTopicSyncPlan(RainWarningLogic.ALL_ZONES.toSet())
        assertEquals(allTopics, plan.toSubscribe)
        assertTrue(plan.toUnsubscribe.isEmpty())
    }

    @Test
    fun computeTopicSyncPlan_subsetsAndDuplicatesPartitionAllTenTopics() {
        val cases = listOf(
            setOf("Z1") to setOf("rain_z1"),
            setOf("Z10") to setOf("rain_z10"),
            setOf(" z1 ", "Z1", "z10", "Z0", "invalid") to setOf("rain_z1", "rain_z10"),
            setOf("Z2", "Z4", "Z6", "Z8") to setOf("rain_z2", "rain_z4", "rain_z6", "rain_z8"),
        )

        for ((saved, expectedSubscribe) in cases) {
            val plan = RainWarningLogic.computeTopicSyncPlan(saved)
            assertEquals(expectedSubscribe, plan.toSubscribe)
            assertEquals(allTopics - expectedSubscribe, plan.toUnsubscribe)
            assertTrue((plan.toSubscribe intersect plan.toUnsubscribe).isEmpty())
            assertEquals(allTopics, plan.toSubscribe union plan.toUnsubscribe)
        }
    }

    @Test
    fun topicSyncAndDeliveryRules_areImmuneToNonEnglishDefaultLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals(setOf("Z1", "Z6"), RainWarningLogic.effectiveFollowedZones(setOf("z1", "Z6")))
            assertEquals("rain_z6", RainWarningLogic.topicForZone("Z6"))
            assertEquals(setOf("rain_z6"), RainWarningLogic.computeTopicSyncPlan(setOf("z6")).toSubscribe)
            assertTrue(RainWarningLogic.shouldDeliverFcmZone("z6", setOf("Z6")))
            assertTrue(RainWarningLogic.shouldDeliverFcmZone("test", setOf("Z1")))
            assertFalse(RainWarningLogic.shouldClaimFcmEvent("TEST", "rain_1795158000"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun shouldDeliverFcmZone_handlesWhitespaceCaseInvalidAndFallback() {
        // Case & whitespace normalization for followed zone.
        assertTrue(RainWarningLogic.shouldDeliverFcmZone(" z6 ", setOf("Z6")))
        assertFalse(RainWarningLogic.shouldDeliverFcmZone(" z1 ", setOf("Z6")))

        // Unknown zone ID is rejected even when following whole campus (empty saved set).
        assertFalse(RainWarningLogic.shouldDeliverFcmZone("Z99", emptySet()))
        assertFalse(RainWarningLogic.shouldDeliverFcmZone("Z0", emptySet()))

        // Blank/whitespace zoneId and case-insensitive TEST are always delivered.
        assertTrue(RainWarningLogic.shouldDeliverFcmZone("   ", setOf("Z1")))
        assertTrue(RainWarningLogic.shouldDeliverFcmZone("test", setOf("Z1")))
        assertTrue(RainWarningLogic.shouldDeliverFcmZone(" Test ", setOf("Z1")))

        // Saved preferences with only invalid IDs fall back to all 10 campus zones.
        assertTrue(RainWarningLogic.shouldDeliverFcmZone("Z4", setOf("Z99", "")))
    }

    @Test
    fun shouldClaimFcmEvent_handlesWhitespaceAndCase() {
        assertFalse(RainWarningLogic.shouldClaimFcmEvent("TeSt", "rain_1795158000"))
        assertFalse(RainWarningLogic.shouldClaimFcmEvent("Z6", "   "))
        assertTrue(RainWarningLogic.shouldClaimFcmEvent("z6", "rain_1795158000"))
        assertTrue(RainWarningLogic.shouldClaimFcmEvent("  ", "rain_1795158000"))
    }

    // --- SharedPreferencesAlertStore ---

    @Test
    fun sharedPreferencesAlertStore_commitsSynchronouslyAndDefensivelyCopiesSets() {
        val prefs = FakeSharedPreferences(returnNullOnMissingStringSet = true)
        val alertStore = SharedPreferencesAlertStore(prefs)

        // Handles null returned by SharedPreferences.getStringSet without throwing.
        assertEquals(emptySet<String>(), alertStore.getStringSet("seen_rain_events"))

        // Mutating the caller's set after putStringSetSync must not alter stored data.
        val callerSet = mutableSetOf("rain_1|1000")
        alertStore.putStringSetSync("seen_rain_events", callerSet)
        callerSet.add("mutated|2000")

        assertEquals(setOf("rain_1|1000"), alertStore.getStringSet("seen_rain_events"))
        assertEquals(setOf("rain_1|1000"), prefs.storedStringSetRef("seen_rain_events"))

        alertStore.putLongSync("last_backup_shown_at", 123456L)
        assertEquals(123456L, alertStore.getLong("last_backup_shown_at", -1L))
        assertEquals(-1L, alertStore.getLong("missing_key", -1L))

        // All writes must use synchronous commit(), never async apply().
        assertEquals(2, prefs.commitCount)
        assertEquals(0, prefs.applyCount)
    }

    @Test
    fun sharedPreferencesAlertStore_removeSyncPreservesOtherKeysAndClearSyncEmptiesAll() {
        val prefs = FakeSharedPreferences()
        prefs.seedRaw(RainWarningDedupeStore.KEY_PERMISSION_PROMPTED, true)
        val alertStore = SharedPreferencesAlertStore(prefs)

        alertStore.putStringSetSync("seen_rain_events", setOf("rain_1|1000"))
        alertStore.putLongSync("last_backup_shown_at", 1000L)

        alertStore.removeSync("seen_rain_events", "last_backup_shown_at")
        assertTrue(alertStore.getStringSet("seen_rain_events").isEmpty())
        assertEquals(-1L, alertStore.getLong("last_backup_shown_at", -1L))
        assertTrue(prefs.getBoolean(RainWarningDedupeStore.KEY_PERMISSION_PROMPTED, false))

        alertStore.clearSync()
        assertFalse(prefs.contains(RainWarningDedupeStore.KEY_PERMISSION_PROMPTED))
        assertEquals(4, prefs.commitCount)
        assertEquals(0, prefs.applyCount)
    }

    // --- RainWarningDedupeStore edge cases & concurrency ---

    @Test
    fun dedupeStore_rejectsBlankIdsAndTrimsWhitespace() {
        val prefs = FakeSharedPreferences()
        val store = RainWarningDedupeStore(SharedPreferencesAlertStore(prefs))

        assertFalse(store.tryClaimEvent("", nowMs = now))
        assertFalse(store.tryClaimEvent("   ", nowMs = now))
        assertFalse(store.isEventSeen("", nowMs = now))
        assertFalse(store.isEventSeen("   ", nowMs = now))
        assertFalse(store.isBackupInCooldown(now))
        assertEquals(0, prefs.commitCount)

        assertTrue(store.tryClaimEvent("  rain_1795158000  ", nowMs = now))
        assertTrue(store.isEventSeen("rain_1795158000", nowMs = now))
        assertTrue(store.isEventSeen(" rain_1795158000 ", nowMs = now))
        assertFalse(store.tryClaimEvent("rain_1795158000", nowMs = now))
    }

    @Test
    fun dedupeStore_supportsPipeCharacterInEventIdViaLastIndexOf() {
        val store = RainWarningDedupeStore(SharedPreferencesAlertStore(FakeSharedPreferences()))
        val idWithPipe = "rain|campus|1795158000"

        assertTrue(store.tryClaimEvent(idWithPipe, nowMs = now))
        assertTrue(store.isEventSeen(idWithPipe, nowMs = now + 60_000L))
        assertFalse(store.tryClaimEvent(idWithPipe, nowMs = now + 60_000L))
    }

    @Test
    fun dedupeStore_ignoresAndPrunesCorruptedPersistedEntries() {
        val prefs = FakeSharedPreferences()
        prefs.seedRaw(
            "seen_rain_events",
            setOf(
                "",
                "missing_separator",
                "|1795158000",
                "empty_timestamp|",
                "bad_timestamp|not_a_number",
                "future_event|${now + RainWarningLogic.CLOCK_SKEW_TOLERANCE_MS + 1L}",
                "expired_event|${now - RainWarningLogic.DEDUPE_RETENTION_MS}",
                "valid_event|${now - 1_000L}",
            ),
        )
        val store = RainWarningDedupeStore(SharedPreferencesAlertStore(prefs))

        assertTrue(store.isEventSeen("valid_event", nowMs = now))
        assertFalse(store.isEventSeen("future_event", nowMs = now))
        assertFalse(store.isEventSeen("expired_event", nowMs = now))
        assertFalse(store.isEventSeen("bad_timestamp", nowMs = now))

        // Claiming a new event rewrites the persisted set containing only valid + new entries.
        assertTrue(store.tryClaimEvent("fresh_event", nowMs = now))
        assertEquals(
            setOf("valid_event|${now - 1_000L}", "fresh_event|$now"),
            prefs.storedStringSetRef("seen_rain_events"),
        )
    }

    @Test
    fun dedupeStore_enforcesExactRetentionAndBackupCooldownBoundaries() {
        val prefs = FakeSharedPreferences()
        val store = RainWarningDedupeStore(SharedPreferencesAlertStore(prefs))

        // Fresh store has no backup cooldown.
        assertFalse(store.isBackupInCooldown(now))

        // Retention boundaries: kept for [-CLOCK_SKEW_TOLERANCE_MS, DEDUPE_RETENTION_MS),
        // pruned beyond 60s backward skew or at == DEDUPE_RETENTION_MS.
        assertTrue(store.tryClaimEvent("rain_boundary", nowMs = now, isBackup = false, recordCooldown = false))
        assertTrue(store.isEventSeen("rain_boundary", nowMs = now))
        assertTrue(store.isEventSeen("rain_boundary", nowMs = now - RainWarningLogic.CLOCK_SKEW_TOLERANCE_MS))
        assertFalse(store.isEventSeen("rain_boundary", nowMs = now - RainWarningLogic.CLOCK_SKEW_TOLERANCE_MS - 1L))
        assertTrue(store.isEventSeen("rain_boundary", nowMs = now + RainWarningLogic.DEDUPE_RETENTION_MS - 1L))
        assertFalse(store.isEventSeen("rain_boundary", nowMs = now + RainWarningLogic.DEDUPE_RETENTION_MS))
        // Once expired at exactly 24h, the same event ID can be claimed again.
        assertTrue(
            store.tryClaimEvent(
                "rain_boundary",
                nowMs = now + RainWarningLogic.DEDUPE_RETENTION_MS,
                isBackup = false,
                recordCooldown = false,
            ),
        )

        // Cooldown boundaries, including timestamp == 0L (valid timestamp, distinct from NO_TIMESTAMP = -1L).
        val epochStore = RainWarningDedupeStore(SharedPreferencesAlertStore(FakeSharedPreferences()))
        assertTrue(epochStore.tryClaimEvent("rain_epoch", nowMs = 0L, isBackup = true, recordCooldown = true))
        assertTrue(epochStore.isBackupInCooldown(0L))
        assertTrue(epochStore.isBackupInCooldown(RainWarningLogic.COOLDOWN_MS - 1L))
        assertFalse(epochStore.isBackupInCooldown(RainWarningLogic.COOLDOWN_MS))
        assertFalse(epochStore.isBackupInCooldown(-1L))
    }

    @Test
    fun dedupeStore_concurrentTenTopicBurstClaimsEachStormEventExactlyOnce() {
        val executor = Executors.newFixedThreadPool(12)
        try {
            repeat(25) { round ->
                val store = RainWarningDedupeStore(SharedPreferencesAlertStore(FakeSharedPreferences()))
                val eventId = "rain_${1_795_158_000L + round * 3600L}"
                val ready = CountDownLatch(12)
                val start = CountDownLatch(1)

                val tasks = (0 until 12).map { index ->
                    Callable {
                        ready.countDown()
                        assertTrue(start.await(5, TimeUnit.SECONDS))
                        // 10 simultaneous FCM topic deliveries + 2 simultaneous backup worker runs.
                        store.tryClaimEvent(
                            eventId = eventId,
                            nowMs = now + round * 1_000L,
                            isBackup = index >= 10,
                            recordCooldown = true,
                        )
                    }
                }

                val futures = tasks.map { executor.submit(it) }
                assertTrue(ready.await(5, TimeUnit.SECONDS))
                start.countDown()

                val winners = futures.count { it.get(5, TimeUnit.SECONDS) }
                assertEquals("Round $round should claim $eventId exactly once", 1, winners)
                assertTrue(store.isEventSeen(eventId, nowMs = now + round * 1_000L))
            }
        } finally {
            executor.shutdownNow()
        }
    }
}
