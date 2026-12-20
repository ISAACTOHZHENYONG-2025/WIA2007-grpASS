package my.edu.um.rainready

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * Pure JVM unit tests for FR1.3 & NFR2 UM email validation ([UmEmailRules] and [UmAuth]
 * early-return validation guards) and EN/BM auth feedback localization
 * (`SignInScreenKt.translateAuthMessage`).
 */
class UmEmailAuthValidationTest {

    private val translateAuthMessageMethod by lazy {
        Class.forName("my.edu.um.rainready.ui.SignInScreenKt")
            .getDeclaredMethod("translateAuthMessage", String::class.java, Boolean::class.javaPrimitiveType)
            .apply { isAccessible = true }
    }

    private fun translateAuthMessage(message: String, isMalay: Boolean): String =
        translateAuthMessageMethod.invoke(null, message, isMalay) as String

    @Test
    fun umEmailRules_acceptsStudentAndStaffDomains() {
        assertTrue(UmEmailRules.isValidUmEmail("23110482@siswa.um.edu.my"))
        assertTrue(UmEmailRules.isValidUmEmail("23110482+rainready@siswa.um.edu.my"))
        assertTrue(UmEmailRules.isValidUmEmail("student.name@siswa.um.edu.my"))
        assertTrue(UmEmailRules.isValidUmEmail("staff@um.edu.my"))
        assertTrue(UmEmailRules.isValidUmEmail("jpphb.admin@um.edu.my"))
    }

    @Test
    fun umEmailRules_trimsWhitespaceIgnoresCaseAndIsLocaleSafe() {
        assertEquals("23110482@siswa.um.edu.my", UmEmailRules.normalize("  23110482@SISWA.UM.EDU.MY  "))
        assertEquals("", UmEmailRules.normalize(null))

        val previous = Locale.getDefault()
        try {
            // Turkish locale turns 'I' into dotless 'ı' unless Locale.ROOT is used.
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertTrue(UmEmailRules.isValidUmEmail("  23110482@SISWA.UM.EDU.MY  "))
            assertTrue(UmEmailRules.isValidUmEmail("\tStaff.Demo@Um.Edu.My\n"))
            assertTrue(UmEmailRules.isValidUmEmail(" user@SIswa.um.edu.my "))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun umEmailRules_rejectsNonUmAndLookalikeDomains() {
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
            assertFalse("Expected non-UM email to be rejected: $email", UmEmailRules.isValidUmEmail(email))
        }
    }

    @Test
    fun umEmailRules_rejectsNullBlankAndMalformedEmails() {
        val malformed = listOf(
            null,
            "",
            "   ",
            "\t\n",
            "siswa.um.edu.my",
            "um.edu.my",
            "23110482",
            "23110482@",
            "@siswa.um.edu.my",
            "@um.edu.my",
            "a b@um.edu.my",
            "evil@gmail.com@um.edu.my",
            ".student@siswa.um.edu.my",
            "student.@siswa.um.edu.my",
            "stu..dent@siswa.um.edu.my",
        )
        for (email in malformed) {
            assertFalse("Expected malformed email to be rejected: $email", UmEmailRules.isValidUmEmail(email))
        }
    }

    @Test
    fun umAuth_validationGuardsRejectInvalidInputsBeforeTouchingFirebase() {
        var createMsg = ""
        UmAuth.createAccount("student@gmail.com", "password123") { createMsg = it }
        assertEquals("Enter a valid UM email address.", createMsg)

        UmAuth.createAccount("23110482@siswa.um.edu.my", "12345") { createMsg = it }
        assertEquals("Use a password with at least 6 characters.", createMsg)

        var signInSuccess = true
        var signInMsg = ""
        UmAuth.signIn("student@gmail.com", "password123") { ok, msg ->
            signInSuccess = ok
            signInMsg = msg
        }
        assertFalse(signInSuccess)
        assertEquals("Enter your UM email and password.", signInMsg)

        signInSuccess = true
        signInMsg = ""
        UmAuth.signIn("23110482@siswa.um.edu.my", "   ") { ok, msg ->
            signInSuccess = ok
            signInMsg = msg
        }
        assertFalse(signInSuccess)
        assertEquals("Enter your UM email and password.", signInMsg)

        var resendMsg = ""
        UmAuth.resendVerification("@um.edu.my", "password123") { resendMsg = it }
        assertEquals("Enter your UM email and password.", resendMsg)

        var resetMsg = ""
        UmAuth.resetPassword("not-um@example.com") { resetMsg = it }
        assertEquals("Enter a valid UM email address.", resetMsg)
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
            "An account with this UM email already exists. Try Sign in or Forgot password.",
            "Password is too weak. Use at least 6 characters with upper/lowercase letters, numbers, and a symbol.",
            "Password does not meet the project password policy. Mix upper/lowercase letters, numbers, and a symbol.",
            "No internet connection. Check your network and try again.",
            "Too many attempts. Wait a moment and try again.",
            "Email/password sign-in is not enabled for this Firebase project.",
            "Could not create account. Check your details and connection.",
            "Incorrect UM email or password.",
            "This account has been disabled. Contact the RainReady team.",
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
    }
}
