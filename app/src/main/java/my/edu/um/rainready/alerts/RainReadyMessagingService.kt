package my.edu.um.rainready.alerts

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import my.edu.um.rainready.data.CampusData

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
            // FR4.2 uses an in-app pop-up (option A, 17 Dec): nothing sends a staff_notice push yet
            // (Spark plan, no Cloud Functions). Kept so a future push is ignored safely, not crashed on.
            "staff_notice" -> Log.d(TAG, "Received staff_notice payload; FR4.2 shows notices in the app instead.")
            "leave_now" -> handleLeaveNow(data)
            else -> Log.d(TAG, "Ignoring unhandled FCM message type=${data["type"]}")
        }
    }

    /** FR4.3: one notification per red period of a followed zone (robot/leave-now.js sends it). */
    private fun handleLeaveNow(data: Map<String, String>) {
        val alert = LeaveNowLogic.parse(data)
        if (alert == null) {
            Log.w(TAG, "Ignoring malformed leave_now zoneId=${data["zoneId"]} eventId=${data["eventId"]}")
            return
        }
        val savedZones = ZoneTopicSync.readSavedFollowedZones(applicationContext)
        if (!LeaveNowLogic.shouldDeliver(alert.zoneId, savedZones)) {
            Log.d(TAG, "Ignoring leave_now for unfollowed zone=${alert.zoneId}")
            return
        }
        // Check permission before claiming the eventId so a denied prompt doesn't swallow the alert.
        if (!RainWarningNotifier.hasNotificationPermission(applicationContext)) {
            Log.i(TAG, "Skipping leave_now: notification permission not granted.")
            return
        }
        if (!LeaveNowDedupeStore.forContext(applicationContext).tryClaim(alert.eventId)) {
            Log.d(TAG, "Deduplicated leave_now eventId=${alert.eventId}")
            return
        }
        val labels = try {
            CampusData.load(applicationContext).zoneLabel
        } catch (e: Exception) {
            Log.w(TAG, "Could not read zone names; using the zone id.", e)
            emptyMap()
        }
        LeaveNowNotifier.showLeaveNow(
            context = applicationContext,
            zoneId = alert.zoneId,
            zoneName = LeaveNowLogic.zoneName(alert.zoneId, labels),
        )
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
        if (RainWarningLogic.shouldClaimFcmEvent(data["zoneId"], eventId)) {
            val claimed = RainWarningDedupeStore.forContext(applicationContext)
                .tryClaimEvent(
                    eventId = eventId,
                    isBackup = false,
                    recordCooldown = true,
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
