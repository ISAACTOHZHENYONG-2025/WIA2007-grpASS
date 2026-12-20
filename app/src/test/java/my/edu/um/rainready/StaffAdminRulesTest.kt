package my.edu.um.rainready

import my.edu.um.rainready.data.StaffAdminRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StaffAdminRulesTest {

    @Test
    fun displayNoticeText_fallsBackToEnglishWhenMalayBlank() {
        assertEquals(
            "Library closed due to flooding",
            StaffAdminRules.displayNoticeText(" Library closed due to flooding ", "  ", isMalay = true),
        )
        assertEquals(
            "Perpustakaan ditutup",
            StaffAdminRules.displayNoticeText("Library closed", " Perpustakaan ditutup ", isMalay = true),
        )
        assertEquals(
            "Library closed",
            StaffAdminRules.displayNoticeText("Library closed", "Perpustakaan ditutup", isMalay = false),
        )
    }

    @Test
    fun validateNotice_rejectsBlankEnglishAndTrimsValid() {
        assertTrue(StaffAdminRules.validateNotice("   ", "Notis").isFailure)
        val valid = StaffAdminRules.validateNotice("  Flood alert  ", "  Amaran banjir  ").getOrThrow()
        assertEquals("Flood alert" to "Amaran banjir", valid)
    }

    @Test
    fun validateOverride_enforcesValidZoneColourAndTwelveHourCap() {
        assertTrue(StaffAdminRules.validateOverride("Z99", "red", 6).isFailure)
        assertTrue(StaffAdminRules.validateOverride("Z1", "purple", 6).isFailure)
        assertEquals(0, StaffAdminRules.validateOverride("Z1", "", 6).getOrThrow())
        assertEquals(1, StaffAdminRules.validateOverride("Z1", "yellow", 0).getOrThrow())
        assertEquals(12, StaffAdminRules.validateOverride("Z1", "red", 24).getOrThrow())
        assertEquals(6, StaffAdminRules.validateOverride("Z10", "green", 6).getOrThrow())
    }

    @Test
    fun isEligibleForPhotoCleanup_checksFourteenDaysFromFixedOrCreated() {
        val now = 30L * 24 * 60 * 60 * 1000
        val day = 24L * 60 * 60 * 1000

        assertFalse(StaffAdminRules.isEligibleForPhotoCleanup(null, null, now))
        assertFalse(StaffAdminRules.isEligibleForPhotoCleanup(now - 20 * day, now - 13 * day, now))
        assertTrue(StaffAdminRules.isEligibleForPhotoCleanup(now - 20 * day, now - 14 * day, now))
        assertFalse(StaffAdminRules.isEligibleForPhotoCleanup(now - 13 * day, null, now))
        assertTrue(StaffAdminRules.isEligibleForPhotoCleanup(now - 15 * day, null, now))
        assertEquals(now - 14 * day, StaffAdminRules.cleanupCutoffMillis(now))
    }

    @Test
    fun timeToFixMinutes_computesDifferenceOrNull() {
        assertNull(StaffAdminRules.timeToFixMinutes(null, 120_000L))
        assertNull(StaffAdminRules.timeToFixMinutes(120_000L, null))
        assertNull(StaffAdminRules.timeToFixMinutes(200_000L, 100_000L))
        assertEquals(45L, StaffAdminRules.timeToFixMinutes(60_000L, 60_000L + 45 * 60_000L))
    }
}
