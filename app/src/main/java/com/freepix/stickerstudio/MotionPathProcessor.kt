package com.freepix.stickerstudio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.freepix.stickerstudio.core.MotionPathEngine
import com.freepix.stickerstudio.core.MotionPoint
import com.freepix.stickerstudio.core.SimpleGifEncoder
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoder
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoderOptions
import com.aureusapps.android.webpandroid.encoder.WebPMuxAnimParams
import com.aureusapps.android.webpandroid.encoder.WebPConfig
import com.aureusapps.android.webpandroid.encoder.WebPPreset
import java.io.ByteArrayOutputStream

object MotionPathProcessor {
    fun exportGif(
        context: Context,
        sticker: Bitmap,
        points: List<MotionPoint>,
        durationMillis: Int,
        scale: Float,
        rotateAlongPath: Boolean
    ): Uri? = runCatching {
        require(points.size >= 2)
        require(durationMillis in 500..5000)
        require(scale in 0.25f..1.5f)
        val path = MotionPathEngine.normalize(points)
        require(path.size >= 2)

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "freepix_motion_${System.currentTimeMillis()}.gif")
            put(MediaStore.Images.Media.MIME_TYPE, "image/gif")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FREEPIX")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val destination = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        var keep = false
        try {
            val output = ByteArrayOutputStream()
            val frameCount = (durationMillis / 100).coerceIn(5, 50)
            val frameDelay = durationMillis / frameCount
            val encoder = SimpleGifEncoder(output, 512, 512, loopCount = 0)
            val frameBitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(frameBitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            try {
                for (frameIndex in 0 until frameCount) {
                    val progress = if (frameCount == 1) 0f else frameIndex.toFloat() / (frameCount - 1)
                    val point = MotionPathEngine.sample(path, progress)
                    frameBitmap.eraseColor(android.graphics.Color.TRANSPARENT)
                    canvas.save()
                    val centerX = point.x * 512f
                    val centerY = point.y * 512f
                    canvas.translate(centerX, centerY)
                    if (rotateAlongPath) canvas.rotate(MotionPathEngine.angleDegrees(path, progress))
                    val ratio = minOf(1f, 420f / maxOf(sticker.width, sticker.height).toFloat()) * scale
                    val width = sticker.width * ratio
                    val height = sticker.height * ratio
                    canvas.drawBitmap(sticker, null, android.graphics.RectF(-width / 2f, -height / 2f, width / 2f, height / 2f), paint)
                    canvas.restore()
                    val pixels = IntArray(512 * 512)
                    frameBitmap.getPixels(pixels, 0, 512, 0, 0, 512, 512)
                    encoder.addFrame(pixels, frameDelay)
                }
                encoder.finish()
            } finally {
                frameBitmap.recycle()
            }
            val bytes = output.toByteArray()
            if (bytes.isEmpty() || bytes.size > 10 * 1024 * 1024) return null
            resolver.openOutputStream(destination)?.use { it.write(bytes) } ?: return null
            if (Build.VERSION.SDK_INT >= 29) {
                resolver.update(destination, ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }, null, null)
            }
            keep = true
            destination
        } finally {
            if (!keep) resolver.delete(destination, null, null)
        }
    }.getOrNull()
    fun exportAnimatedWebp(
        context: Context,
        sticker: Bitmap,
        points: List<MotionPoint>,
        durationMillis: Int,
        scale: Float,
        rotateAlongPath: Boolean
    ): Uri? = runCatching {
        require(points.size >= 2)
        require(durationMillis in 500..5000)
        require(scale in 0.25f..1.5f)
        val path = MotionPathEngine.normalize(points)
        require(path.size >= 2)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "freepix_motion_${System.currentTimeMillis()}.webp")
            put(MediaStore.Images.Media.MIME_TYPE, "image/webp")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FREEPIX")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val destination = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        var keep = false
        var encoder: WebPAnimEncoder? = null
        try {
            val active = WebPAnimEncoder(
                context, 512, 512,
                WebPAnimEncoderOptions(
                    minimizeSize = true,
                    animParams = WebPMuxAnimParams(backgroundColor = 0, loopCount = 0)
                )
            )
            encoder = active
            active.configure(
                WebPConfig(
                    lossless = WebPConfig.COMPRESSION_LOSSY,
                    quality = 72f,
                    method = 6,
                    alphaCompression = WebPConfig.ALPHA_COMPRESSION_WITH_LOSSLESS,
                    alphaFiltering = WebPConfig.ALPHA_FILTERING_BEST,
                    exact = true,
                    lowMemory = true
                ),
                WebPPreset.WEBP_PRESET_PICTURE
            )
            val frameCount = (durationMillis / 100).coerceIn(5, 50)
            val frameDelay = durationMillis / frameCount
            val frame = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(frame)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            try {
                for (index in 0 until frameCount) {
                    val progress = index.toFloat() / (frameCount - 1).coerceAtLeast(1)
                    val point = MotionPathEngine.sample(path, progress)
                    frame.eraseColor(android.graphics.Color.TRANSPARENT)
                    canvas.save()
                    canvas.translate(point.x * 512f, point.y * 512f)
                    if (rotateAlongPath) canvas.rotate(MotionPathEngine.angleDegrees(path, progress))
                    val ratio = minOf(1f, 420f / maxOf(sticker.width, sticker.height).toFloat()) * scale
                    val width = sticker.width * ratio
                    val height = sticker.height * ratio
                    canvas.drawBitmap(sticker, null, android.graphics.RectF(-width / 2f, -height / 2f, width / 2f, height / 2f), paint)
                    canvas.restore()
                    active.addFrame(index.toLong() * frameDelay, frame)
                }
            } finally {
                frame.recycle()
            }
            active.assemble(durationMillis.toLong(), destination)
            val size = resolver.openFileDescriptor(destination, "r")?.use { it.statSize } ?: -1L
            if (size !in 1..500_000L) return null
            if (Build.VERSION.SDK_INT >= 29) {
                resolver.update(destination, ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }, null, null)
            }
            keep = true
            destination
        } finally {
            encoder?.release()
            if (!keep) resolver.delete(destination, null, null)
        }
    }.getOrNull()

}
