package com.freepix.stickerstudio.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO

class SimpleGifEncoderTest {
    @Test
    fun writesAnimatedGifWithTransparencyExtension() {
        val output = ByteArrayOutputStream()
        val encoder = SimpleGifEncoder(output, 2, 2, loopCount = 0)
        encoder.addFrame(
            intArrayOf(
                0xFFFF0000.toInt(), 0x00000000,
                0xFF00FF00.toInt(), 0xFF0000FF.toInt()
            ),
            100
        )
        encoder.addFrame(
            intArrayOf(
                0x00000000, 0xFFFFFF00.toInt(),
                0xFF00FFFF.toInt(), 0xFFFF00FF.toInt()
            ),
            120
        )
        encoder.finish()

        val bytes = output.toByteArray()
        assertTrue(bytes.size > 40)
        assertEquals("GIF89a", String(bytes.copyOfRange(0, 6), Charsets.US_ASCII))
        assertEquals(0x3B, bytes.last().toInt() and 0xFF)
        val parsed = inspectGif(bytes)
        assertEquals(2, parsed.frameCount)
        assertEquals(2, parsed.transparentFrameCount)
    }

    @Test
    fun writesLargeFrameAfterLzwDictionaryGrowth() {
        val output = ByteArrayOutputStream()
        val encoder = SimpleGifEncoder(output, 64, 64, loopCount = 0)
        val pixels = IntArray(64 * 64) { index ->
            val red = (index * 37) and 0xFF
            val green = (index * 73) and 0xFF
            val blue = (index * 19) and 0xFF
            (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
        }
        encoder.addFrame(pixels, 100)
        encoder.finish()

        val parsed = inspectGif(output.toByteArray())
        assertEquals(1, parsed.frameCount)
        assertTrue(parsed.imageDataBytes > 0)
        // The JVM GIF decoder validates the LZW stream, including code-width growth.
        val decoded = ImageIO.read(ByteArrayInputStream(output.toByteArray()))
        assertEquals(64, decoded.width)
        assertEquals(64, decoded.height)
    }

    private data class GifInspection(
        val frameCount: Int,
        val transparentFrameCount: Int,
        val imageDataBytes: Int
    )

    private fun inspectGif(bytes: ByteArray): GifInspection {
        require(bytes.size >= 13)
        require(String(bytes.copyOfRange(0, 6), Charsets.US_ASCII) == "GIF89a")
        var offset = 6
        val packed = bytes[offset + 4].toInt() and 0xFF
        offset += 7
        if ((packed and 0x80) != 0) offset += 3 * (1 shl ((packed and 0x07) + 1))
        var frames = 0
        var transparentFrames = 0
        var imageBytes = 0
        var transparencyPending = false

        while (offset < bytes.size) {
            when (bytes[offset++].toInt() and 0xFF) {
                0x3B -> {
                    assertEquals(bytes.size, offset)
                    return GifInspection(frames, transparentFrames, imageBytes)
                }
                0x21 -> {
                    require(offset < bytes.size)
                    val label = bytes[offset++].toInt() and 0xFF
                    if (label == 0xF9) {
                        require((bytes[offset].toInt() and 0xFF) == 4)
                        val flags = bytes[offset + 1].toInt() and 0xFF
                        transparencyPending = (flags and 0x01) != 0
                        offset += 6
                    } else {
                        offset = skipSubBlocks(bytes, offset)
                    }
                }
                0x2C -> {
                    require(offset + 9 <= bytes.size)
                    val imagePacked = bytes[offset + 8].toInt() and 0xFF
                    offset += 9
                    if ((imagePacked and 0x80) != 0) {
                        offset += 3 * (1 shl ((imagePacked and 0x07) + 1))
                    }
                    require(offset < bytes.size)
                    val minimumCodeSize = bytes[offset++].toInt() and 0xFF
                    assertTrue(minimumCodeSize in 2..8)
                    val before = offset
                    offset = skipSubBlocks(bytes, offset)
                    imageBytes += offset - before
                    frames++
                    if (transparencyPending) transparentFrames++
                    transparencyPending = false
                }
                else -> throw AssertionError("Unexpected GIF block at offset ${offset - 1}")
            }
            require(offset <= bytes.size)
        }
        throw AssertionError("GIF trailer is missing")
    }

    private fun skipSubBlocks(bytes: ByteArray, start: Int): Int {
        var offset = start
        while (true) {
            require(offset < bytes.size)
            val size = bytes[offset++].toInt() and 0xFF
            if (size == 0) return offset
            require(offset + size <= bytes.size)
            offset += size
        }
    }
}
