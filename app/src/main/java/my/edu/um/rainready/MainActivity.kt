package my.edu.um.rainready

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import my.edu.um.rainready.ai.AppCheckSetup
import my.edu.um.rainready.alerts.LeaveNowLogic
import my.edu.um.rainready.alerts.RainWarningDedupeStore
import my.edu.um.rainready.alerts.RainWarningNotifier
import my.edu.um.rainready.alerts.RainWarningScheduler
import my.edu.um.rainready.data.FirestoreSetup
import my.edu.um.rainready.ui.RainReadyApp
import my.edu.um.rainready.ui.theme.RainReadyTheme
import org.maplibre.android.MapLibre
import java.util.Locale

class MainActivity : ComponentActivity() {
    /** Set when the user taps a leave-now notification (FR4.3); the app then opens the route check. */
    private val openRouteCheckRequest = mutableStateOf(false)

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Must run before any MapView is created.
        MapLibre.getInstance(applicationContext)
        // Test builds made with -Prainready.firestoreEmulator=127.0.0.1 read a local Firestore emulator.
        FirestoreSetup.useEmulatorIfAsked()
        AppCheckSetup.install(applicationContext)
        RainWarningScheduler.initialize(applicationContext)
        maybeRequestNotificationPermission()
        handleAlertIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT
            )
        )

        setContent {
            val baseContext = LocalContext.current

            val preferences = remember {
                baseContext.getSharedPreferences(
                    "rainready_settings",
                    Context.MODE_PRIVATE
                )
            }

            var language by remember {
                mutableStateOf(
                    preferences.getString("language", "en") ?: "en"
                )
            }

            DisposableEffect(preferences) {
                val listener =
                    SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                        if (key == "language") {
                            language = preferences.getString("language", "en") ?: "en"
                        }
                    }

                preferences.registerOnSharedPreferenceChangeListener(listener)

                onDispose {
                    preferences.unregisterOnSharedPreferenceChangeListener(listener)
                }
            }

            val currentConfiguration = LocalConfiguration.current

            val localizedConfiguration = remember(currentConfiguration, language) {
                Configuration(currentConfiguration).apply {
                    setLocale(Locale.forLanguageTag(language))
                }
            }

            val localizedContext = remember(baseContext, localizedConfiguration) {
                baseContext.createConfigurationContext(localizedConfiguration)
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalActivity provides this@MainActivity,
                // The translated context is not the activity, so screens that ask for a permission
                // (location for the route check, camera for reports) need the activity named here.
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalConfiguration provides localizedConfiguration,
            ) {
                RainReadyTheme {
                    RainReadyApp(
                        openRouteCheckRequest = openRouteCheckRequest.value,
                        onRouteCheckOpened = { openRouteCheckRequest.value = false },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAlertIntent(intent)
    }

    private fun handleAlertIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(LeaveNowLogic.EXTRA_OPEN_ROUTE_CHECK, false) == true) {
            openRouteCheckRequest.value = true
            // Handle it once, so rotating the screen does not open the route check again.
            intent.removeExtra(LeaveNowLogic.EXTRA_OPEN_ROUTE_CHECK)
        }
    }

    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (RainWarningNotifier.hasNotificationPermission(this)) return
        val alertPrefs = getSharedPreferences(RainWarningDedupeStore.PREFS_NAME, Context.MODE_PRIVATE)
        if (alertPrefs.getBoolean(RainWarningDedupeStore.KEY_PERMISSION_PROMPTED, false)) return
        alertPrefs.edit().putBoolean(RainWarningDedupeStore.KEY_PERMISSION_PROMPTED, true).apply()
        requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}