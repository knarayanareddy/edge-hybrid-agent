package com.edgehybrid.agent.videomomentfinder

/**
 * Pure scoring/merge logic for Video Moment Finder, ported from Gallery's
 * `VideoMomentFinderViewModel` (`selectTopScoredFrames`, `computeMergedIntervals`) and its
 * window-sampling scheme. No Android types: fully unit-testable on the JVM.
 */

/** One indexed video window and its similarity score for a query. */
data class ScoredFrame(val startTimeMs: Long, val endTimeMs: Long, val score: Float)

/** A search hit: one scored window with a stable id. */
data class MomentSearchResult(
    val id: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val score: Float,
)

/** Adjacent/overlapping hits merged into one continuous moment. */
data class MergedMomentInterval(
    val startTimeMs: Long,
    val endTimeMs: Long,
    val resultIds: Set<String>,
    val bestScore: Float,
)

object MomentScoring {
    const val DEFAULT_TOP_K = 10
    const val DEFAULT_WINDOW_MS = 2_000L
    const val DEFAULT_STEP_MS = 2_000L
    const val DEFAULT_OVERLAP_TOLERANCE_MS = 500L

    /**
     * Window start offsets (ms) covering [durationMs]. Windows are [windowMs] long starting every
     * [stepMs]; the last window is clamped to the duration. Empty for non-positive durations.
     */
    fun windowStarts(durationMs: Long, windowMs: Long = DEFAULT_WINDOW_MS, stepMs: Long = DEFAULT_STEP_MS): List<Long> {
        if (durationMs <= 0 || windowMs <= 0 || stepMs <= 0) return emptyList()
        val starts = mutableListOf<Long>()
        var start = 0L
        while (start < durationMs) {
            starts += start
            start += stepMs
        }
        return starts
    }

    fun windowEnd(startTimeMs: Long, durationMs: Long, windowMs: Long = DEFAULT_WINDOW_MS): Long =
        minOf(startTimeMs + windowMs, durationMs)

    /** Ranks [scoredFrames] by descending score and returns at most [topK] of them. */
    fun selectTopScoredFrames(scoredFrames: List<ScoredFrame>, topK: Int): List<ScoredFrame> {
        val effectiveTopK = if (topK > 0) topK else DEFAULT_TOP_K
        return scoredFrames.sortedByDescending { it.score }.take(effectiveTopK)
    }

    /**
     * Merges adjacent or overlapping results into continuous intervals with a tolerance of
     * [overlapToleranceMs], keeping the best score of each merged interval.
     */
    fun computeMergedIntervals(
        results: List<MomentSearchResult>,
        overlapToleranceMs: Long = DEFAULT_OVERLAP_TOLERANCE_MS,
    ): List<MergedMomentInterval> {
        if (results.isEmpty()) return emptyList()
        val sortedResults = results.sortedBy { it.startTimeMs }
        val merged = mutableListOf<MergedMomentInterval>()

        for (result in sortedResults) {
            val last = merged.lastOrNull()
            if (last != null && result.startTimeMs <= last.endTimeMs + overlapToleranceMs) {
                merged[merged.lastIndex] = MergedMomentInterval(
                    startTimeMs = last.startTimeMs,
                    endTimeMs = maxOf(last.endTimeMs, result.endTimeMs),
                    resultIds = last.resultIds + result.id,
                    bestScore = maxOf(last.bestScore, result.score),
                )
            } else {
                merged.add(
                    MergedMomentInterval(
                        startTimeMs = result.startTimeMs,
                        endTimeMs = result.endTimeMs,
                        resultIds = setOf(result.id),
                        bestScore = result.score,
                    )
                )
            }
        }
        return merged
    }

    /** Formats a millisecond offset as `m:ss` (or `h:mm:ss` past an hour). */
    fun formatTime(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0) / 1000).toInt()
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }
}

/** Stable vector-store record id for one video window (Gallery uses `<project>/<window>`). */
fun momentRecordId(videoKey: String, startTimeMs: Long): String = "vmf/$videoKey/$startTimeMs"
