package my.edu.um.rainready.alerts

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging

private const val TAG = "ZoneTopicSync"
private const val SETTINGS_FILE = "rainready_settings"
private const val ZONES_KEY = "followed_zones"

/**
 * Keeps FCM topic subscriptions (`rain_z1`..`rain_z10`) aligned with the user's followed zones
 * in `rainready_settings` (FR1.2: empty selection follows all 10 zones).
 */
object ZoneTopicSync {

    fun readSavedFollowedZones(context: Context): Set<String> =
        readSavedFollowedZones(
            context.applicationContext.getSharedPreferences(SETTINGS_FILE, Context.MODE_PRIVATE),
        )

    internal fun readSavedFollowedZones(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(ZONES_KEY, emptySet())?.toSet() ?: emptySet()

    internal fun planFromPreferences(prefs: SharedPreferences): TopicSyncPlan =
        RainWarningLogic.computeTopicSyncPlan(readSavedFollowedZones(prefs))

    fun syncFromPreferences(context: Context) {
        val plan = RainWarningLogic.computeTopicSyncPlan(readSavedFollowedZones(context))
        runCatching { FirebaseMessaging.getInstance() }
            .onFailure { error ->
                Log.w(TAG, "FirebaseMessaging unavailable; topic sync skipped.", error)
            }
            .onSuccess { messaging ->
                plan.toSubscribe.forEach { topic ->
                    messaging.subscribeToTopic(topic)
                        .addOnFailureListener { e -> Log.w(TAG, "Failed to subscribe to $topic", e) }
                }
                plan.toUnsubscribe.forEach { topic ->
                    messaging.unsubscribeFromTopic(topic)
                        .addOnFailureListener { e -> Log.w(TAG, "Failed to unsubscribe from $topic", e) }
                }
            }
    }
}
