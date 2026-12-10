package my.edu.um.rainready

import my.edu.um.rainready.data.LocationHelper
import my.edu.um.rainready.data.ReportValidationRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM unit tests verifying report submission rules (zy):
 * - Photo count & zone validation
 * - Location rounding (~20 m) and UM campus bounds check
 * - Verified UM email check
 */
class ReportSubmissionTest {

    @Test
    fun photoCountAndZoneValidation_enforcesOneToThreePhotosAndValidZones() {
        assertFalse(ReportValidationRules.isValidPhotoCount(0))
        assertTrue(ReportValidationRules.isValidPhotoCount(1))
        assertTrue(ReportValidationRules.isValidPhotoCount(3))
        assertFalse(ReportValidationRules.isValidPhotoCount(4))

        assertTrue(ReportValidationRules.isValidZone("Z1"))
        assertTrue(ReportValidationRules.isValidZone("Z10"))
        assertFalse(ReportValidationRules.isValidZone("Z99"))
    }

    @Test
    fun locationRounding_roundsTo20mPrecision() {
        val rounded = LocationHelper.roundTo20m(3.120341, 101.654329)
        assertEquals(3.1204, rounded.lat, 0.00001)
        assertEquals(101.6544, rounded.lng, 0.00001)
    }

    @Test
    fun umBoundsCheck_acceptsCampusAndKK13_rejectsOutside() {
        assertTrue(ReportValidationRules.isInsideUm(3.1204, 101.6544))
        assertTrue(ReportValidationRules.isInsideUm(3.1190, 101.6387)) // Z3 / KK13
        assertFalse(ReportValidationRules.isInsideUm(3.1000, 101.6544)) // Outside UM
    }

    @Test
    fun umEmailCheck_acceptsSiswaAndStaff_rejectsGmail() {
        assertTrue(ReportValidationRules.isUmEmail("23110482@siswa.um.edu.my"))
        assertTrue(ReportValidationRules.isUmEmail("staff_demo@um.edu.my"))
        assertFalse(ReportValidationRules.isUmEmail("outsider@gmail.com"))
    }
}
