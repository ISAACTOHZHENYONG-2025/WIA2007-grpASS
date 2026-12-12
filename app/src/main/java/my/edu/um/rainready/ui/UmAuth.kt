package my.edu.um.rainready

import com.google.firebase.auth.FirebaseAuth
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
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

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
                    .addOnFailureListener {
                        auth.signOut()
                        onResult(
                            "Account created, but verification email failed. " +
                                    "Use Resend verification when available."
                        )
                    }
            }
            .addOnFailureListener {
                onResult(
                    "Could not create account. It may already exist, " +
                            "or the password may not meet the project policy."
                )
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
            .addOnFailureListener {
                onResult(
                    false,
                    "Sign-in failed. Check your details and connection."
                )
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
            .addOnFailureListener {
                onResult("Check your email, password, and connection.")
            }
    }
    fun resetPassword(email: String, onResult: (String) -> Unit) {
        val cleanEmail = normalized(email)
        if (!validEmail(cleanEmail)) {
            onResult("Enter a valid UM email address.")
            return
        }
        auth.sendPasswordResetEmail(cleanEmail).addOnCompleteListener { task ->
            onResult(if (task.isSuccessful) {
                "If an account exists, check your email for a password reset link."
            } else {
                "Could not request a password reset. Check your connection and try again."
            })
        }
    }

    fun signOut() {
        auth.signOut()
    }
}

