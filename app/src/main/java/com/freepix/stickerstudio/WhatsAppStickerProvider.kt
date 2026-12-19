package com.freepix.stickerstudio

import android.content.ContentProvider
import android.content.ContentValues
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileOutputStream
import java.io.ByteArrayOutputStream
import org.json.JSONArray
import com.freepix.stickerstudio.core.StickerExportRules
import com.aureusapps.android.webpandroid.decoder.WebPDecoder
import java.io.FileNotFoundException

/**
 * WhatsApp's documented sticker ContentProvider contract.
 * Only user-created, validated static or animated WEBP sticker packs are exposed.
 */
class WhatsAppStickerProvider : ContentProvider() {
    companion object {
        const val AUTHORITY = "com.freepix.stickerstudio.whatsapp.stickers"
        private const val META = "metadata"
        private const val STICKERS = "stickers"
        private const val ASSET = "stickers_asset"

        private const val PACK_ID = "sticker_pack_identifier"
        private const val PACK_NAME = "sticker_pack_name"
        private const val PACK_PUBLISHER = "sticker_pack_publisher"
        private const val PACK_ICON = "sticker_pack_icon"
        private const val ANDROID_LINK = "android_play_store_link"
        private const val IOS_LINK = "ios_app_store_link"
        private const val PUBLISHER_EMAIL = "sticker_pack_publisher_email"
        private const val PUBLISHER_WEBSITE = "sticker_pack_publisher_website"
        private const val PRIVACY_WEBSITE = "sticker_pack_privacy_policy_website"
        private const val LICENSE_WEBSITE = "sticker_pack_license_agreement_website"
        private const val IMAGE_VERSION = "image_data_version"
        private const val AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        private const val ANIMATED = "animated_sticker_pack"
        private const val FILE_NAME = "sticker_file_name"
        private const val EMOJI = "sticker_emoji"
        private const val ACCESSIBILITY = "sticker_accessibility_text"
        private const val SOUND = "sticker_sound_file_name"
    }

    private data class Item(val fileName: String, val uri: Uri, val bytes: Int)
    private data class Pack(val id: String, val name: String, val items: List<Item>, val animated: Boolean)

    override fun onCreate(): Boolean = true

    private fun readPacks(): List<Pack> {
        val ctx = context ?: return emptyList()
        val raw = ctx.getSharedPreferences("freepix", 0).getString("stickers", "[]") ?: "[]"
        val json = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val grouped = linkedMapOf<Pair<String, Boolean>, MutableList<Item>>()
        for (i in 0 until json.length()) {
            val obj = json.optJSONObject(i) ?: continue
            if (obj.optString("mimeType", "image/png") != "image/webp") continue
            val packName = obj.optString("pack").trim()
            val animated = obj.optBoolean("animated", false)
            val uri = runCatching { Uri.parse(obj.optString("uri")) }.getOrNull() ?: continue
            if (packName.isBlank() || uri.scheme.isNullOrBlank()) continue
            // Bound reads before allocating the full file: pack metadata queries may be
            // repeated by WhatsApp and must not load arbitrarily large user files into memory.
            val maxBytes = if (animated) 500 * 1024 else 100 * 1024
            val bytes = runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    val output = ByteArrayOutputStream(minOf(maxBytes, 64 * 1024))
                    val buffer = ByteArray(8 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (output.size() + count > maxBytes) return@use null
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
            }.getOrNull() ?: continue
            if (bytes.isEmpty()) continue
            if (animated) {
                if (bytes.size > 500 * 1024) continue
                val decoder = runCatching { WebPDecoder(ctx).apply { setDataSource(uri) } }.getOrNull() ?: continue
                val animatedValid = try {
                    val info = decoder.decodeInfo()
                    var duration = 0
                    var frameIndex = 0
                    var hasTransparentPixels = false
                    while (decoder.hasNextFrame()) {
                        val frame = decoder.decodeNextFrame()
                        duration = maxOf(duration, frame.timestamp)
                        val decodedBitmap = frame.frame
                        if (frameIndex == 0 && decodedBitmap != null) {
                            hasTransparentPixels = hasTransparentPixel(decodedBitmap)
                        }
                        frameIndex++
                    }
                    info.width == 512 && info.height == 512 && info.hasAlpha && info.hasAnimation &&
                        info.frameCount >= 2 && hasTransparentPixels &&
                        StickerExportRules.validateWhatsAppAnimated(
                            info.width, info.height, bytes.size.toLong(), hasTransparentPixels,
                            duration.toLong(), info.frameCount
                        ).valid
                } catch (_: Exception) {
                    false
                } finally {
                    decoder.release()
                }
                if (!animatedValid) continue
            } else {
                if (bytes.size > 100 * 1024) continue
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth != 512 || bounds.outHeight != 512) continue
                val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
                val transparent = hasTransparentPixel(bitmap)
                bitmap.recycle()
                if (!StickerExportRules.validateWhatsAppStatic(512, 512, bytes.size.toLong(), transparent).valid) continue
            }
            val key = packName to animated
            val itemIndex = grouped.getOrPut(key) { mutableListOf() }.size
            grouped[key]?.add(Item("sticker_$itemIndex.webp", uri, bytes.size))
        }
        return grouped.mapNotNull { (key, items) ->
            val (name, animated) = key
            if (!StickerExportRules.validateWhatsAppPack(items.size).valid) null
            else Pack(packId(name, animated), name, items.toList(), animated)
        }
    }

    private fun hasTransparentPixel(bitmap: android.graphics.Bitmap): Boolean {
        val row = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            if (row.any { android.graphics.Color.alpha(it) < 255 }) return true
        }
        return false
    }

    private fun packId(name: String, animated: Boolean): String {
        val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(28).ifBlank { "pack" }
        return "fp_${slug}_${name.hashCode().toUInt().toString(36)}_${if (animated) "anim" else "static"}"
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val segments = uri.pathSegments
        val packs = readPacks()
        return when {
            segments.size == 1 && segments[0] == META -> {
                val cursor = MatrixCursor(arrayOf(
                    PACK_ID, PACK_NAME, PACK_PUBLISHER, PACK_ICON,
                    ANDROID_LINK, IOS_LINK, PUBLISHER_EMAIL, PUBLISHER_WEBSITE,
                    PRIVACY_WEBSITE, LICENSE_WEBSITE, IMAGE_VERSION, AVOID_CACHE, ANIMATED
                ))
                packs.forEach { pack ->
                    cursor.addRow(arrayOf(
                        pack.id, pack.name, "FREEPIX", "tray.png",
                        "", "", "", "", "", "", "1", 0, if (pack.animated) 1 else 0
                    ))
                }
                cursor.setNotificationUri(context?.contentResolver, uri)
                cursor
            }
            segments.size == 2 && segments[0] == META -> {
                val cursor = MatrixCursor(arrayOf(
                    PACK_ID, PACK_NAME, PACK_PUBLISHER, PACK_ICON,
                    ANDROID_LINK, IOS_LINK, PUBLISHER_EMAIL, PUBLISHER_WEBSITE,
                    PRIVACY_WEBSITE, LICENSE_WEBSITE, IMAGE_VERSION, AVOID_CACHE, ANIMATED
                ))
                packs.filter { it.id == segments[1] }.forEach { pack ->
                    cursor.addRow(arrayOf(
                        pack.id, pack.name, "FREEPIX", "tray.png",
                        "", "", "", "", "", "", "1", 0, if (pack.animated) 1 else 0
                    ))
                }
                cursor.setNotificationUri(context?.contentResolver, uri)
                cursor
            }
            segments.size == 2 && segments[0] == STICKERS -> {
                val cursor = MatrixCursor(arrayOf(FILE_NAME, EMOJI, ACCESSIBILITY, SOUND))
                packs.firstOrNull { it.id == segments[1] }?.items?.forEach { item ->
                    cursor.addRow(arrayOf(item.fileName, "🙂", "FREEPIX sticker", ""))
                }
                cursor.setNotificationUri(context?.contentResolver, uri)
                cursor
            }
            else -> throw IllegalArgumentException("Unknown sticker provider URI: $uri")
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        val segments = uri.pathSegments
        if (segments.size != 3 || segments[0] != ASSET) throw FileNotFoundException("Unknown sticker asset")
        val pack = readPacks().firstOrNull { it.id == segments[1] } ?: throw FileNotFoundException("Pack not found")
        val ctx = context ?: throw FileNotFoundException("Provider context unavailable")
        if (segments[2] == "tray.png") {
            val firstStickerKey = pack.items.firstOrNull()?.uri?.toString()?.hashCode() ?: 0
            val tray = File(ctx.cacheDir, "freepix_tray_${pack.id}_${firstStickerKey}.png")
            if (!tray.exists()) {
                val first = pack.items.firstOrNull() ?: throw FileNotFoundException("Pack has no stickers")
                val bitmap = ctx.contentResolver.openInputStream(first.uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it)
                } ?: throw FileNotFoundException("Tray image unavailable")
                var trayBytes: ByteArray? = null
                for (size in listOf(96, 64, 48, 32, 24)) {
                    val scaled = android.graphics.Bitmap.createScaledBitmap(bitmap, size, size, true)
                    val encoded = ByteArrayOutputStream().use { output ->
                        scaled.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output)
                        output.toByteArray()
                    }
                    scaled.recycle()
                    if (encoded.isNotEmpty() && encoded.size <= 50 * 1024) {
                        trayBytes = encoded
                        break
                    }
                }
                bitmap.recycle()
                val iconBytes = trayBytes ?: throw FileNotFoundException("Could not create a tray icon under 50 KB")
                FileOutputStream(tray).use { it.write(iconBytes) }
            }
            return AssetFileDescriptor(
                ParcelFileDescriptor.open(tray, ParcelFileDescriptor.MODE_READ_ONLY),
                0,
                tray.length()
            )
        }
        val item = pack.items.firstOrNull { it.fileName == segments[2] } ?: throw FileNotFoundException("Sticker not found")
        return ctx.contentResolver.openAssetFileDescriptor(item.uri, "r")
            ?: throw FileNotFoundException("Sticker content unavailable")
    }

    override fun getType(uri: Uri): String {
        val segments = uri.pathSegments
        return when {
            segments.size == 1 && segments[0] == META -> "vnd.android.cursor.dir/vnd.$AUTHORITY.metadata"
            segments.size == 2 && segments[0] == META -> "vnd.android.cursor.item/vnd.$AUTHORITY.metadata"
            segments.size == 2 && segments[0] == STICKERS -> "vnd.android.cursor.dir/vnd.$AUTHORITY.stickers"
            segments.size == 3 && segments[0] == ASSET && segments[2] == "tray.png" -> "image/png"
            segments.size == 3 && segments[0] == ASSET -> "image/webp"
            else -> throw IllegalArgumentException("Unknown sticker provider URI: $uri")
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("Read-only sticker provider")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Read-only sticker provider")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = throw UnsupportedOperationException("Read-only sticker provider")
}
