package my.edu.um.rainready

import com.google.firebase.Timestamp
import my.edu.um.rainready.data.ReportItem
import my.edu.um.rainready.data.ReportLimitRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.util.Date
import org.junit.Test

/**
 * Unit tests verifying FR3.1 & FR3.3 rules (zy):
 * 1. Open report duplicate check within 50 m (ignores >50 m, fixed, or stale >6h)
 * 2. 1 new report per zone per hour limit
 * 3. 5 reports per person per day limit + slot freed by deleting own report
 * 4. "Report a problem" flagging (1/student, hides photo at 3 flags)
 * 5. Delete own report ownership check
 */
class ReportLimitsAndModerationTest {

    @Test
    fun duplicateCheck_detectsOpenReportWithin50m() {
        val nowMs = System.currentTimeMillis()
        val openNearby = ReportItem(
            reportId = "R001",
            zoneId = "Z6",
            lat = 3.12030,
            lng = 101.65430,
            status = "unconfirmed",
            createdAt = Timestamp(Date(nowMs - 10 * 60 * 1000))
        )
        // ~22 m north (0.0002 deg lat ~= 22.2 m)
        val match = ReportLimitRules.findOpenDuplicateWithin50m(
            candidateLat = 3.12050,
            candidateLng = 101.65430,
            existingReports = listOf(openNearby),
            nowMs = nowMs
        )
        assertNotNull(match)
        assertEquals("R001", match?.reportId)
    }

    @Test
    fun duplicateCheck_allowsReportBeyond50m_orWhenExistingIsFixedOrStale() {
        val nowMs = System.currentTimeMillis()
        val farReport = ReportItem(
            reportId = "R_FAR",
            lat = 3.12130, // ~111 m north
            lng = 101.65430,
            status = "unconfirmed",
            createdAt = Timestamp(Date(nowMs - 10 * 60 * 1000))
        )
        val fixedNearby = ReportItem(
            reportId = "R_FIXED",
            lat = 3.12030,
            lng = 101.65430,
            status = "fixed",
            createdAt = Timestamp(Date(nowMs - 10 * 60 * 1000))
        )
        val staleNearby = ReportItem(
            reportId = "R_STALE",
            lat = 3.12030,
            lng = 101.65430,
            status = "confirmed",
            createdAt = Timestamp(Date(nowMs - 7L * 60 * 60 * 1000)) // 7h ago
        )
        val match = ReportLimitRules.findOpenDuplicateWithin50m(
            candidateLat = 3.12030,
            candidateLng = 101.65430,
            existingReports = listOf(farReport, fixedNearby, staleNearby),
            nowMs = nowMs
        )
        assertNull(match)
    }

    @Test
    fun zoneHourlyLimit_blocksSecondReportInSameZoneWithinOneHour() {
        assertTrue(ReportLimitRules.checkZoneHourlyLimit(0).isSuccess)
        assertTrue(ReportLimitRules.checkZoneHourlyLimit(1).isFailure)
    }

    @Test
    fun dailyUserLimit_blocksSixthReport_andFreesSlotWhenOwnReportDeleted() {
        assertTrue(ReportLimitRules.checkDailyUserLimit(4).isSuccess)
        // 5 active reports -> 6th blocked
        assertTrue(ReportLimitRules.checkDailyUserLimit(5).isFailure)
        // After deleting 1 own report -> active count drops from 5 to 4 -> slot freed
        val activeAfterDelete = 5 - 1
        assertTrue(ReportLimitRules.checkDailyUserLimit(activeAfterDelete).isSuccess)
    }

    @Test
    fun flagging_blocksDuplicateFlag_andHidesPhotoAtThirdFlag() {
        val flag1 = ReportLimitRules.validateFlag(false, "face visible", 0).getOrThrow()
        assertEquals(1, flag1.newFlagCount)
        assertFalse(flag1.photoHidden)

        val flag3 = ReportLimitRules.validateFlag(false, "spam", 2).getOrThrow()
        assertEquals(3, flag3.newFlagCount)
        assertTrue(flag3.photoHidden)
        assertTrue(ReportLimitRules.shouldHidePhotos(3))

        // Duplicate flag by same user rejected
        assertTrue(ReportLimitRules.validateFlag(true, "wrong place", 1).isFailure)
    }

    @Test
    fun deleteOwnership_allowsOwnerAndStaff_rejectsOtherStudents() {
        assertTrue(ReportLimitRules.canDeleteReport("uid_ali", "uid_ali", isStaff = false))
        assertTrue(ReportLimitRules.canDeleteReport("uid_staff", "uid_ali", isStaff = true))
        assertFalse(ReportLimitRules.canDeleteReport("uid_bala", "uid_ali", isStaff = false))
    }
}
