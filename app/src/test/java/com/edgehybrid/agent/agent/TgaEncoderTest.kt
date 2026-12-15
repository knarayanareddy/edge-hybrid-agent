package com.edgehybrid.agent.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TgaEncoderTest {

    @Test
    fun `header encodes dimensions and 32-bit top-down layout`() {
        val header = TgaEncoder.header(320, 240)
        assertEquals(20, header.size)
        assertEquals(2, header[0].toInt()) // dummy ID length
        assertEquals(2, header[2].toInt()) // uncompressed true-color
        assertEquals(64, header[12].toInt()) // 320 = 0x40
        assertEquals(1, header[13].toInt()) // 320 >> 8
        assertEquals(-16, header[14].toInt()) // 240 = 0xF0 as signed byte
        assertEquals(0, header[15].toInt())
        assertEquals(32, header[16].toInt()) // bits per pixel
        assertEquals(0x28, header[17].toInt()) // top-down, 8 alpha bits
    }

    @Test(expected = IllegalArgumentException::class)
    fun `header rejects zero dimensions`() {
        TgaEncoder.header(0, 240)
    }

    @Test
    fun `header high bytes carry width beyond 255`() {
        val header = TgaEncoder.header(1024, 768)
        assertEquals(0, header[12].toInt())
        assertEquals(4, header[13].toInt())
        assertTrue(header[15].toInt() == 3)
    }
}
