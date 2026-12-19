package com.freepix.stickerstudio.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

class SimpleGifEncoderTest {
    @Test
    fun writesDecodableAnimatedGifWithTransparency() {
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

        val imageInput = ImageIO.createImageInputStream(ByteArrayInputStream(bytes))
        val reader = ImageIO.getImageReaders(imageInput).asSequence().first()
        reader.input = imageInput
        assertEquals(2, reader.getNumImages(true))
        val frame = reader.read(0)
        assertEquals(0, frame.getRGB(1, 0) ushr 24)
        reader.dispose()
        imageInput.close()
    }
    @Test
    fun decodesFramesAfterLzwDictionaryGrowth() {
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

        val imageInput = ImageIO.createImageInputStream(ByteArrayInputStream(output.toByteArray()))
        val reader = ImageIO.getImageReaders(imageInput).asSequence().first()
        reader.input = imageInput
        assertEquals(1, reader.getNumImages(true))
        assertEquals(64, reader.read(0).width)
        reader.dispose()
        imageInput.close()
    }

}
