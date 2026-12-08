package my.edu.um.rainready.alerts

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

private const val TAG = "RainReadyMessagingSvc"

/**
 * Shared FCM receiver for RainReady data-only push messages (`rain_warning`, and future
 * `staff_notice` / `leave_now` types).
 */
class RainReadyMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        Log.i(TAG, "FCM token refreshed; re-syncing followed-zone topics.")
        ZoneTopicSync.syncFromPreferences(applicationContext)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        when (data["type"]) {
            "rain_warning" -> handleRainWarning(data)
            // FR4.2: Ker Li will route staff_notice data payloads here.
            "staff_notice" -> Log.d(TAG, "Received staff_notice payload (handler pending FR4.2).")
            // FR4.3: Ker Li will route leave_now data payloads here.
            "leave_now" -> Log.d(TAG, "Received leave_now payload (handler pending FR4.3).")
            else -> Log.d(TAG, "Ignoring unhandled FCM message type=${data["type"]}")
        }
    }

    private fun handleRainWarning(data: Map<String, String>) {
        val savedZones = ZoneTopicSync.readSavedFollowedZones(applicationContext)
        if (!RainWarningLogic.shouldDeliverFcmZone(data["zoneId"], savedZones)) {
            Log.d(TAG, "Ignoring rain_warning for unfollowed zone=${data["zoneId"]}")
            return
        }

        // Check permission before claiming eventId so a denied prompt doesn't swallow the event.
        if (!RainWarningNotifier.hasNotificationPermission(applicationContext)) {
            Log.i(TAG, "Skipping FCM rain_warning: notification permission not granted.")
            return
        }

        val eventId = data["eventId"]?.trim().orEmpty()
        if (eventId.isNotEmpty()) {
            val isTestZone = data["zoneId"]?.trim().equals("TEST", ignoreCase = true)
            val claimed = RainWarningDedupeStore.forContext(applicationContext)
                .tryClaimEvent(
                    eventId = eventId,
                    isBackup = false,
                    recordCooldown = !isTestZone,
                )
            if (!claimed) {
                Log.d(TAG, "Deduplicated FCM rain_warning eventId=$eventId")
                return
            }
        }

        RainWarningNotifier.showRainWarning(
            context = applicationContext,
            title = data["title"],
            body = data["body"],
        )
    }
}
