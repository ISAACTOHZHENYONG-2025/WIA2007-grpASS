package my.edu.um.rainready

import my.edu.um.rainready.alerts.AlertKeyValueStore
import my.edu.um.rainready.alerts.StaffNoticePopupLogic
import my.edu.um.rainready.alerts.StaffNoticeSeenStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for the FR4.2 staff-notice pop-up (option A). SN-xx ids match docs/PHONE_ALERTS.md. */
class StaffNoticePopupTest {

    private class InMemoryAlertStore : AlertKeyValueStore {
        val sets = mutableMapOf<String, Set<String>>()
        val longs = mutableMapOf<String, Long>()
        override fun getStringSet(key: String): Set<String> = sets[key] ?: emptySet()
        override fun putStringSetSync(key: String, value: Set<String>) { sets[key] = value.toSet() }
        override fun getLong(key: String, defaultValue: Long): Long = longs[key] ?: defaultValue
        override fun putLongSync(key: String, value: Long) { longs[key] = value }
        override fun removeSync(vararg keys: String) { keys.forEach { sets.remove(it); longs.remove(it) } }
        override fun clearSync() { sets.clear(); longs.clear() }
    }

    private val now = 1_800_000_000_000L
    private val min = 60_000L
    private val hour = 60 * min
    private val day = 24 * hour

    @Test
    fun `SN-01 new notice from 2 minutes ago pops up`() {
        assertTrue(StaffNoticePopupLogic.shouldPopUp("n1", now - 2 * min, "Library closed", now))
    }

    @Test
    fun `SN-02 notice without server time yet (pending write) waits`() {
        assertFalse(StaffNoticePopupLogic.shouldPopUp("n1", null, "Library closed", now))
    }

    @Test
    fun `SN-03 notice older than 24 hours does not pop up (fresh install)`() {
        assertTrue(StaffNoticePopupLogic.shouldPopUp("n1", now - 23 * hour, "Text", now))
        assertFalse(StaffNoticePopupLogic.shouldPopUp("n1", now - 24 * hour, "Text", now))
        assertFalse(StaffNoticePopupLogic.shouldPopUp("n1", now - 3 * day, "Text", now))
    }

    @Test
    fun `SN-04 blank text or blank id does not pop up`() {
        assertFalse(StaffNoticePopupLogic.shouldPopUp("n1", now, "   ", now))
        assertFalse(StaffNoticePopupLogic.shouldPopUp("", now, "Text", now))
    }

    @Test
    fun `SN-05 each notice is shown once, a newer one is shown too`() {
        val store = StaffNoticeSeenStore(InMemoryAlertStore())
        assertTrue(store.tryClaim("n1", now))
        assertFalse(store.tryClaim("n1", now + 5 * min))
        assertTrue(store.tryClaim("n2", now + 10 * min))
    }

    @Test
    fun `SN-06 an older notice that becomes newest again (newer one deleted) is not shown twice`() {
        val store = StaffNoticeSeenStore(InMemoryAlertStore())
        assertTrue(store.tryClaim("n1", now))
        assertTrue(store.tryClaim("n2", now + min))
        assertFalse(store.tryClaim("n1", now + 2 * min))
    }

    @Test
    fun `SN-07 seen notices are kept 7 days, longer than the 24 hour pop-up window`() {
        val kv = InMemoryAlertStore()
        val store = StaffNoticeSeenStore(kv)
        assertTrue(store.tryClaim("n1", now))
        assertFalse(store.tryClaim("n1", now + 6 * day))
        assertTrue(StaffNoticePopupLogic.SEEN_RETENTION_MS > StaffNoticePopupLogic.MAX_AGE_MS)
        assertEquals(setOf("seen_staff_notices"), kv.sets.keys)
    }
}
