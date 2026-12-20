package my.edu.um.rainready

import my.edu.um.rainready.ui.translateAuthMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UmAuthErrorMappingTest {

    @Test
    fun createAccount_mapsEmailAlreadyInUse() {
        val message = UmAuth.mapAuthError(
            action = UmAuth.AuthAction.CREATE_ACCOUNT,
            errorCode = "ERROR_EMAIL_ALREADY_IN_USE"
        )
        assertEquals(
            "An account with this UM email already exists. Try Sign in or Forgot password.",
            message
        )
    }

    @Test
    fun createAccount_mapsWeakPasswordAndPasswordPolicy() {
        val weak = UmAuth.mapAuthError(
            action = UmAuth.AuthAction.CREATE_ACCOUNT,
            errorCode = "ERROR_WEAK_PASSWORD"
        )
        assertTrue(weak.contains("too weak", ignoreCase = true))
        assertTrue(weak.contains("symbol", ignoreCase = true))

        val policy = UmAuth.mapAuthError(
            action = UmAuth.AuthAction.CREATE_ACCOUNT,
            errorCode = "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS"
        )
        assertTrue(policy.contains("password policy", ignoreCase = true))
    }

    @Test
    fun allActions_mapNetworkRateLimitAndOperationNotAllowed() {
        for (action in UmAuth.AuthAction.entries) {
            assertEquals(
                "No internet connection. Check your network and try again.",
                UmAuth.mapAuthError(action = action, errorCode = null, isNetworkError = true)
            )
            assertEquals(
                "Too many attempts. Wait a moment and try again.",
                UmAuth.mapAuthError(action = action, errorCode = null, isTooManyRequests = true)
            )
            assertEquals(
                "Email/password sign-in is not enabled for this Firebase project.",
                UmAuth.mapAuthError(action = action, errorCode = "ERROR_OPERATION_NOT_ALLOWED")
            )
        }
    }

    @Test
    fun allActions_mapInvalidEmailConsistently() {
        for (action in UmAuth.AuthAction.entries) {
            assertEquals(
                "Enter a valid UM email address.",
                UmAuth.mapAuthError(action = action, errorCode = "ERROR_INVALID_EMAIL")
            )
        }
    }

    @Test
    fun signInAndResendVerification_mapInvalidCredentialAndDisabledUser() {
        for (action in listOf(UmAuth.AuthAction.SIGN_IN, UmAuth.AuthAction.RESEND_VERIFICATION)) {
            assertEquals(
                "Incorrect UM email or password.",
                UmAuth.mapAuthError(action, "ERROR_INVALID_CREDENTIAL")
            )
            assertEquals(
                "Incorrect UM email or password.",
                UmAuth.mapAuthError(action, "ERROR_WRONG_PASSWORD")
            )
            assertEquals(
                "Incorrect UM email or password.",
                UmAuth.mapAuthError(action, "ERROR_USER_NOT_FOUND")
            )
            assertEquals(
                "This account has been disabled. Contact the RainReady team.",
                UmAuth.mapAuthError(action, "ERROR_USER_DISABLED")
            )
        }
    }

    @Test
    fun nullErrorCode_usesCleanFallbackAndTranslatesToMalay() {
        for (action in UmAuth.AuthAction.entries) {
            val english = UmAuth.mapAuthError(action = action, errorCode = null)
            val malay = translateAuthMessage(english, isMalay = true)
            assertNotEquals("Expected Malay translation for: $english", english, malay)
        }
    }

    @Test
    fun unknownErrorCode_isSurfacedAndTranslatedToMalayForAllActions() {
        for (action in UmAuth.AuthAction.entries) {
            val english = UmAuth.mapAuthError(action = action, errorCode = "ERROR_CUSTOM_TEST")
            assertTrue(english.contains("ERROR_CUSTOM_TEST"))

            val malay = translateAuthMessage(english, isMalay = true)
            assertNotEquals("Expected Malay translation for: $english", english, malay)
            assertTrue(malay.contains("ERROR_CUSTOM_TEST"))
        }
    }

    @Test
    fun knownErrorMessages_haveMalayTranslations() {
        val knownMessages = listOf(
            UmAuth.mapAuthError(UmAuth.AuthAction.CREATE_ACCOUNT, "ERROR_EMAIL_ALREADY_IN_USE"),
            UmAuth.mapAuthError(UmAuth.AuthAction.CREATE_ACCOUNT, "ERROR_WEAK_PASSWORD"),
            UmAuth.mapAuthError(UmAuth.AuthAction.CREATE_ACCOUNT, "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS"),
            UmAuth.mapAuthError(UmAuth.AuthAction.SIGN_IN, "ERROR_INVALID_CREDENTIAL"),
            UmAuth.mapAuthError(UmAuth.AuthAction.SIGN_IN, "ERROR_USER_DISABLED"),
            UmAuth.mapAuthError(UmAuth.AuthAction.SIGN_IN, "ERROR_OPERATION_NOT_ALLOWED"),
            UmAuth.mapAuthError(UmAuth.AuthAction.SIGN_IN, null, isNetworkError = true),
            UmAuth.mapAuthError(UmAuth.AuthAction.SIGN_IN, null, isTooManyRequests = true)
        )

        for (english in knownMessages) {
            val malay = translateAuthMessage(english, isMalay = true)
            assertNotEquals("Missing Malay translation for: $english", english, malay)
        }
    }
}
