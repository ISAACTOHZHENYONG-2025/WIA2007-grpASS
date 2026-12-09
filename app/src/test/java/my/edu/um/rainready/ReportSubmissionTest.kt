package my.edu.um.rainready

import android.graphics.Bitmap
import kotlinx.coroutines.runBlocking
import my.edu.um.rainready.data.FailClosedBlurProcessor
import my.edu.um.rainready.data.LocationHelper
import my.edu.um.rainready.data.ReportRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying successful & failed report submission paths (zy):
 * - Blur failure blocks upload (FailClosedBlurProcessor)
 * - Location rounding (~20 m) and UM campus bounds check
 * - Verified UM email check
 */
class ReportSubmissionTest {

    @Test
    fun failClosedBlurProcessor_blocksUploadWhenBlurNotConnected() = runBlocking {
        val dummyBitmap = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        val result = FailClosedBlurProcessor.blurFaces(dummyBitmap)
        assertTrue(result.isFailure)
    }

    @Test
    fun locationRounding_roundsTo20mPrecision() {
        val rounded = LocationHelper.roundTo20m(3.120341, 101.654329)
        assertEquals(3.1204, rounded.lat, 0.00001)
        assertEquals(101.6544, rounded.lng, 0.00001)
    }

    @Test
    fun umBoundsCheck_acceptsCampusAndKK13_rejectsOutside() {
        val repo = ReportRepository()
        assertTrue(repo.isInsideUm(3.1204, 101.6544))
        assertTrue(repo.isInsideUm(3.1190, 101.6387)) // Z3 / KK13
        assertFalse(repo.isInsideUm(3.1000, 101.6544)) // Outside UM
    }

    @Test
    fun umEmailCheck_acceptsSiswaAndStaff_rejectsGmail() {
        val repo = ReportRepository()
        assertTrue(repo.isUmEmail("23110482@siswa.um.edu.my"))
        assertTrue(repo.isUmEmail("staff_demo@um.edu.my"))
        assertFalse(repo.isUmEmail("outsider@gmail.com"))
    }
}
