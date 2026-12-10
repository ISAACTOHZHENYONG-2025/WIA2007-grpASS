package my.edu.um.rainready

import my.edu.um.rainready.data.ReportRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * Pure JVM unit tests for FR1.3 & NFR2 UM email domain validation ([ReportRepository.isUmEmail])
 * and EN/BM auth feedback localization (`SignInScreenKt.translateAuthMessage`).
 *
 * Note on [UmAuth]: `UmAuth` eagerly initializes `FirebaseAuth.getInstance()` in its object
 * initializer and calls `android.util.Patterns.EMAIL_ADDRESS` (null in the Android JVM stub jar),
 * so `UmAuth` itself cannot be initialized on a plain JVM without refactoring it to inject/extract
 * a pure validator. These tests therefore exercise the pure production code paths available on JVM.
 */
class UmEmailAuthValidationTest {

    private val repository: ReportRepository by lazy { allocateReportRepositoryWithoutFirebase() }

    private val translateAuthMessageMethod by lazy {
        Class.forName("my.edu.um.rainready.ui.SignInScreenKt")
            .getDeclaredMethod("translateAuthMessage", String::class.java, Boolean::class.javaPrimitiveType)
            .apply { isAccessible = true }
    }

    private fun translateAuthMessage(message: String, isMalay: Boolean): String =
        translateAuthMessageMethod.invoke(null, message, isMalay) as String

    @Test
    fun isUmEmail_acceptsStudentAndStaffDomains() {
        assertTrue(repository.isUmEmail("23110482@siswa.um.edu.my"))
        assertTrue(repository.isUmEmail("23110482+rainready@siswa.um.edu.my"))
        assertTrue(repository.isUmEmail("student.name@siswa.um.edu.my"))
        assertTrue(repository.isUmEmail("staff@um.edu.my"))
        assertTrue(repository.isUmEmail("jpphb.admin@um.edu.my"))
    }

    @Test
    fun isUmEmail_trimsWhitespaceAndIgnoresCase() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertTrue(repository.isUmEmail("  23110482@SISWA.UM.EDU.MY  "))
            assertTrue(repository.isUmEmail("\tStaff.Demo@Um.Edu.My\n"))
            assertTrue(repository.isUmEmail(" user@SIswa.um.edu.my "))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun isUmEmail_rejectsNonUmAndLookalikeDomains() {
        val rejected = listOf(
            "student@gmail.com",
            "student@yahoo.com",
            "student@siswa.um.edu.my.evil.com",
            "student@um.edu.my.attacker.org",
            "student@notum.edu.my",
            "student@fake-um.edu.my",
            "student@sub.um.edu.my",
            "student@sub.siswa.um.edu.my",
            "student@siswa.edu.my",
            "student@um.my",
            "student@um.edu",
            "student@um.edu.my.",
            "student@siswa.um.edu.my.",
        )
        for (email in rejected) {
            assertFalse("Expected non-UM email to be rejected: $email", repository.isUmEmail(email))
        }
    }

    @Test
    fun isUmEmail_rejectsNullBlankAndMissingAtSymbol() {
        assertFalse(repository.isUmEmail(null))
        assertFalse(repository.isUmEmail(""))
        assertFalse(repository.isUmEmail("   "))
        assertFalse(repository.isUmEmail("\t\n"))
        assertFalse(repository.isUmEmail("siswa.um.edu.my"))
        assertFalse(repository.isUmEmail("um.edu.my"))
        assertFalse(repository.isUmEmail("23110482"))
        assertFalse(repository.isUmEmail("23110482@"))
    }

    @Test
    fun translateAuthMessage_englishModeReturnsAllUmAuthMessagesUnchanged() {
        for (message in ALL_UM_AUTH_MESSAGES) {
            assertEquals(message, translateAuthMessage(message, isMalay = false))
        }
        val unknown = "Unexpected auth state."
        assertEquals(unknown, translateAuthMessage(unknown, isMalay = false))
    }

    @Test
    fun translateAuthMessage_malayModeTranslatesAllUmAuthMessagesAndPreservesUnknown() {
        assertEquals(
            "Masukkan alamat e-mel UM yang sah.",
            translateAuthMessage("Enter a valid UM email address.", isMalay = true),
        )
        assertEquals(
            "Gunakan kata laluan sekurang-kurangnya 6 aksara.",
            translateAuthMessage("Use a password with at least 6 characters.", isMalay = true),
        )
        assertEquals(
            "Masukkan e-mel UM dan kata laluan anda.",
            translateAuthMessage("Enter your UM email and password.", isMalay = true),
        )
        assertEquals(
            "Sahkan e-mel anda sebelum log masuk.",
            translateAuthMessage("Verify your email before signing in.", isMalay = true),
        )

        for (message in ALL_UM_AUTH_MESSAGES) {
            val translated = translateAuthMessage(message, isMalay = true)
            assertTrue("Missing Malay translation for: $message", translated.isNotBlank())
            assertNotEquals("Expected Malay translation to differ from English: $message", message, translated)
        }

        val unknown = "Unexpected auth state."
        assertEquals(unknown, translateAuthMessage(unknown, isMalay = true))
    }

    companion object {
        private val ALL_UM_AUTH_MESSAGES = listOf(
            "Enter a valid UM email address.",
            "Use a password with at least 6 characters.",
            "Account could not be loaded. Try signing in.",
            "Account created. Check your email and verify it before signing in.",
            "Account created, but verification email failed. Use Resend verification when available.",
            "Could not create account. It may already exist, or the password may not meet the project policy.",
            "Enter your UM email and password.",
            "Signed in successfully.",
            "Verify your email before signing in.",
            "Sign-in failed. Check your details and connection.",
            "Could not load your account. Try again.",
            "Your email is already verified. Tap Sign in.",
            "Verification email sent. Check your inbox.",
            "Could not send the email. Try again later.",
            "Check your email, password, and connection.",
            "If an account exists, check your email for a password reset link.",
            "Could not request a password reset. Check your connection and try again.",
        )

        /**
         * Allocates [ReportRepository] without invoking its primary constructor's default
         * `FirebaseAuth.getInstance()` / `FirebaseFirestore.getInstance()` arguments so pure
         * instance helpers (`isUmEmail`, `isInsideUm`) can be tested on JVM without modifying
         * production files or adding mocking dependencies.
         */
        internal fun allocateReportRepositoryWithoutFirebase(): ReportRepository {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val field = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
            val unsafe = field.get(null)
            val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)
            return allocate.invoke(unsafe, ReportRepository::class.java) as ReportRepository
        }
    }
}
