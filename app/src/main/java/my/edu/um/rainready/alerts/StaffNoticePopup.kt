package my.edu.um.rainready.alerts

import android.content.Context

/**
 * FR4.2 staff-notice pop-up, option A (Isaac, 17 Dec 2026): when the app is open, a NEW official
 * notice is shown once as an in-app dialog. There is no push for notices (Spark plan, no Cloud
 * Functions, and the robot does not watch notices), so the Home card and Notices tab stay the
 * main way to read them. Pure rules here; the dialog is in ui/RainReadyApp.
 */
object StaffNoticePopupLogic {
    /** Notices older than this are not popped up (for example after a fresh install). */
    const val MAX_AGE_MS = 24 * 60 * 60 * 1000L
    /** How long a shown noticeId is remembered. Longer than [MAX_AGE_MS], so an old notice never pops twice. */
    const val SEEN_RETENTION_MS = 7 * 24 * 60 * 60 * 1000L

    /**
     * True when [createdAtMillis] is known and recent. Null means the server time is not set yet
     * (the staff phone's own pending write): wait for the real value instead of guessing.
     */
    fun isFresh(createdAtMillis: Long?, nowMs: Long): Boolean {
        if (createdAtMillis == null) return false
        val age = nowMs - createdAtMillis
        return age in -RainWarningLogic.CLOCK_SKEW_TOLERANCE_MS until MAX_AGE_MS
    }

    fun shouldPopUp(noticeId: String, createdAtMillis: Long?, displayText: String, nowMs: Long): Boolean =
        noticeId.isNotBlank() && displayText.isNotBlank() && isFresh(createdAtMillis, nowMs)
}

/** Remembers which notices were already popped up, so each one is shown once per phone. */
class StaffNoticeSeenStore(
    private val store: AlertKeyValueStore,
    private val lock: Any = Any(),
) {
    /** True the first time [noticeId] is claimed (and records it); false for a repeat or a blank id. */
    fun tryClaim(noticeId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val id = noticeId.trim()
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
            if (age in -RainWarningLogic.CLOCK_SKEW_TOLERANCE_MS until StaffNoticePopupLogic.SEEN_RETENTION_MS) {
                kept[entry.substring(0, sep)] = ts
            }
        }
        return kept
    }

    companion object {
        private const val KEY_SEEN = "seen_staff_notices"
        private const val SEP = '|'
        private val instanceLock = Any()

        @Volatile
        private var instance: StaffNoticeSeenStore? = null

        fun forContext(context: Context): StaffNoticeSeenStore =
            instance ?: synchronized(instanceLock) {
                instance ?: StaffNoticeSeenStore(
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
