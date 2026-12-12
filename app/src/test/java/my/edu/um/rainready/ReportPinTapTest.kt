package my.edu.um.rainready

import com.google.firebase.Timestamp
import my.edu.um.rainready.data.ReportLookup
import my.edu.um.rainready.ui.map.PinHit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Tapping a report pin on the map opens that report's card (FR3.2; BLK-01 in the E2E test plan). */
class ReportPinTapTest {

    @Test
    fun noPinNearTheTap_opensNothing() {
        assertNull(PinHit.nearest(100f, 100f, emptyList()))
    }

    @Test
    fun onePinNearTheTap_opensIt() {
        assertEquals("r1", PinHit.nearest(100f, 100f, listOf(PinHit("r1", 130f, 90f))))
    }

    @Test
    fun overlappingPins_theHeadNearestTheFingerWins() {
        val pins = listOf(PinHit("far", 140f, 100f), PinHit("near", 105f, 96f), PinHit("left", 60f, 100f))
        assertEquals("near", PinHit.nearest(100f, 100f, pins))
    }

    @Test
    fun twoPinsAtTheSameDistance_theFirstWins() {
        val pins = listOf(PinHit("a", 90f, 100f), PinHit("b", 110f, 100f))
        assertEquals("a", PinHit.nearest(100f, 100f, pins))
    }

    @Test
    fun aReportDocument_becomesTheCardsReport() {
        val created = Timestamp(1_797_033_600L, 0)
        val report = ReportLookup.toReportItem(
            "abc123",
            mapOf(
                "reportId" to "abc123",
                "zoneId" to "Z5",
                "category" to "fallen tree",
                "note" to "Tree across the path",
                "lat" to 3.1201,
                "lng" to 101.6542,
                "createdAt" to created,
                "status" to "unconfirmed",
                // Firestore gives whole numbers back as Long.
                "confirmCount" to 2L,
                "photoCount" to 1L,
                "flagCount" to 0L,
                "fixedAt" to null,
            ),
        )
        assertEquals("abc123", report.reportId)
        assertEquals("Z5", report.zoneId)
        assertEquals("fallen tree", report.category)
        assertEquals("Tree across the path", report.note)
        assertEquals(3.1201, report.lat, 0.0)
        assertEquals(101.6542, report.lng, 0.0)
        assertEquals(created, report.createdAt)
        assertEquals("unconfirmed", report.status)
        assertEquals(2, report.confirmCount)
        assertEquals(1, report.photoCount)
        assertEquals(0, report.flagCount)
        assertNull(report.fixedAt)
    }

    @Test
    fun missingOrWronglyTypedFields_getTheDefaultsOfANewReport() {
        val report = ReportLookup.toReportItem(
            "x1",
            mapOf("zoneId" to 5, "status" to null, "confirmCount" to "three", "lat" to "3.12", "fixedAt" to "yesterday"),
        )
        assertEquals("x1", report.reportId)
        assertEquals("", report.zoneId)
        assertEquals("flood", report.category)
        assertEquals("", report.note)
        assertEquals("unconfirmed", report.status)
        assertEquals(1, report.confirmCount)
        assertEquals(0.0, report.lat, 0.0)
        assertEquals(0, report.photoCount)
        assertEquals(0, report.flagCount)
        assertNull(report.fixedAt)
    }

    @Test
    fun aFixedReport_keepsItsFixedTime() {
        val fixed = Timestamp(1_797_037_200L, 0)
        val report = ReportLookup.toReportItem("f1", mapOf("status" to "fixed", "fixedAt" to fixed))
        assertEquals("fixed", report.status)
        assertEquals(fixed, report.fixedAt)
    }
}
