package com.edgehybrid.agent.tts

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class LocalTtsEngineTest {

    @Test
    fun `floatToPcm16 converts samples to little-endian PCM16`() {
        val pcm = LocalTtsEngine.floatToPcm16(floatArrayOf(0f, 1f, -1f, 0.5f))
        assertEquals(8, pcm.size) // 4 samples * 2 bytes

        val shorts = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        assertEquals(0, shorts.get(0).toInt())
        assertEquals(Short.MAX_VALUE.toInt(), shorts.get(1).toInt())
        assertEquals(Short.MIN_VALUE + 1, shorts.get(2).toInt()) // -1f clips to -32767
        assertEquals(Short.MAX_VALUE / 2, shorts.get(3).toInt())
    }

    @Test
    fun `floatToPcm16 clamps out-of-range samples`() {
        val pcm = LocalTtsEngine.floatToPcm16(floatArrayOf(2f, -2f, Float.NaN))
        val shorts = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        assertEquals(Short.MAX_VALUE.toInt(), shorts.get(0).toInt())
        assertEquals(Short.MIN_VALUE + 1, shorts.get(1).toInt())
        // NaN coerces to 0f via coerceIn
        assertEquals(0, shorts.get(2).toInt())
    }
}
