package com.freepix.stickerstudio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.PorterDuff
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.freepix.stickerstudio.core.SimpleGifEncoder
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoder
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoderOptions
import com.aureusapps.android.webpandroid.encoder.WebPMuxAnimParams
import com.aureusapps.android.webpandroid.encoder.WebPConfig
import com.aureusapps.android.webpandroid.encoder.WebPPreset
import java.io.ByteArrayOutputStream

object AnimationProcessor {
    fun isGif(context: Context, uri: Uri): Boolean {
        val mime = context.contentResolver.getType(uri).orEmpty()
        return mime.equals("image/gif", true) || uri.lastPathSegment?.endsWith(".gif", true) == true
    }

    fun durationMillis(context: Context, uri: Uri): Int? = runCatching {
        if (isGif(context, uri)) {
            val movie = context.contentResolver.openInputStream(uri)?.use { Movie.decodeStream(it) }
                ?: return null
            movie.duration().coerceAtLeast(100)
        } else {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.toInt()?.coerceAtLeast(100)
            } finally {
                retriever.release()
            }
        }
    }.getOrNull()

    fun gifFrame(context: Context, uri: Uri, timeMillis: Int): Bitmap? = runCatching {
        val movie = context.contentResolver.openInputStream(uri)?.use { Movie.decodeStream(it) }
            ?: return null
        val width = movie.width().coerceAtLeast(1)
        val height = movie.height().coerceAtLeast(1)
        val output = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(android.graphics.Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        movie.setTime(timeMillis.coerceAtLeast(0))
        val scale = minOf(512f / width, 512f / height)
        val left = (512f - width * scale) / 2f
        val top = (512f - height * scale) / 2f
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        movie.draw(canvas, 0f, 0f)
        canvas.restore()
        output
    }.getOrNull()

    fun exportGif(context: Context, uri: Uri, startMillis: Int, endMillis: Int): Uri? = runCatching {
        val total = durationMillis(context, uri) ?: return null
        val start = startMillis.coerceIn(0, (total - 100).coerceAtLeast(0))
        val end = endMillis.coerceIn(start + 100, total).coerceAtMost(start + 10_000)
        val span = (end - start).coerceAtLeast(100)
        val frameCount = (span / 100).coerceIn(2, 30)
        val frameDelay = (span / frameCount).coerceAtLeast(20)
        val output = ByteArrayOutputStream()
        val encoder = SimpleGifEncoder(output, 512, 512, loopCount = 0)
        val gif = isGif(context, uri)
        val movie = if (gif) {
            context.contentResolver.openInputStream(uri)?.use { Movie.decodeStream(it) }
                ?: return null
        } else null
        val retriever = if (!gif) MediaMetadataRetriever().apply { setDataSource(context, uri) } else null
        try {
            for (index in 0 until frameCount) {
                val time = (start + index * frameDelay).coerceAtMost(end - 1)
                val frame = if (movie != null) {
                    drawMovieFrame(movie, time)
                } else {
                    val raw = if (Build.VERSION.SDK_INT >= 27) {
                        retriever!!.getScaledFrameAtTime(
                            time * 1000L,
                            MediaMetadataRetriever.OPTION_CLOSEST,
                            512,
                            512
                        )
                    } else {
                        retriever!!.getFrameAtTime(time * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    } ?: return null
                    fitBitmap(raw).also { raw.recycle() }
                }
                val pixels = IntArray(512 * 512)
                frame.getPixels(pixels, 0, 512, 0, 0, 512, 512)
                encoder.addFrame(pixels, frameDelay)
                frame.recycle()
            }
            encoder.finish()
        } finally {
            retriever?.release()
        }
        val bytes = output.toByteArray()
        if (bytes.isEmpty() || bytes.size > 10 * 1024 * 1024) return null
        saveBytes(context, "freepix_animation_${System.currentTimeMillis()}.gif", "image/gif", bytes)
    }.getOrNull()

    fun exportAnimatedWebp(context: Context, uri: Uri, startMillis: Int, endMillis: Int): Uri? = runCatching {
        val total = durationMillis(context, uri) ?: return null
        val start = startMillis.coerceIn(0, (total - 100).coerceAtLeast(0))
        val end = endMillis.coerceIn(start + 100, total).coerceAtMost(start + 10_000)
        val span = (end - start).coerceAtLeast(100)
        val frameCount = (span / 100).coerceIn(2, 100)
        val frameDelay = (span / frameCount).coerceAtLeast(8)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "freepix_animated_${System.currentTimeMillis()}.webp")
            put(MediaStore.Images.Media.MIME_TYPE, "image/webp")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FREEPIX")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val destination = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        var keepFile = false
        var encoder: WebPAnimEncoder? = null
        var retriever: MediaMetadataRetriever? = null
        try {
            val activeEncoder = WebPAnimEncoder(
                context,
                512,
                512,
                WebPAnimEncoderOptions(
                    minimizeSize = true,
                    animParams = WebPMuxAnimParams(backgroundColor = 0, loopCount = 0)
                )
            )
            encoder = activeEncoder
            val gif = isGif(context, uri)
            val movie = if (gif) {
                resolver.openInputStream(uri)?.use { Movie.decodeStream(it) } ?: return null
            } else null
            if (!gif) retriever = MediaMetadataRetriever().apply { setDataSource(context, uri) }

            activeEncoder.configure(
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
            for (index in 0 until frameCount) {
                val time = (start + index * frameDelay).coerceAtMost(end - 1)
                val frame = if (movie != null) {
                    drawMovieFrame(movie, time)
                } else {
                    val raw = if (Build.VERSION.SDK_INT >= 27) {
                        retriever!!.getScaledFrameAtTime(
                            time * 1000L,
                            MediaMetadataRetriever.OPTION_CLOSEST,
                            512,
                            512
                        )
                    } else {
                        retriever!!.getFrameAtTime(time * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    } ?: return null
                    fitBitmap(raw).also { raw.recycle() }
                }
                activeEncoder.addFrame(index.toLong() * frameDelay, frame)
                frame.recycle()
            }
            activeEncoder.assemble(span.toLong(), destination)
            val size = resolver.openFileDescriptor(destination, "r")?.use { it.statSize } ?: -1L
            if (size !in 1..(500L * 1024L)) return null
            if (Build.VERSION.SDK_INT >= 29) {
                resolver.update(destination, ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }, null, null)
            }
            keepFile = true
            destination
        } finally {
            encoder?.release()
            retriever?.release()
            if (!keepFile) resolver.delete(destination, null, null)
        }
    }.getOrNull()

    private fun drawMovieFrame(movie: Movie, timeMillis: Int): Bitmap {
        val output = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(android.graphics.Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        movie.setTime(timeMillis)
        val width = movie.width().coerceAtLeast(1)
        val height = movie.height().coerceAtLeast(1)
        val scale = minOf(512f / width, 512f / height)
        val left = (512f - width * scale) / 2f
        val top = (512f - height * scale) / 2f
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        movie.draw(canvas, 0f, 0f)
        canvas.restore()
        return output
    }

    private fun fitBitmap(source: Bitmap): Bitmap {
        val output = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(android.graphics.Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val scale = minOf(512f / source.width, 512f / source.height)
        val left = (512f - source.width * scale) / 2f
        val top = (512f - source.height * scale) / 2f
        canvas.drawBitmap(
            source,
            null,
            RectF(left, top, left + source.width * scale, top + source.height * scale),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
        return output
    }

    private fun saveBytes(context: Context, name: String, mime: String, bytes: ByteArray): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FREEPIX")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        val written = resolver.openOutputStream(uri)?.use {
            it.write(bytes)
            true
        } ?: false
        if (!written) {
            resolver.delete(uri, null, null)
            return null
        }
        if (Build.VERSION.SDK_INT >= 29) {
            resolver.update(uri, ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }, null, null)
        }
        return uri
    }
}
