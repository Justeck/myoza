package app.myoza.phone.account

import android.content.Context
import android.util.Log
import androidx.work.*
import app.myoza.phone.MyozaApp
import java.util.concurrent.TimeUnit

/**
 * Background cloud sync. Runs only when there is a connection (WorkManager waits for one), so the
 * app never blocks on the network: a workout in a gym without reception syncs later by itself.
 */
class CloudSyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as MyozaApp).container
        if (!Cloud.configured || c.accounts.active?.cloud != true) return Result.success()
        return runCatching { Cloud.sync(c) }.fold(
            { Result.success() },
            { Log.w(Cloud.TAG, "Sync failed: ${it.message}"); if (runAttemptCount < 5) Result.retry() else Result.failure() },
        )
    }

    companion object {
        private const val NAME = "myoza_cloud_sync"

        /** Coalesces bursts of changes into one upload a little later. */
        fun request(ctx: Context, delaySec: Long = 20) {
            WorkManager.getInstance(ctx).enqueueUniqueWork(
                NAME, ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<CloudSyncWorker>()
                    .setInitialDelay(delaySec, TimeUnit.SECONDS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build(),
            )
        }
    }
}
