package my.edu.um.rainready

import android.util.Log
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import java.util.Locale

/**
 * Pure FR1.3 & NFR2 UM email normalization and domain validation rules (JVM unit-testable).
 */
object UmEmailRules {
    val ALLOWED_DOMAINS: Set<String> = setOf("siswa.um.edu.my", "um.edu.my")

    private val EMAIL_REGEX = Regex(
        "^[a-zA-Z0-9+._%\\-]{1,256}@[a-zA-Z0-9][a-zA-Z0-9\\-]{0,64}(\\.[a-zA-Z0-9][a-zA-Z0-9\\-]{0,25})+$"
    )

    fun normalize(email: String?): String =
        email?.trim()?.lowercase(Locale.ROOT).orEmpty()

    fun isValidUmEmail(email: String?): Boolean {
        val clean = normalize(email)
        if (clean.isEmpty() || !EMAIL_REGEX.matches(clean)) return false
        val localPart = clean.substringBefore("@")
        if (localPart.startsWith('.') || localPart.endsWith('.') || ".." in localPart) return false
        val domain = clean.substringAfterLast("@", "")
        return domain in ALLOWED_DOMAINS
    }
}

object UmAuth {
    private const val TAG = "UmAuth"
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    internal enum class AuthAction {
        CREATE_ACCOUNT,
        SIGN_IN,
        RESEND_VERIFICATION,
        RESET_PASSWORD
    }

    internal fun mapAuthError(
        action: AuthAction,
        errorCode: String?,
        isNetworkError: Boolean = false,
        isTooManyRequests: Boolean = false
    ): String {
        if (isNetworkError || errorCode == "ERROR_NETWORK_REQUEST_FAILED") {
            return "No internet connection. Check your network and try again."
        }
        if (isTooManyRequests || errorCode == "ERROR_TOO_MANY_REQUESTS") {
            return "Too many attempts. Wait a moment and try again."
        }
        if (errorCode == "ERROR_OPERATION_NOT_ALLOWED") {
            return "Email/password sign-in is not enabled for this Firebase project."
        }

        return when (action) {
            AuthAction.CREATE_ACCOUNT -> when (errorCode) {
                "ERROR_EMAIL_ALREADY_IN_USE" ->
                    "An account with this UM email already exists. Try Sign in or Forgot password."

                "ERROR_WEAK_PASSWORD" ->
                    "Password is too weak. Use at least 6 characters with upper/lowercase letters, numbers, and a symbol."

                "ERROR_PASSWORD_DOES_NOT_MEET_REQUIREMENTS" ->
                    "Password does not meet the project password policy. Mix upper/lowercase letters, numbers, and a symbol."

                "ERROR_INVALID_EMAIL" ->
                    "Enter a valid UM email address."

                else -> if (!errorCode.isNullOrBlank()) {
                    "Could not create account ($errorCode). Check your details and try again."
                } else {
                    "Could not create account. Check your details and connection."
                }
            }

            AuthAction.SIGN_IN -> when (errorCode) {
                "ERROR_INVALID_CREDENTIAL",
                "ERROR_WRONG_PASSWORD",
                "ERROR_USER_NOT_FOUND" ->
                    "Incorrect UM email or password."

                "ERROR_USER_DISABLED" ->
                    "This account has been disabled. Contact the RainReady team."

                "ERROR_INVALID_EMAIL" ->
                    "Enter a valid UM email address."

                else -> if (!errorCode.isNullOrBlank()) {
                    "Sign-in failed ($errorCode). Check your details and connection."
                } else {
                    "Sign-in failed. Check your details and connection."
                }
            }

            AuthAction.RESEND_VERIFICATION -> when (errorCode) {
                "ERROR_INVALID_CREDENTIAL",
                "ERROR_WRONG_PASSWORD",
                "ERROR_USER_NOT_FOUND" ->
                    "Incorrect UM email or password."

                "ERROR_USER_DISABLED" ->
                    "This account has been disabled. Contact the RainReady team."

                "ERROR_INVALID_EMAIL" ->
                    "Enter a valid UM email address."

                else -> if (!errorCode.isNullOrBlank()) {
                    "Could not verify account ($errorCode). Check your email, password, and connection."
                } else {
                    "Check your email, password, and connection."
                }
            }

            AuthAction.RESET_PASSWORD -> when (errorCode) {
                "ERROR_INVALID_EMAIL" ->
                    "Enter a valid UM email address."

                else -> if (!errorCode.isNullOrBlank()) {
                    "Could not request a password reset ($errorCode). Check your connection and try again."
                } else {
                    "Could not request a password reset. Check your connection and try again."
                }
            }
        }
    }

    private fun mapException(action: AuthAction, exception: Exception?): String {
        val code = when (exception) {
            is FirebaseAuthWeakPasswordException -> exception.errorCode.ifBlank { "ERROR_WEAK_PASSWORD" }
            is FirebaseAuthUserCollisionException -> exception.errorCode.ifBlank { "ERROR_EMAIL_ALREADY_IN_USE" }
            is FirebaseAuthInvalidCredentialsException -> exception.errorCode.ifBlank { "ERROR_INVALID_CREDENTIAL" }
            is FirebaseAuthException -> exception.errorCode.takeIf { it.isNotBlank() }
            else -> null
        }
        return mapAuthError(
            action = action,
            errorCode = code,
            isNetworkError = exception is FirebaseNetworkException,
            isTooManyRequests = exception is FirebaseTooManyRequestsException
        )
    }

    private fun normalized(email: String): String = UmEmailRules.normalize(email)

    private fun validEmail(email: String): Boolean = UmEmailRules.isValidUmEmail(email)

    fun createAccount(
        email: String,
        password: String,
        onResult: (String) -> Unit
    ) {
        val cleanEmail = normalized(email)

        if (!validEmail(cleanEmail)) {
            onResult("Enter a valid UM email address.")
            return
        }

        if (password.length < 6) {
            onResult("Use a password with at least 6 characters.")
            return
        }

        auth.createUserWithEmailAndPassword(cleanEmail, password)
            .addOnSuccessListener { result ->
                val user = result.user
                if (user == null) {
                    onResult("Account could not be loaded. Try signing in.")
                    return@addOnSuccessListener
                }

                user.sendEmailVerification()
                    .addOnSuccessListener {
                        auth.signOut()
                        onResult(
                            "Account created. Check your email and verify " +
                                    "it before signing in."
                        )
                    }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "sendEmailVerification failed after createAccount", e)
                        auth.signOut()
                        onResult(
                            "Account created, but verification email failed. " +
                                    "Use Resend verification when available."
                        )
                    }
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "createAccount failed", e)
                onResult(mapException(AuthAction.CREATE_ACCOUNT, e))
            }
    }

    fun signIn(
        email: String,
        password: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val cleanEmail = normalized(email)

        if (!validEmail(cleanEmail) || password.isBlank()) {
            onResult(false, "Enter your UM email and password.")
            return
        }

        auth.signInWithEmailAndPassword(cleanEmail, password)
            .addOnSuccessListener { result ->
                if (result.user?.isEmailVerified == true) {
                    onResult(true, "Signed in successfully.")
                } else {
                    auth.signOut()
                    onResult(false, "Verify your email before signing in.")
                }
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "signIn failed", e)
                onResult(false, mapException(AuthAction.SIGN_IN, e))
            }
    }

    fun resendVerification(
        email: String,
        password: String,
        onResult: (String) -> Unit
    ) {
        val cleanEmail = normalized(email)

        if (!validEmail(cleanEmail) || password.isBlank()) {
            onResult("Enter your UM email and password.")
            return
        }

        auth.signInWithEmailAndPassword(cleanEmail, password)
            .addOnSuccessListener { result ->
                val user = result.user

                when {
                    user == null -> {
                        auth.signOut()
                        onResult("Could not load your account. Try again.")
                    }

                    user.isEmailVerified -> {
                        auth.signOut()
                        onResult("Your email is already verified. Tap Sign in.")
                    }

                    else -> {
                        user.sendEmailVerification().addOnCompleteListener { task ->
                            if (!task.isSuccessful) {
                                Log.w(TAG, "resendVerification email failed", task.exception)
                            }
                            auth.signOut()
                            onResult(
                                if (task.isSuccessful) {
                                    "Verification email sent. Check your inbox."
                                } else {
                                    "Could not send the email. Try again later."
                                }
                            )
                        }
                    }
                }
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "resendVerification signIn failed", e)
                onResult(mapException(AuthAction.RESEND_VERIFICATION, e))
            }
    }

    fun resetPassword(email: String, onResult: (String) -> Unit) {
        val cleanEmail = normalized(email)
        if (!validEmail(cleanEmail)) {
            onResult("Enter a valid UM email address.")
            return
        }
        auth.sendPasswordResetEmail(cleanEmail).addOnCompleteListener { task ->
            if (!task.isSuccessful) {
                Log.w(TAG, "resetPassword failed", task.exception)
            }
            onResult(if (task.isSuccessful) {
                "If an account exists, check your email for a password reset link."
            } else {
                mapException(AuthAction.RESET_PASSWORD, task.exception)
            })
        }
    }

    fun signOut() {
        auth.signOut()
    }
}

