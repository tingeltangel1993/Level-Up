package de.levelup.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.levelup.app.LevelUpApp
import java.util.concurrent.TimeUnit

/** Periodische Absicherung: plant die Erinnerungen regelmäßig neu (geringe Akkulast, ca. alle 6 Std.). */
class ReminderSyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as LevelUpApp).container
        return try {
            container.scheduler.sync()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}

object SyncWork {
    private const val PERIODIC = "levelup-reminder-sync"
    private const val ONCE = "levelup-reminder-sync-now"

    fun ensurePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<ReminderSyncWorker>(6, TimeUnit.HOURS).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun syncNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<ReminderSyncWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(ONCE, ExistingWorkPolicy.REPLACE, request)
    }
}
