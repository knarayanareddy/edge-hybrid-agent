package com.edgehybrid.agent.media

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules the durable camera-roll indexing run.
 *
 * Kept as a single unique work stream so repeated taps coalesce instead of piling up parallel runs,
 * and so the screen can observe the same run across process restarts.
 */
@Singleton
class SmartAlbumIndexScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    /** Enqueues indexing for [modelPath], keeping any already-queued/running run intact. */
    fun enqueue(modelPath: String): Boolean {
        val request = OneTimeWorkRequestBuilder<SmartAlbumIndexWorker>()
            .setInputData(workDataOf(SmartAlbumIndexWorker.KEY_MODEL_PATH to modelPath))
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .build()
            )
            .addTag(TAG)
            .build()
        workManager.enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        return true
    }

    fun cancel() = workManager.cancelUniqueWork(UNIQUE_WORK_NAME)

    /** Emits the current state of the indexing run, or null when none has been scheduled. */
    fun observe(): Flow<WorkInfo?> =
        workManager.getWorkInfosForUniqueWorkFlow(UNIQUE_WORK_NAME).map { it.firstOrNull() }

    companion object {
        const val UNIQUE_WORK_NAME = "smart_album_index"
        private const val TAG = "smart-album-index"
    }
}
