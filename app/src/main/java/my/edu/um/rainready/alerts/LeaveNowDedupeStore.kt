package my.edu.um.rainready.alerts

import android.content.Context

/**
 * Remembers which leave-now eventIds were already shown, so a resend of the same red period
 * (for example after the robot failed to save its state, PR #39 test LN-12) is shown only once.
 * Separate from [RainWarningDedupeStore]: leave-now never uses the rain cooldown.
 */
class LeaveNowDedupeStore(
    private val store: AlertKeyValueStore,
    private val lock: Any = Any(),
) {
    /** True the first time [eventId] is seen (and records it); false for a repeat or a blank id. */
    fun tryClaim(eventId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val id = eventId.trim()
        if (id.isEmpty()) return false
        synchronized(lock) {
            val seen = readPruned(nowMs)
            if (seen.containsKey(id)) return false
            seen[id] = nowMs
            store.putStringSetSync(KEY_SEEN, seen.entries.map { (k, ts) -> "$k$SEP$ts" }.toSet())
            return true
        }
    }

    private fun readPruned(nowMs: Long): MutableMap<String, Long> {
        val kept = LinkedHashMap<String, Long>()
        for (entry in store.getStringSet(KEY_SEEN)) {
            val sep = entry.lastIndexOf(SEP)
            if (sep <= 0 || sep >= entry.lastIndex) continue
            val ts = entry.substring(sep + 1).toLongOrNull() ?: continue
            val age = nowMs - ts
            if (age in -RainWarningLogic.CLOCK_SKEW_TOLERANCE_MS until LeaveNowLogic.SEEN_RETENTION_MS) {
                kept[entry.substring(0, sep)] = ts
            }
        }
        return kept
    }

    companion object {
        private const val KEY_SEEN = "seen_leave_now_events"
        private const val SEP = '|'
        private val instanceLock = Any()

        @Volatile
        private var instance: LeaveNowDedupeStore? = null

        fun forContext(context: Context): LeaveNowDedupeStore =
            instance ?: synchronized(instanceLock) {
                instance ?: LeaveNowDedupeStore(
                    store = SharedPreferencesAlertStore(
                        context.applicationContext.getSharedPreferences(
                            RainWarningDedupeStore.PREFS_NAME,
                            Context.MODE_PRIVATE,
                        ),
                    ),
                    lock = instanceLock,
                ).also { instance = it }
            }
    }
}
