package my.edu.um.rainready.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import my.edu.um.rainready.R
import my.edu.um.rainready.UmAuth

internal fun translateAuthMessage(message: String, isMalay: Boolean): String {
    if (!isMalay) return message

    return when (message) {
        "Enter a valid UM email address." ->
            "Masukkan alamat e-mel UM yang sah."

        "Use a password with at least 6 characters." ->
            "Gunakan kata laluan sekurang-kurangnya 6 aksara."

        "Account could not be loaded. Try signing in." ->
            "Akaun tidak dapat dimuatkan. Cuba log masuk."

        "Account created. Check your email and verify it before signing in." ->
            "Akaun telah dibuat. Semak dan sahkan e-mel anda sebelum log masuk."

        "Account created, but verification email failed. Use Resend verification when available." ->
            "Akaun telah dibuat, tetapi e-mel pengesahan gagal dihantar. Gunakan Hantar semula pengesahan."

        "An account with this UM email already exists. Try Sign in or Forgot password." ->
            "Akaun dengan e-mel UM ini sudah wujud. Cuba Log masuk atau Lupa kata laluan."

        "Password is too weak. Use at least 6 characters with upper/lowercase letters, numbers, and a symbol." ->
            "Kata laluan terlalu lemah. Gunakan sekurang-kurangnya 6 aksara dengan huruf besar/kecil, nombor dan simbol."

        "Password does not meet the project password policy. Mix upper/lowercase letters, numbers, and a symbol." ->
            "Kata laluan tidak memenuhi syarat projek. Gabungkan huruf besar/kecil, nombor dan simbol."

        "No internet connection. Check your network and try again." ->
            "Tiada sambungan internet. Semak rangkaian anda dan cuba lagi."

        "Too many attempts. Wait a moment and try again." ->
            "Terlalu banyak percubaan. Tunggu sebentar dan cuba lagi."

        "Email/password sign-in is not enabled for this Firebase project." ->
            "Log masuk e-mel/kata laluan belum diaktifkan untuk projek Firebase ini."

        "Could not create account. Check your details and connection." ->
            "Akaun tidak dapat dibuat. Semak maklumat dan sambungan anda."

        "Incorrect UM email or password." ->
            "E-mel UM atau kata laluan tidak tepat."

        "This account has been disabled. Contact the RainReady team." ->
            "Akaun ini telah dinyahaktifkan. Hubungi pasukan RainReady."

        "Enter your UM email and password." ->
            "Masukkan e-mel UM dan kata laluan anda."

        "Signed in successfully." ->
            "Log masuk berjaya."

        "Verify your email before signing in." ->
            "Sahkan e-mel anda sebelum log masuk."

        "Sign-in failed. Check your details and connection." ->
            "Log masuk gagal. Semak maklumat dan sambungan anda."

        "Could not load your account. Try again." ->
            "Akaun tidak dapat dimuatkan. Cuba lagi."

        "Your email is already verified. Tap Sign in." ->
            "E-mel anda sudah disahkan. Tekan Log masuk."

        "Verification email sent. Check your inbox." ->
            "E-mel pengesahan telah dihantar. Semak peti masuk anda."

        "Could not send the email. Try again later." ->
            "E-mel tidak dapat dihantar. Cuba lagi kemudian."

        "Check your email, password, and connection." ->
            "Semak e-mel, kata laluan dan sambungan anda."

        "If an account exists, check your email for a password reset link." ->
            "Jika akaun wujud, semak e-mel anda untuk pautan menetapkan semula kata laluan."
        "Could not request a password reset. Check your connection and try again." ->
            "Permintaan menetapkan semula kata laluan gagal. Semak sambungan dan cuba lagi."

        else -> translateDynamicAuthFallback(message)
    }
}

private fun translateDynamicAuthFallback(message: String): String {
    extractErrorCode(message, "Could not create account (", "). Check your details and try again.")
        ?.let { return "Akaun tidak dapat dibuat ($it). Semak maklumat anda dan cuba lagi." }

    extractErrorCode(message, "Sign-in failed (", "). Check your details and connection.")
        ?.let { return "Log masuk gagal ($it). Semak maklumat dan sambungan anda." }

    extractErrorCode(message, "Could not verify account (", "). Check your email, password, and connection.")
        ?.let { return "Akaun tidak dapat disahkan ($it). Semak e-mel, kata laluan dan sambungan anda." }

    extractErrorCode(message, "Could not request a password reset (", "). Check your connection and try again.")
        ?.let { return "Permintaan menetapkan semula kata laluan gagal ($it). Semak sambungan dan cuba lagi." }

    return message
}

private fun extractErrorCode(message: String, prefix: String, suffix: String): String? {
    if (!message.startsWith(prefix) || !message.endsWith(suffix)) return null
    val code = message.removePrefix(prefix).removeSuffix(suffix)
    return code.takeIf { it.isNotBlank() }
}

private val UM_EMAIL_DOMAINS = listOf("@siswa.um.edu.my", "@um.edu.my")

internal fun applyUmDomain(currentEmail: String, domain: String): String {
    val localPart = currentEmail.trim().substringBefore("@")
    return "$localPart$domain"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SignInScreen(onBack: () -> Unit) {
    val isMalay = LocalConfiguration.current.locales[0].language == "ms"
    val focusManager = LocalFocusManager.current

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    val canSubmit = !busy && email.isNotBlank() && password.isNotBlank()

    BackHandler(enabled = busy) {}

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, enabled = !busy) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.back),
                )
            }
            Text(
                text = if (isMalay) "Log masuk UM" else "UM sign-in",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
        }

        Text(
            if (isMalay) {
                "Log masuk untuk melaporkan atau mengesahkan bahaya di kampus. Peta boleh dilihat oleh semua."
            } else {
                "Sign in to report or confirm campus hazards. The map is open to everyone."
            }
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = {
                    Text(if (isMalay) "E-mel UM" else "UM email")
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                ),
                singleLine = true,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UM_EMAIL_DOMAINS.forEach { domain ->
                    val selected = email.trim().endsWith(domain, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = { email = applyUmDomain(email, domain) },
                        enabled = !busy && email.trim().substringBefore("@").isNotEmpty(),
                        label = { Text(domain) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = {
                Text(if (isMalay) "Kata laluan" else "Password")
            },
            visualTransformation = if (showPassword) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                TextButton(
                    onClick = { showPassword = !showPassword },
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        if (showPassword) {
                            if (isMalay) "Sembunyi" else "Hide"
                        } else {
                            if (isMalay) "Tunjuk" else "Show"
                        }
                    )
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = { focusManager.clearFocus() },
            ),
            singleLine = true,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                busy = true
                message = ""
                UmAuth.signIn(email, password) { success, result ->
                    busy = false
                    message = result
                    if (success) password = ""
                }
            },
            enabled = canSubmit,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isMalay) "Log masuk" else "Sign in")
        }

        OutlinedButton(
            onClick = {
                busy = true
                message = ""
                UmAuth.createAccount(email, password) { result ->
                    busy = false
                    message = result
                }
            },
            enabled = canSubmit,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isMalay) "Buat akaun" else "Create account")
        }

        TextButton(
            onClick = {
                busy = true
                message = ""
                UmAuth.resendVerification(email, password) { result ->
                    busy = false
                    message = result
                }
            },
            enabled = canSubmit
        ) {
            Text(if (isMalay) "Hantar semula pengesahan" else "Resend verification")
        }

        TextButton(
            onClick = {
                busy = true
                message = ""
                UmAuth.resetPassword(email) { result ->
                    busy = false
                    message = result
                }
            },
            enabled = !busy && email.isNotBlank()
        ) {
            Text(if (isMalay) "Lupa kata laluan?" else "Forgot password?")
        }

        if (busy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
                Text(
                    text = if (isMalay) "Sila tunggu…" else "Please wait…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (message.isNotBlank()) {
            val isPositive = message == "Signed in successfully." ||
                message.startsWith("Account created.") ||
                message.startsWith("Verification email sent.") ||
                message.startsWith("If an account exists,") ||
                message.startsWith("Your email is already verified.")
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isPositive) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    contentColor = if (isPositive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                ),
            ) {
                Text(
                    text = translateAuthMessage(message, isMalay),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}