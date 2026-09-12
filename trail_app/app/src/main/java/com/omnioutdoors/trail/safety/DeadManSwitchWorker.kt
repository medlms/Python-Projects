package com.omnioutdoors.trail.safety

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.omnioutdoors.trail.TrailApplication
import java.util.concurrent.TimeUnit

/**
 * The clock behind the dead-man switch.
 *
 * WorkManager rather than a coroutine in the tracking service, because the
 * switch has to keep watching in exactly the cases where the service is gone:
 * the app was killed, the phone rebooted in a pocket, the battery saver shut
 * things down. Those are not edge cases here — they are most of the scenarios
 * where somebody needed the alarm raised.
 *
 * Fifteen minutes is WorkManager's floor for periodic work. That is coarse,
 * and it is why the stillness threshold defaults to 45 minutes rather than
 * something tighter: the promise made to the user has to be one the platform
 * can actually keep.
 */
class DeadManSwitchWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val graph = (applicationContext as TrailApplication).graph
        return try {
            graph.lifelineManager.evaluate()
            retryUndelivered(graph.lifelineManager)
            Result.success()
        } catch (error: Exception) {
            // Retry rather than fail: a transient database or network problem
            // must not quietly end the watch someone is relying on.
            Result.retry()
        }
    }

    /**
     * An alarm that failed to send is not finished business.
     *
     * The dispatcher leaves undelivered alerts in the database precisely so
     * this pass can try again when signal returns, which on a hillside is
     * often twenty minutes later on a ridge.
     */
    private suspend fun retryUndelivered(manager: LifelineManager) {
        manager.redeliverPending()
    }

    companion object {
        private const val NAME = "trail-dead-man-switch"

        fun ensureScheduled(context: Context) {
            val request = PeriodicWorkRequestBuilder<DeadManSwitchWorker>(
                15, TimeUnit.MINUTES,
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                NAME,
                // KEEP, so re-entering the app does not reset the interval and
                // push the next check another fifteen minutes away.
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
