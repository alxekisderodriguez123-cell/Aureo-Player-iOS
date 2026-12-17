package com.xanderai.lumaplayer.data.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.xanderai.lumaplayer.LumaApplication
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class LumaBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? LumaApplication ?: return Result.failure()
        val settings = app.preferences.settingsFlow.first()
        if (!settings.autoBackupEnabled || settings.googleAccountEmail.isBlank() || !settings.driveAuthorized) {
            return Result.success()
        }
        if (!app.backupManager.isNetworkAvailable(requireWifi = settings.autoBackupWifiOnly)) {
            return Result.retry()
        }

        return when (val authOutcome = app.backupManager.authManager.authorizeDriveScope()) {
            is DriveAuthOutcome.Authorized -> {
                val ok = app.backupManager.runBackupSuspend(authOutcome.accessToken)
                if (ok) Result.success() else Result.retry()
            }
            is DriveAuthOutcome.ResolutionRequired -> {
                app.preferences.setDriveAuthorized(false)
                Result.failure()
            }
            is DriveAuthOutcome.Error -> {
                Result.retry()
            }
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "luma_auto_drive_backup"

        fun schedule(context: Context, wifiOnly: Boolean, frequency: BackupFrequency) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(
                    if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
                )
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<LumaBackupWorker>(
                frequency.hoursInterval,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
