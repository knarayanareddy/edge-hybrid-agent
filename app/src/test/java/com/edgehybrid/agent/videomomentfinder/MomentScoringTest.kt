package com.edgehybrid.agent.videomomentfinder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MomentScoringTest {

    @Test
    fun `windowStarts covers duration with fixed step`() {
        assertEquals(listOf(0L, 2000L, 4000L), MomentScoring.windowStarts(5000))
        assertEquals(emptyList<Long>(), MomentScoring.windowStarts(0))
        assertEquals(3400L, MomentScoring.windowEnd(2000, 3400))
    }

    @Test
    fun `selectTopScoredFrames ranks by score and caps at topK`() {
        val frames = listOf(
            ScoredFrame(0, 2000, 0.2f),
            ScoredFrame(2000, 4000, 0.9f),
            ScoredFrame(4000, 6000, 0.5f),
        )
        assertEquals(
            listOf(2000L, 4000L),
            MomentScoring.selectTopScoredFrames(frames, topK = 2).map { it.startTimeMs },
        )
        // Non-positive topK falls back to the default.
        assertEquals(3, MomentScoring.selectTopScoredFrames(frames, topK = 0).size)
    }

    @Test
    fun `computeMergedIntervals merges adjacent windows within tolerance`() {
        val results = listOf(
            MomentSearchResult("a", 0, 2000, 0.5f),
            MomentSearchResult("b", 2400, 4400, 0.9f), // gap 400ms <= 500ms tolerance
            MomentSearchResult("c", 10000, 12000, 0.7f),
        )
        val merged = MomentScoring.computeMergedIntervals(results)
        assertEquals(2, merged.size)
        assertEquals(setOf("a", "b"), merged[0].resultIds)
        assertEquals(4400L, merged[0].endTimeMs)
        assertEquals(0.9f, merged[0].bestScore, 0.001f)
        assertEquals(setOf("c"), merged[1].resultIds)
    }

    @Test
    fun `computeMergedIntervals keeps far-apart windows separate`() {
        val results = listOf(
            MomentSearchResult("a", 0, 2000, 0.5f),
            MomentSearchResult("b", 2600, 4600, 0.6f), // gap 600ms > 500ms tolerance
        )
        assertEquals(2, MomentScoring.computeMergedIntervals(results).size)
        assertTrue(MomentScoring.computeMergedIntervals(emptyList()).isEmpty())
    }

    @Test
    fun `formatTime renders minutes-seconds and hours form`() {
        assertEquals("0:00", MomentScoring.formatTime(0))
        assertEquals("1:05", MomentScoring.formatTime(65_000))
        assertEquals("1:02:03", MomentScoring.formatTime(3_723_000))
    }

    @Test
    fun `record id embeds video key and window start`() {
        assertEquals("vmf/clip-42/4000", momentRecordId("clip-42", 4000))
    }
}
