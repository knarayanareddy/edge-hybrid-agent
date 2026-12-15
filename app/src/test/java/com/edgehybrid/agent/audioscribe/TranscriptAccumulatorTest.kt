package com.edgehybrid.agent.audioscribe

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptAccumulatorTest {

    @Test
    fun `final segments append and clear interim`() {
        val accumulator = TranscriptAccumulator()
        val interim = accumulator.apply(listOf(TranscriptSegment("hello wor", isFinal = false)))
        assertEquals("hello wor", interim)

        val afterFinal = accumulator.apply(listOf(TranscriptSegment("hello world", isFinal = true)))
        assertEquals("hello world", afterFinal)
        assertEquals("", accumulator.interimTranscript)
    }

    @Test
    fun `multiple finals join with spaces and blank segments are skipped`() {
        val accumulator = TranscriptAccumulator()
        accumulator.apply(
            listOf(
                TranscriptSegment("First.", isFinal = true),
                TranscriptSegment("  ", isFinal = true),
                TranscriptSegment("Second.", isFinal = true),
            )
        )
        assertEquals("First. Second.", accumulator.finalTranscript)
    }

    @Test
    fun `includeInterim false returns only finals`() {
        val accumulator = TranscriptAccumulator()
        accumulator.apply(listOf(TranscriptSegment("done", isFinal = true)))
        val text = accumulator.apply(
            listOf(TranscriptSegment("partial", isFinal = false)),
            includeInterim = false,
        )
        assertEquals("done", text)
    }

    @Test
    fun `reset clears everything`() {
        val accumulator = TranscriptAccumulator()
        accumulator.apply(listOf(TranscriptSegment("gone", isFinal = true)))
        accumulator.reset()
        assertEquals("", accumulator.combinedTranscript)
    }
}
