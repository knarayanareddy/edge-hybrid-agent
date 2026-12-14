package com.edgehybrid.agent.media

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.edgehybrid.agent.rag.MediaPipeTextEmbedder
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Durable camera-roll indexing run.
 *
 * Runs under WorkManager so indexing continues when the app is backgrounded or the process is
 * killed mid-run, and restarts after a device reboot (WorkManager reschedules the work).
 *
 * On a cold start the process has no loaded embedding model, so the worker loads it from the model
 * path carried in its input data. WorkManager persists input data in its own database, so that path
 * survives a process restart. If it is absent the run cannot proceed and the worker fails with an
 * explanatory message rather than silently indexing nothing.
 */
@HiltWorker
class SmartAlbumIndexWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val indexer: CameraRollIndexer,
    private val embedder: MediaPipeTextEmbedder,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val modelPath = inputData.getString(KEY_MODEL_PATH)
            ?: return Result.failure(
                workDataOf(KEY_MESSAGE to "No embedding model path supplied.")
            )

        if (!embedder.isReady || embedder.loadedModelPath != modelPath) {
            val loaded = runCatching { embedder.initialize(modelPath) }.getOrDefault(false)
            if (!loaded) {
                // Transient in principle (GPU busy, memory pressure), so let WorkManager retry.
                return Result.retry()
            }
        }

        return try {
            val outcome = indexer.index(maxImages = CameraRollIndexer.MAX_IMAGES) { progress ->
                setProgressAsync(
                    workDataOf(
                        KEY_MESSAGE to progress.message,
                        KEY_INDEXED to progress.indexed,
                        KEY_TOTAL to progress.total,
                    )
                )
            }

            if (!outcome.done) {
                // A run that reports "not done" means it was cut short; retry picks up leftovers.
                return Result.retry()
            }

            Result.success(
                workDataOf(
                    KEY_MESSAGE to outcome.message,
                    KEY_INDEXED to outcome.indexed,
                    KEY_TOTAL to outcome.total,
                )
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Indexing run failed; scheduling retry", t)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "SmartAlbumIndexWorker"
        const val KEY_MODEL_PATH = "embedding_model_path"
        const val KEY_MESSAGE = "message"
        const val KEY_INDEXED = "indexed"
        const val KEY_TOTAL = "total"
    }
}
