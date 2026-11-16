package pt.traillink.app.data.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import pt.traillink.app.TrailLinkApplication
import pt.traillink.app.data.repository.LoadResult
import java.util.concurrent.TimeUnit

/**
 * Polls the notifications service in the background and turns unseen entries into
 * local Android notifications. The app deliberately keeps this local instead of
 * relying on push credentials, which keeps the course demo self-contained.
 */
class NotificationSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? TrailLinkApplication ?: return Result.failure()
        val repository = app.container.repository
        if (repository.currentUserId() == null) return Result.success()
        // Send anything written offline first, so the notifications reflect it.
        repository.syncPendingOperations()
        if (!repository.notificationsEnabled.value) return Result.success()
        if (!app.container.notifier.canNotify()) return Result.success()

        return when (val result = repository.getNotifications()) {
            is LoadResult.Error -> Result.retry()
            is LoadResult.Success -> {
                val seen = repository.seenNotificationIds.value
                val unseen = result.data
                    .filter { !it.read && it.id !in seen }
                    .sortedBy { it.createdAt }

                unseen.takeLast(5).forEach { app.container.notifier.show(it) }
                repository.markNotificationsSeen(unseen.map { it.id }.toSet())
                Result.success()
            }
        }
    }

    companion object {
        private const val UNIQUE_NAME = "traillink_notification_sync"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<NotificationSyncWorker>(
                15,
                TimeUnit.MINUTES,
            )
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
