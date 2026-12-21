package my.edu.um.rainready.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import my.edu.um.rainready.BuildConfig
import my.edu.um.rainready.R
import my.edu.um.rainready.ai.AiCheckSettings
import my.edu.um.rainready.ai.AiCheckToggle
import my.edu.um.rainready.data.DemoStormController
import my.edu.um.rainready.UmAuth
import my.edu.um.rainready.alerts.RainWarningDedupeStore
import my.edu.um.rainready.alerts.RainWarningNotifier
import my.edu.um.rainready.alerts.RainWarningScheduler
import my.edu.um.rainready.alerts.ZoneTopicSync
import my.edu.um.rainready.model.LocalizedZoneText
import org.json.JSONObject
import java.util.Locale

private const val SETTINGS_FILE = "rainready_settings"
private const val LANGUAGE_KEY = "language"
private const val ZONES_KEY = "followed_zones"

private data class ZoneOption(
    val id: String,
    val name: String
)

/**
 * Reads the existing zone IDs and names from the map's zone file.
 */
private fun readZoneOptions(context: Context): List<ZoneOption> {
    return try {
        val json = context.assets.open("zones.geojson")
            .bufferedReader()
            .use { it.readText() }

        val features = JSONObject(json).getJSONArray("features")

        buildList {
            for (index in 0 until features.length()) {
                val properties = features.getJSONObject(index)
                    .getJSONObject("properties")

                val id = properties.optString("zoneId")
                val name = properties.optString("name")

                if (id.isNotBlank()) {
                    add(ZoneOption(id, name.ifBlank { id }))
                }
            }
        }.sortedBy { it.id.removePrefix("Z").toIntOrNull() ?: Int.MAX_VALUE }
    } catch (error: Exception) {
        emptyList()
    }
}

@Composable
fun SettingsScreen(
    onSignIn: () -> Unit = {},
    onOpenStaffAdmin: () -> Unit = {},
) {
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences(SETTINGS_FILE, Context.MODE_PRIVATE)
    }
    val auth = remember { FirebaseAuth.getInstance() }

    var language by remember {
        mutableStateOf(preferences.getString(LANGUAGE_KEY, "en") ?: "en")
    }

    var followedZones by remember {
        mutableStateOf(
            preferences.getStringSet(ZONES_KEY, emptySet())?.toSet() ?: emptySet()
        )
    }

    val zoneOptions = remember { readZoneOptions(context) }
    val isMalay = language == "ms"

    var signedInEmail by remember { mutableStateOf<String?>(null) }
    var signedInUid by remember { mutableStateOf<String?>(null) }

    val uid = signedInUid
    var hasStaffAccess by remember(uid) { mutableStateOf(false) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            val email = user?.email
            val domain = email
                ?.substringAfterLast("@")
                ?.lowercase(Locale.ROOT)

            val isVerifiedUmUser = user?.isEmailVerified == true &&
                    domain in setOf("siswa.um.edu.my", "um.edu.my")

            signedInEmail = if (isVerifiedUmUser) email else null
            signedInUid = if (isVerifiedUmUser) user?.uid else null
        }

        auth.addAuthStateListener(listener)

        onDispose {
            auth.removeAuthStateListener(listener)
        }
    }

    LaunchedEffect(uid) {
        if (uid != null) {
            FirebaseFirestore.getInstance()
                .collection("admins")
                .document(uid)
                .get(Source.SERVER)
                .addOnSuccessListener { document ->
                    if (auth.currentUser?.uid == uid) {
                        hasStaffAccess = document.exists()
                    }
                }
        }
    }

    fun selectLanguage(selected: String) {
        language = selected
        preferences.edit().putString(LANGUAGE_KEY, selected).apply()
    }

    fun toggleZone(zoneId: String, checked: Boolean) {
        val updated = if (checked) {
            followedZones + zoneId
        } else {
            followedZones - zoneId
        }

        followedZones = updated
        preferences.edit().putStringSet(ZONES_KEY, updated.toSet()).apply()
        ZoneTopicSync.syncFromPreferences(context.applicationContext)
    }

    fun clearFollowedZones() {
        followedZones = emptySet()
        preferences.edit().putStringSet(ZONES_KEY, emptySet()).apply()
        ZoneTopicSync.syncFromPreferences(context.applicationContext)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = LocalActivity.current
    var hasNotificationPermission by remember {
        mutableStateOf(RainWarningNotifier.hasNotificationPermission(context))
    }
    var notificationsEnabled by remember {
        mutableStateOf(RainWarningNotifier.areNotificationsEnabled(context))
    }
    var triedPromptInSettings by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = RainWarningNotifier.hasNotificationPermission(context)
                notificationsEnabled = RainWarningNotifier.areNotificationsEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted || RainWarningNotifier.hasNotificationPermission(context)
        notificationsEnabled = RainWarningNotifier.areNotificationsEnabled(context)
        if (!hasNotificationPermission) {
            triedPromptInSettings = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = if (isMalay) "Tetapan" else "Settings",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )

        Text(
            text = if (isMalay) "Akaun" else "Account",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )

        val email = signedInEmail

        if (email == null) {
            Button(onClick = onSignIn) {
                Text(if (isMalay) "Log masuk dengan e-mel UM" else "Sign in with UM email")
            }
        } else {
            Text(
                if (isMalay) "Log masuk sebagai $email"
                else "Signed in as $email"
            )

            if (hasStaffAccess) {
                Text(
                    if (isMalay) "Akses kakitangan diaktifkan"
                    else "Staff access enabled"
                )
                Button(onClick = onOpenStaffAdmin) {
                    Text(
                        if (isMalay) "Buka Admin Kakitangan"
                        else "Open Staff Admin"
                    )
                }
            }

            OutlinedButton(onClick = { UmAuth.signOut() }) {
                Text(if (isMalay) "Log keluar" else "Sign out")
            }
        }

        HorizontalDivider()

        Text(
            text = if (isMalay) "Bahasa" else "Language",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .selectable(
                    selected = language == "en",
                    role = Role.RadioButton,
                    onClick = { selectLanguage("en") },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RadioButton(
                selected = language == "en",
                onClick = null
            )
            Text("English")
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .selectable(
                    selected = language == "ms",
                    role = Role.RadioButton,
                    onClick = { selectLanguage("ms") },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RadioButton(
                selected = language == "ms",
                onClick = null
            )
            Text("Bahasa Melayu")
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isMalay) "Zon yang diikuti" else "Followed zones",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (followedZones.isNotEmpty()) {
                TextButton(
                    onClick = { clearFollowedZones() },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(if (isMalay) "Kosongkan" else "Clear all")
                }
            }
        }

        Text(
            text = if (isMalay) {
                "Pilih zon yang ingin dilihat. Jika tiada zon dipilih, semua zon akan dipaparkan."
            } else {
                "Choose the zones you want to see. If none are selected, all zones will be shown."
            },
            style = MaterialTheme.typography.bodyMedium
        )

        if (zoneOptions.isEmpty()) {
            Text(
                if (isMalay) "Senarai zon tidak dapat dimuatkan."
                else "Could not load the zone list."
            )
        } else {
            zoneOptions.forEach { zone ->
                val checked = zone.id in followedZones

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = checked,
                            role = Role.Checkbox,
                            onValueChange = { toggleZone(zone.id, it) },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = null
                    )

                    Text("${zone.id}: ${LocalizedZoneText.zoneName(zone.id, zone.name, isMalay)}")
                }
            }
        }

        HorizontalDivider()

        Text(
            text = if (isMalay) "Pemberitahuan" else "Notifications",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )

        if (notificationsEnabled) {
            Text(
                text = if (isMalay) {
                    "Pemberitahuan amaran hujan diaktifkan."
                } else {
                    "Rain warning notifications enabled."
                },
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            Text(
                text = if (isMalay) {
                    "Pemberitahuan amaran hujan dimatikan. Aktifkan untuk menerima amaran hujan lebat."
                } else {
                    "Rain warning notifications are off. Enable them to receive heavy rain alerts."
                },
                style = MaterialTheme.typography.bodyMedium
            )

            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Button(
                    onClick = {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                ) {
                    Text(
                        if (isMalay) "Aktifkan pemberitahuan" else "Enable notifications"
                    )
                }
            }

            if (triedPromptInSettings || hasNotificationPermission || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                OutlinedButton(
                    onClick = {
                        val target = activity ?: context
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            if (activity == null) {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        }
                        runCatching { target.startActivity(intent) }
                    }
                ) {
                    Text(
                        if (isMalay) "Buka tetapan pemberitahuan" else "Open notification settings"
                    )
                }
            }
        }

        HorizontalDivider()

        Text(
            text = stringResource(R.string.ai_check_section_heading),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )

        AiCheckToggle(settings = remember { AiCheckSettings(context) })

        if (BuildConfig.DEBUG) {
            var debugStatus by remember { mutableStateOf("") }
            val isDemoStorm by DemoStormController.enabled.collectAsState()

            HorizontalDivider()

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.demo_storm_section_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = isDemoStorm,
                                role = Role.Switch,
                                onValueChange = { DemoStormController.setEnabled(it) },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.demo_storm_switch_label),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = isDemoStorm,
                            onCheckedChange = null,
                        )
                    }
                    Text(
                        text = stringResource(R.string.demo_storm_switch_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Rain warning backup (Debug)",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Button(
                        onClick = {
                            RainWarningScheduler.triggerOneTimeBackupCheck(context.applicationContext)
                            debugStatus = "Queued live backup check."
                        }
                    ) {
                        Text("Run backup check now")
                    }

                    OutlinedButton(
                        onClick = {
                            RainWarningScheduler.triggerOneTimeBackupCheck(
                                context = context.applicationContext,
                                simulatedMm = 20.0,
                                skipRobotCooldown = true,
                            )
                            debugStatus = "Queued simulated >15 mm backup check."
                        }
                    ) {
                        Text("Simulate >15 mm backup")
                    }

                    OutlinedButton(
                        onClick = {
                            RainWarningDedupeStore.forContext(context.applicationContext).clearAll()
                            debugStatus = "Cleared local rain-warning dedupe state."
                        }
                    ) {
                        Text("Clear local dedupe")
                    }

                    if (debugStatus.isNotEmpty()) {
                        Text(
                            text = debugStatus,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}