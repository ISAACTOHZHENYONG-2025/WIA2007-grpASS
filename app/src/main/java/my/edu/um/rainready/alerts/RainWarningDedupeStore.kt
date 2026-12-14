package my.edu.um.rainready.alerts

import android.content.Context
import android.content.SharedPreferences

interface AlertKeyValueStore {
    fun getStringSet(key: String): Set<String>
    fun putStringSetSync(key: String, value: Set<String>)
    fun getLong(key: String, defaultValue: Long): Long
    fun putLongSync(key: String, value: Long)
    fun removeSync(vararg keys: String)
    fun clearSync()
}

class SharedPreferencesAlertStore(
    private val prefs: SharedPreferences,
) : AlertKeyValueStore {
    override fun getStringSet(key: String): Set<String> =
        prefs.getStringSet(key, emptySet())?.toSet() ?: emptySet()

    override fun putStringSetSync(key: String, value: Set<String>) {
        prefs.edit().putStringSet(key, value.toSet()).commit()
    }

    override fun getLong(key: String, defaultValue: Long): Long =
        prefs.getLong(key, defaultValue)

    override fun putLongSync(key: String, value: Long) {
        prefs.edit().putLong(key, value).commit()
    }

    override fun removeSync(vararg keys: String) {
        prefs.edit().apply {
            keys.forEach(::remove)
        }.commit()
    }

    override fun clearSync() {
        prefs.edit().clear().commit()
    }
}

/**
 * Thread-safe local dedupe store shared between [RainReadyMessagingService] (10-topic FCM bursts)
 * and [RainWarningBackupWorker] (15-minute backup checks) so the same rain warning is shown once.
 */
class RainWarningDedupeStore(
    private val store: AlertKeyValueStore,
    private val lock: Any = Any(),
) {
    fun isEventSeen(eventId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val trimmed = eventId.trim()
        if (trimmed.isEmpty()) return false
        synchronized(lock) {
            return readPrunedEvents(nowMs).containsKey(trimmed)
        }
    }

    fun isBackupInCooldown(nowMs: Long = System.currentTimeMillis()): Boolean {
        synchronized(lock) {
            val last = store.getLong(KEY_LAST_BACKUP_AT, NO_TIMESTAMP)
            if (last < 0L) return false
            return RainWarningLogic.isLocalBackupInCooldown(last, nowMs)
        }
    }

    /**
     * Atomically claims [eventId] so only one notification is shown per storm event across FCM
     * topics and the WorkManager backup. When [isBackup] is true, also enforces the 60-minute
     * local backup cooldown. When [recordCooldown] is true (default), records the alert timestamp
     * so a subsequent backup check does not double-warn within 60 minutes on hour rollover.
     */
    fun tryClaimEvent(
        eventId: String,
        nowMs: Long = System.currentTimeMillis(),
        isBackup: Boolean = false,
        recordCooldown: Boolean = true,
    ): Boolean {
        val trimmed = eventId.trim()
        if (trimmed.isEmpty()) return false
        synchronized(lock) {
            val events = readPrunedEvents(nowMs)
            if (events.containsKey(trimmed)) {
                return false
            }
            if (isBackup) {
                val lastBackup = store.getLong(KEY_LAST_BACKUP_AT, NO_TIMESTAMP)
                if (lastBackup >= 0L && RainWarningLogic.isLocalBackupInCooldown(lastBackup, nowMs)) {
                    return false
                }
            }
            events[trimmed] = nowMs
            val encoded = events.entries.map { (id, ts) -> "$id$ENTRY_SEPARATOR$ts" }.toSet()
            store.putStringSetSync(KEY_SEEN_EVENTS, encoded)
            if (recordCooldown) {
                store.putLongSync(KEY_LAST_BACKUP_AT, nowMs)
            }
            return true
        }
    }

    fun clearAll() {
        synchronized(lock) {
            store.removeSync(KEY_SEEN_EVENTS, KEY_LAST_BACKUP_AT)
        }
    }

    private fun readPrunedEvents(nowMs: Long): MutableMap<String, Long> {
        val raw = store.getStringSet(KEY_SEEN_EVENTS)
        val kept = LinkedHashMap<String, Long>()
        for (entry in raw) {
            val sep = entry.lastIndexOf(ENTRY_SEPARATOR)
            if (sep <= 0 || sep >= entry.lastIndex) continue
            val id = entry.substring(0, sep)
            val ts = entry.substring(sep + 1).toLongOrNull() ?: continue
            val age = nowMs - ts
            if (age in -RainWarningLogic.CLOCK_SKEW_TOLERANCE_MS until RainWarningLogic.DEDUPE_RETENTION_MS) {
                kept[id] = ts
            }
        }
        return kept
    }

    companion object {
        const val PREFS_NAME = "rainready_alerts"
        const val KEY_PERMISSION_PROMPTED = "notification_permission_prompted"
        private const val KEY_SEEN_EVENTS = "seen_rain_events"
        private const val KEY_LAST_BACKUP_AT = "last_backup_shown_at"
        private const val ENTRY_SEPARATOR = '|'
        private const val NO_TIMESTAMP = -1L

        private val instanceLock = Any()

        @Volatile
        private var instance: RainWarningDedupeStore? = null

        fun forContext(context: Context): RainWarningDedupeStore {
            return instance ?: synchronized(instanceLock) {
                instance ?: RainWarningDedupeStore(
                    store = SharedPreferencesAlertStore(
                        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                    ),
                    lock = instanceLock,
                ).also { instance = it }
            }
        }
    }
}
