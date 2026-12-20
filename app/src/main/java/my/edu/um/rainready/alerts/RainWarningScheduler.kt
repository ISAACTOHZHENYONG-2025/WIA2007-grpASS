package my.edu.um.rainready.alerts

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

private const val TAG = "RainWarningScheduler"

/**
 * Coordinates startup setup for rain warnings: notification channel, 15-minute WorkManager
 * backup schedule, and initial FCM topic sync.
 */
object RainWarningScheduler {
    const val BACKUP_WORK_NAME = "rainready_rain_warning_backup"

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        RainWarningNotifier.ensureChannel(appContext)
        ensurePeriodicBackupScheduled(appContext)
        ZoneTopicSync.syncFromPreferences(appContext)
    }

    fun ensurePeriodicBackupScheduled(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<RainWarningBackupWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                BACKUP_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }.onFailure { error ->
            Log.w(TAG, "Could not schedule periodic rain-warning backup work.", error)
        }
    }

    fun triggerOneTimeBackupCheck(
        context: Context,
        simulatedMm: Double? = null,
        skipRobotCooldown: Boolean = false,
    ) {
        val input = Data.Builder().apply {
            if (simulatedMm != null) {
                putDouble(RainWarningBackupWorker.KEY_SIMULATED_MM, simulatedMm)
            }
            if (skipRobotCooldown) {
                putBoolean(RainWarningBackupWorker.KEY_SKIP_ROBOT_COOLDOWN, true)
            }
        }.build()

        val request = OneTimeWorkRequestBuilder<RainWarningBackupWorker>()
            .setInputData(input)
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueue(request)
        }.onFailure { error ->
            Log.w(TAG, "Could not enqueue one-time rain-warning backup check.", error)
        }
    }
}
