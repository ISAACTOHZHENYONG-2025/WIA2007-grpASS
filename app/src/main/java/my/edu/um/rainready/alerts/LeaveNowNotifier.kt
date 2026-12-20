package my.edu.um.rainready.alerts

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import my.edu.um.rainready.MainActivity
import my.edu.um.rainready.R

private const val TAG = "LeaveNowNotifier"

/**
 * Posts the FR4.3 leave-now notification on its own channel, with tag `leave_now_<zoneId>` so each
 * zone has at most one. Tapping it opens the route check (MainActivity reads the intent extra).
 */
object LeaveNowNotifier {

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            LeaveNowLogic.NOTIFICATION_CHANNEL_ID,
            context.getString(R.string.leave_now_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.leave_now_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    fun showLeaveNow(context: Context, zoneId: String, zoneName: String): Boolean {
        ensureChannel(context)
        if (!RainWarningNotifier.hasNotificationPermission(context)) {
            Log.i(TAG, "Skipping leave-now notification: POST_NOTIFICATIONS not granted.")
            return false
        }

        val openRouteCheck = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(LeaveNowLogic.EXTRA_OPEN_ROUTE_CHECK, true)
            putExtra(LeaveNowLogic.EXTRA_ZONE_ID, zoneId)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            // One request code per zone so each zone's notification keeps its own extras.
            LeaveNowLogic.NOTIFICATION_ID + (zoneId.removePrefix("Z").toIntOrNull() ?: 0),
            openRouteCheck,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = LeaveNowLogic.title(zoneName)
        val body = LeaveNowLogic.body(zoneName)
        val notification = NotificationCompat.Builder(context, LeaveNowLogic.NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_notices)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(
                LeaveNowLogic.notificationTag(zoneId),
                LeaveNowLogic.NOTIFICATION_ID,
                notification,
            )
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Failed to post leave-now notification", e)
            false
        }
    }
}
