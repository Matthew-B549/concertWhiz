package com.concertwhiz.app.core.notification

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class TourAlertWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val tourAlertManager: TourAlertManager
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return when (val outcome = tourAlertManager.checkAndNotify()) {
            is TourAlertCheckResult.Failed -> {
                if (outcome.retryable && runAttemptCount < MAX_RETRY_ATTEMPTS) {
                    Result.retry()
                } else {
                    Result.success()
                }
            }
            else -> Result.success()
        }
    }

    companion object {
        private const val MAX_RETRY_ATTEMPTS = 3
    }
}
