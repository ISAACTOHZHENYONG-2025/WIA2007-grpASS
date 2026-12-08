package my.edu.um.rainready.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import my.edu.um.rainready.MainActivity
import my.edu.um.rainready.R

private const val TAG = "RainWarningNotifier"

/**
 * Posts bilingual rain-warning notifications using the shared `(tag, id)` replacement key
 * (`"rain_warning"`, `2001`) agreed in `docs/RAIN_WARNING.md`.
 */
object RainWarningNotifier {

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun areNotificationsEnabled(context: Context): Boolean =
        hasNotificationPermission(context) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            RainWarningLogic.NOTIFICATION_CHANNEL_ID,
            context.getString(R.string.rain_warning_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.rain_warning_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    fun showRainWarning(
        context: Context,
        title: String? = null,
        body: String? = null,
    ): Boolean {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) {
            Log.i(TAG, "Skipping rain warning notification: POST_NOTIFICATIONS not granted.")
            return false
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            RainWarningLogic.NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val formattedTitle = RainWarningLogic.formatBilingualTitle(title)
        val formattedBody = RainWarningLogic.formatBilingualBody(body)

        val notification = NotificationCompat.Builder(context, RainWarningLogic.NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_notices)
            .setContentTitle(formattedTitle)
            .setContentText(formattedBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(formattedBody))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(
                RainWarningLogic.NOTIFICATION_TAG,
                RainWarningLogic.NOTIFICATION_ID,
                notification,
            )
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Failed to post rain warning notification", e)
            false
        }
    }
}
