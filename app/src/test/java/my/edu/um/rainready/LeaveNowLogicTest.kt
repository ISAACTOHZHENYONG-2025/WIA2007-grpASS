package my.edu.um.rainready

import my.edu.um.rainready.alerts.AlertKeyValueStore
import my.edu.um.rainready.alerts.LeaveNowDedupeStore
import my.edu.um.rainready.alerts.LeaveNowLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for the FR4.3 phone side: [LeaveNowLogic] (payload from `robot/leave-now.js`) and
 * [LeaveNowDedupeStore] (same red period shown once). PN-xx ids match docs/RAIN_WARNING.md.
 */
class LeaveNowLogicTest {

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

    private fun payload(zoneId: String?, eventId: String?, type: String = "leave_now") =
        buildMap {
            put("type", type)
            zoneId?.let { put("zoneId", it) }
            eventId?.let { put("eventId", it) }
        }

    private val now = 1_800_000_000_000L
    private val day = 24 * 60 * 60 * 1000L

    @Test
    fun `PN-01 valid robot payload is parsed`() {
        val alert = LeaveNowLogic.parse(payload("Z5", "red_Z5_1796992157"))
        assertEquals(LeaveNowLogic.LeaveNowAlert("Z5", "red_Z5_1796992157"), alert)
    }

    @Test
    fun `PN-02 zone id is trimmed and upper-cased, Z10 works`() {
        assertEquals("Z10", LeaveNowLogic.parse(payload(" z10 ", "red_Z10_1796992157"))?.zoneId)
    }

    @Test
    fun `PN-03 wrong type, unknown zone, missing or bad eventId are ignored`() {
        assertNull(LeaveNowLogic.parse(payload("Z5", "red_Z5_1796992157", type = "rain_warning")))
        assertNull(LeaveNowLogic.parse(payload("Z11", "red_Z11_1796992157")))
        assertNull(LeaveNowLogic.parse(payload("TEST", "red_TEST_1796992157")))
        assertNull(LeaveNowLogic.parse(payload(null, "red_Z5_1796992157")))
        assertNull(LeaveNowLogic.parse(payload("Z5", null)))
        assertNull(LeaveNowLogic.parse(payload("Z5", "")))
        assertNull(LeaveNowLogic.parse(payload("Z5", "rain_1796992157")))
        assertNull(LeaveNowLogic.parse(payload("Z5", "red_Z5_abc")))
    }

    @Test
    fun `PN-04 eventId naming another zone is ignored`() {
        assertNull(LeaveNowLogic.parse(payload("Z5", "red_Z2_1796992157")))
        assertNull(LeaveNowLogic.parse(payload("Z1", "red_Z10_1796992157")))
    }

    @Test
    fun `PN-05 only followed zones are shown, none saved means all`() {
        assertTrue(LeaveNowLogic.shouldDeliver("Z5", setOf("Z5", "Z6")))
        assertFalse(LeaveNowLogic.shouldDeliver("Z2", setOf("Z5", "Z6")))
        assertTrue(LeaveNowLogic.shouldDeliver("Z2", emptySet()))
    }

    @Test
    fun `PN-06 one notification tag per zone`() {
        assertEquals("leave_now_Z5", LeaveNowLogic.notificationTag("Z5"))
        assertFalse(LeaveNowLogic.notificationTag("Z5") == LeaveNowLogic.notificationTag("Z6"))
    }

    @Test
    fun `PN-07 text names the zone in English and Malay, falls back to the id`() {
        val labels = mapOf("Z5" to "Science and APM")
        val name = LeaveNowLogic.zoneName("Z5", labels)
        assertEquals("Science and APM", name)
        assertEquals("Z7", LeaveNowLogic.zoneName("Z7", labels))
        assertTrue(LeaveNowLogic.title(name).contains("Leave now: Science and APM"))
        assertTrue(LeaveNowLogic.title(name).contains("Keluar sekarang: Science and APM"))
        val body = LeaveNowLogic.body(name)
        assertTrue(body.contains("avoid routes through it"))
        assertTrue(body.contains("elakkan laluan"))
    }

    @Test
    fun `PN-08 same eventId is shown once (robot retry after LN-12)`() {
        val store = LeaveNowDedupeStore(InMemoryAlertStore())
        assertTrue(store.tryClaim("red_Z5_1796992157", now))
        assertFalse(store.tryClaim("red_Z5_1796992157", now + 15 * 60_000L))
    }

    @Test
    fun `PN-09 new red period or another zone is shown again`() {
        val store = LeaveNowDedupeStore(InMemoryAlertStore())
        assertTrue(store.tryClaim("red_Z5_1796992157", now))
        assertTrue(store.tryClaim("red_Z5_1797000000", now + 60_000L))
        assertTrue(store.tryClaim("red_Z6_1796992157", now + 60_000L))
    }

    @Test
    fun `PN-10 blank eventId never claims, old entries are forgotten after 7 days`() {
        val store = LeaveNowDedupeStore(InMemoryAlertStore())
        assertFalse(store.tryClaim("  ", now))
        assertTrue(store.tryClaim("red_Z5_1796992157", now))
        assertFalse(store.tryClaim("red_Z5_1796992157", now + 6 * day))
        assertTrue(store.tryClaim("red_Z5_1796992157", now + 8 * day))
    }

    @Test
    fun `PN-11 leave-now and rain warnings use different stores`() {
        val kv = InMemoryAlertStore()
        LeaveNowDedupeStore(kv).tryClaim("red_Z5_1796992157", now)
        assertEquals(setOf("seen_leave_now_events"), kv.sets.keys)
        assertTrue(kv.longs.isEmpty()) // no rain cooldown written
    }
}
