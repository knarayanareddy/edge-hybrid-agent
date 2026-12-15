package com.edgehybrid.agent.videomomentfinder

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.edgehybrid.agent.media.VectorBackend
import com.edgehybrid.agent.rag.MediaPipeTextEmbedder
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Indexes one picked video's frames into the shared [VectorBackend] (EmbeddingGemma 2 space,
 * same as Instant Media Search) and answers moment queries against it.
 *
 * Gallery's Video Moment Finder additionally interleaves window audio and exports clips via
 * Media3; this thin slice is frames-only and reports timestamps. Audio support in the shared
 * embedder is CPU-delegated, so frames-only keeps vectors comparable with Smart Album records.
 */
@Singleton
class VideoFrameIndexer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val embedder: MediaPipeTextEmbedder,
    private val backend: VectorBackend,
) {
    data class Progress(
        val message: String = "No video indexed yet.",
        val done: Boolean = true,
        val indexedWindows: Int = 0,
    )

    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress.asStateFlow()

    /** Loads [uri]'s duration and extracts one frame per window; returns the video key. */
    suspend fun indexVideo(uri: Uri): String? = withContext(Dispatchers.IO) {
        val videoKey = uri.lastPathSegment?.filter { it.isLetterOrDigit() }?.take(24)
            ?: "video"
        val effectiveKey = "$videoKey-${uri.hashCode().mod(1_000_000)}"
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (durationMs <= 0) {
                _progress.value = Progress("Could not read video duration.", done = true)
                return@withContext null
            }
            val starts = MomentScoring.windowStarts(durationMs)
            var indexed = 0
            for (startMs in starts) {
                _progress.value = Progress(
                    message = "Indexing ${MomentScoring.formatTime(startMs)} / ${MomentScoring.formatTime(durationMs)}…",
                    done = false,
                    indexedWindows = indexed,
                )
                val frame = runCatching {
                    retriever.getFrameAtTime(startMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull() ?: continue
                val embedding = embedder.embedImage(frame)
                frame.recycle()
                if (embedding == null) continue
                val endMs = MomentScoring.windowEnd(startMs, durationMs)
                backend.upsert(
                    id = momentRecordId(effectiveKey, startMs),
                    embedding = embedding,
                    metadata = mapOf(
                        "videoKey" to effectiveKey,
                        "startMs" to startMs.toString(),
                        "endMs" to endMs.toString(),
                        "label" to "frame@$startMs",
                    ),
                )
                indexed++
            }
            _progress.value = Progress(
                message = "Indexed $indexed windows from ${MomentScoring.formatTime(durationMs)} video.",
                done = true,
                indexedWindows = indexed,
            )
            Log.i(TAG, "Indexed $indexed windows for $effectiveKey")
            effectiveKey
        } catch (e: Exception) {
            Log.e(TAG, "Video indexing failed", e)
            _progress.value = Progress("Indexing failed: ${e.message}", done = true)
            null
        } finally {
            retriever.release()
        }
    }

    /**
     * Searches [videoKey]'s windows for [queryText]. Returns merged intervals sorted by best score.
     * Returns null when the text embedder has no loaded model.
     */
    suspend fun search(videoKey: String, queryText: String, topK: Int): List<MergedMomentInterval>? =
        withContext(Dispatchers.Default) {
            val queryVector = embedder.embed(queryText.trim()) ?: return@withContext null
            // Search a wide candidate set, then keep only this video's windows: the shared
            // backend also holds Smart Album photo vectors in the same space.
            val candidates = backend.search(queryVector, SEARCH_CANDIDATES)
                .filter { it.metadata["videoKey"] == videoKey }
            val scored = candidates.mapNotNull { record ->
                val startMs = record.metadata["startMs"]?.toLongOrNull() ?: return@mapNotNull null
                val endMs = record.metadata["endMs"]?.toLongOrNull() ?: return@mapNotNull null
                ScoredFrame(startMs, endMs, com.edgehybrid.agent.media.MediaVectorStore.cosineSimilarity(queryVector, record.embedding))
            }
            val top = MomentScoring.selectTopScoredFrames(scored, topK)
            val results = top.map { frame ->
                MomentSearchResult(
                    id = momentRecordId(videoKey, frame.startTimeMs),
                    startTimeMs = frame.startTimeMs,
                    endTimeMs = frame.endTimeMs,
                    score = frame.score,
                )
            }
            MomentScoring.computeMergedIntervals(results)
                .sortedByDescending { it.bestScore }
        }

    companion object {
        private const val TAG = "VideoFrameIndexer"
        private const val SEARCH_CANDIDATES = 512

        /** Probes whether a model file exists at [path] without loading it. */
        fun modelFileExists(path: String): Boolean = File(path).exists()
    }
}
