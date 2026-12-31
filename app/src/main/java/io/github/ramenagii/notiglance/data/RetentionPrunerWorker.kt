package io.github.ramenagii.notiglance.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.ramenagii.notiglance.NotiGlanceApplication
import java.util.concurrent.TimeUnit

class RetentionPrunerWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? NotiGlanceApplication ?: return Result.success()
        app.container.repository.pruneExpired()
        app.container.widgetRefresher.requestRefresh()
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "notiglance_retention_pruner"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<RetentionPrunerWorker>(
                repeatInterval = 12,
                repeatIntervalTimeUnit = TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            try {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            } catch (_: IllegalStateException) {
                // WorkManager may not be initialized in isolated unit-test environments
            }
        }
    }
}
