package com.freepix.stickerstudio.core

import java.io.OutputStream

/**
 * Small GIF89a encoder for Android bitmap pixel arrays.
 * Uses a shared 3-3-1 color table and binary transparency.
 */
class SimpleGifEncoder(
    private val output: OutputStream,
    private val width: Int,
    private val height: Int,
    private val loopCount: Int = 0
) {
    private var finished = false

    init {
        require(width in 1..65535 && height in 1..65535)
        require(loopCount >= 0)
        output.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShort(width)
        writeShort(height)
        output.write(0xF7) // global 256-color table
        output.write(0) // background index is transparent
        output.write(0) // pixel aspect ratio
        writePalette()
        // Netscape loop extension: zero means loop forever.
        output.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B, 0x4E, 0x45, 0x54, 0x53, 0x43, 0x41, 0x50, 0x45, 0x32, 0x2E, 0x30, 0x03, 0x01))
        writeShort(loopCount)
        output.write(0)
    }

    fun addFrame(argb: IntArray, durationMillis: Int) {
        check(!finished) { "GIF encoder is already finished" }
        require(argb.size == width * height)
        val delay = (durationMillis / 10).coerceIn(2, 65535)
        // Graphic Control Extension, disposal=background, transparency index=0.
        output.write(byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x09))
        writeShort(delay)
        output.write(0)
        output.write(0)

        // Image descriptor with no local color table.
        output.write(0x2C)
        writeShort(0)
        writeShort(0)
        writeShort(width)
        writeShort(height)
        output.write(0)
        output.write(8) // LZW minimum code size

        val indexed = ByteArray(argb.size)
        for (i in argb.indices) {
            val color = argb[i]
            val alpha = color ushr 24
            indexed[i] = if (alpha < 128) {
                0
            } else {
                val red = (color ushr 16) and 0xFF
                val green = (color ushr 8) and 0xFF
                val blue = color and 0xFF
                (1 + ((red ushr 5) shl 4) + ((green ushr 5) shl 1) + (blue ushr 7)).toByte()
            }
        }
        writeSubBlocks(lzw(indexed))
    }

    fun finish() {
        if (finished) return
        output.write(0x3B)
        output.flush()
        finished = true
    }

    private fun writePalette() {
        output.write(0); output.write(0); output.write(0) // transparent index
        for (index in 0 until 128) {
            val red = ((index ushr 4) and 7) * 255 / 7
            val green = ((index ushr 1) and 7) * 255 / 7
            val blue = (index and 1) * 255
            output.write(red)
            output.write(green)
            output.write(blue)
        }
        repeat(127) {
            output.write(0); output.write(0); output.write(0)
        }
    }

    private fun writeShort(value: Int) {
        output.write(value and 0xFF)
        output.write((value ushr 8) and 0xFF)
    }

    private fun writeSubBlocks(bytes: ByteArray) {
        var offset = 0
        while (offset < bytes.size) {
            val count = minOf(255, bytes.size - offset)
            output.write(count)
            output.write(bytes, offset, count)
            offset += count
        }
        output.write(0)
    }

    private fun lzw(input: ByteArray): ByteArray {
        val clearCode = 256
        val endCode = 257
        val dictionary = HashMap<Long, Int>(4096)
        val bytes = java.io.ByteArrayOutputStream()
        var bitBuffer = 0
        var bitCount = 0
        var codeSize = 9
        var nextCode = 258

        fun emit(code: Int) {
            bitBuffer = bitBuffer or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                bytes.write(bitBuffer and 0xFF)
                bitBuffer = bitBuffer ushr 8
                bitCount -= 8
            }
        }

        emit(clearCode)
        if (input.isNotEmpty()) {
            var prefix = input[0].toInt() and 0xFF
            for (i in 1 until input.size) {
                val next = input[i].toInt() and 0xFF
                val key = (prefix.toLong() shl 8) or next.toLong()
                val found = dictionary[key]
                if (found != null) {
                    prefix = found
                } else {
                    emit(prefix)
                    if (nextCode < 4096) {
                        dictionary[key] = nextCode++
                        if (nextCode == (1 shl codeSize) && codeSize < 12) codeSize++
                    } else {
                        emit(clearCode)
                        dictionary.clear()
                        codeSize = 9
                        nextCode = 258
                    }
                    prefix = next
                }
            }
            emit(prefix)
        }
        emit(endCode)
        if (bitCount > 0) bytes.write(bitBuffer and 0xFF)
        return bytes.toByteArray()
    }
}
