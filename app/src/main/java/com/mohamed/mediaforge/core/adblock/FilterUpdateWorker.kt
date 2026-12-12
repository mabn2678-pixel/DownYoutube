package com.mohamed.mediaforge.core.adblock

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * WorkManager periodic worker (every 24 hours) that updates AdBlock filter lists and
 * rebuilds the binary `.dat` snapshot in the background.
 */
@HiltWorker
class FilterUpdateWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val filterListManager: FilterListManager
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return filterListManager.refreshFilterListsNow().fold(
            onSuccess = { Result.success() },
            onFailure = { if (runAttemptCount < 3) Result.retry() else Result.failure() }
        )
    }
}
