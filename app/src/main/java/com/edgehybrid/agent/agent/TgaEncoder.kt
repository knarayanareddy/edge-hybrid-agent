package com.edgehybrid.agent.agent

import android.graphics.Bitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Encodes a [Bitmap] as an uncompressed 32-bit TGA — the byte format LiteRT-LM's
 * `Content.ImageBytes` expects. Same layout as Google AI Edge Gallery's `ImageUtils.encodeTga`:
 * 18-byte header + 2 dummy ID bytes (alignment), then BGRA pixels, top-down.
 */
object TgaEncoder {

    /** Builds the 20-byte TGA preamble (header + dummy ID bytes) for [width] x [height]. */
    fun header(width: Int, height: Int): ByteArray {
        require(width in 1..65535 && height in 1..65535) { "TGA dimensions out of range: ${width}x$height" }
        return ByteArray(20).apply {
            this[0] = 2 // ID length 2 (dummy bytes for alignment)
            this[2] = 2 // uncompressed true-color
            this[12] = (width and 0xFF).toByte()
            this[13] = (width shr 8 and 0xFF).toByte()
            this[14] = (height and 0xFF).toByte()
            this[15] = (height shr 8 and 0xFF).toByte()
            this[16] = 32 // bits per pixel
            this[17] = 0x28 // top-down, 8 alpha bits
        }
    }

    fun encode(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val software = if (bitmap.config == Bitmap.Config.HARDWARE) {
            checkNotNull(bitmap.copy(Bitmap.Config.ARGB_8888, false)) {
                "Failed to copy hardware bitmap"
            }
        } else {
            bitmap
        }
        try {
            val pixels = IntArray(width * height)
            software.getPixels(pixels, 0, width, 0, 0, width, height)
            val data = ByteArray(20 + width * height * 4)
            header(width, height).copyInto(data)
            val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            buffer.position(20)
            // TGA stores BGRA per pixel; Android ARGB ints are 0xAARRGGBB, so write little-endian
            // byte order of the channel-swapped value (B in the low byte).
            for (pixel in pixels) {
                val b = pixel and 0xFF
                val g = (pixel shr 8) and 0xFF
                val r = (pixel shr 16) and 0xFF
                val a = (pixel ushr 24) and 0xFF
                buffer.put(b.toByte())
                buffer.put(g.toByte())
                buffer.put(r.toByte())
                buffer.put(a.toByte())
            }
            return data
        } finally {
            if (software !== bitmap) software.recycle()
        }
    }
}
