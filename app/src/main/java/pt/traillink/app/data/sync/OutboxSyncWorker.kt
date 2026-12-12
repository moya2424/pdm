package pt.traillink.app.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import pt.traillink.app.TrailLinkApplication
import java.util.concurrent.TimeUnit

/**
 * Replays the outbox. It is enqueued every time a write is queued, with a "network
 * connected" constraint, so WorkManager runs it as soon as connectivity returns, even
 * if the app was closed meanwhile. NetworkMonitor also triggers it on reconnection.
 */
class OutboxSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? TrailLinkApplication ?: return Result.failure()
        val report = app.container.repository.syncPendingOperations()
        return when {
            // Waiting for a new login: the queue is replayed again after signing in.
            report.authRequired -> Result.success()
            report.interrupted -> Result.retry()
            else -> Result.success()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "traillink_outbox_sync"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<OutboxSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_NAME,
                ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}
