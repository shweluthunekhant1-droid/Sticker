package com.freepix.stickerstudio.core

data class StickerDocument(
    val sourceUri: String,
    val width: Int,
    val height: Int,
    val caption: String = "",
    val outlineWidth: Int = 0,
    val isTransparent: Boolean = false
) {
    init {
        require(sourceUri.isNotBlank()) { "A source image is required" }
        require(width > 0 && height > 0) { "Image dimensions must be positive" }
        require(outlineWidth in 0..32) { "Outline width must be between 0 and 32" }
    }

    fun withCaption(value: String) = copy(caption = value.take(80))
    fun withOutline(value: Int) = copy(outlineWidth = value.coerceIn(0, 32))
}

data class StickerPack(
    val id: String,
    val title: String,
    val author: String,
    val stickers: List<StickerDocument> = emptyList(),
    val isFavorite: Boolean = false
) {
    init {
        require(id.isNotBlank())
        require(title.isNotBlank())
        require(author.isNotBlank())
        require(stickers.size <= 120) { "A pack cannot contain more than 120 stickers" }
    }

    fun add(sticker: StickerDocument): StickerPack {
        require(stickers.size < 120) { "Pack is full" }
        return copy(stickers = stickers + sticker)
    }

    fun removeAt(index: Int): StickerPack {
        require(index in stickers.indices)
        return copy(stickers = stickers.toMutableList().also { it.removeAt(index) })
    }
}

enum class StickerExportFormat { PNG, WEBP, GIF, TGS, WEBM }

data class ExportValidation(val valid: Boolean, val reasons: List<String>)

object StickerExportRules {
    fun validateWhatsAppStatic(width: Int, height: Int, byteCount: Long, hasTransparency: Boolean): ExportValidation {
        val errors = mutableListOf<String>()
        if (width != 512 || height != 512) errors += "WhatsApp static stickers must be 512 x 512"
        if (byteCount !in 1..(100L * 1024L)) errors += "WhatsApp static sticker must be at most 100 KB"
        if (!hasTransparency) errors += "WhatsApp sticker background must be transparent"
        return ExportValidation(errors.isEmpty(), errors)
    }

    fun validateWhatsAppAnimated(
        width: Int,
        height: Int,
        byteCount: Long,
        hasTransparency: Boolean,
        durationMillis: Long,
        frameCount: Int
    ): ExportValidation {
        val errors = mutableListOf<String>()
        if (width != 512 || height != 512) errors += "WhatsApp animated stickers must be 512 x 512"
        if (byteCount !in 1..(500_000L)) errors += "WhatsApp animated sticker must be at most 500,000 bytes"
        if (!hasTransparency) errors += "WhatsApp animated sticker background must be transparent"
        if (durationMillis !in 1..10_000) errors += "WhatsApp animated sticker duration must be at most 10 seconds"
        if (frameCount < 2) errors += "WhatsApp animated sticker must contain multiple frames"
        return ExportValidation(errors.isEmpty(), errors)
    }

    fun validateWhatsAppPack(stickerCount: Int): ExportValidation {
        val errors = mutableListOf<String>()
        if (stickerCount !in 3..30) errors += "WhatsApp packs must contain 3 to 30 stickers"
        return ExportValidation(errors.isEmpty(), errors)
    }

    fun validateStatic(
        width: Int,
        height: Int,
        byteCount: Long,
        format: StickerExportFormat,
        hasTransparency: Boolean = true,
        maxByteCount: Long = 512L * 1024L
    ): ExportValidation {
        val errors = mutableListOf<String>()
        if (width != 512 || height != 512) errors += "Static sticker canvas must be 512 x 512"
        if (byteCount <= 0) errors += "Export file is empty"
        if (format !in setOf(StickerExportFormat.PNG, StickerExportFormat.WEBP)) errors += "Unsupported static sticker format"
        if (!hasTransparency) errors += "Sticker background must be transparent"
        if (byteCount > maxByteCount) errors += "Static sticker exceeds the configured file-size limit"
        return ExportValidation(errors.isEmpty(), errors)
    }

    fun validateAnimated(
        width: Int,
        height: Int,
        durationMillis: Long,
        byteCount: Long,
        format: StickerExportFormat,
        frameRate: Int = 30
    ): ExportValidation {
        val errors = mutableListOf<String>()
        if (width != 512 || height != 512) errors += "Animated sticker canvas must be 512 x 512"
        if (durationMillis !in 1..3000) errors += "Animation duration must be between 1 and 3000 ms"
        if (byteCount <= 0) errors += "Export file is empty"
        when (format) {
            StickerExportFormat.TGS -> {
                if (byteCount > 64L * 1024L) errors += "Telegram TGS sticker exceeds 64 KB"
                if (frameRate != 60) errors += "Telegram TGS stickers must run at 60 FPS"
            }
            StickerExportFormat.WEBM -> {
                if (byteCount > 256L * 1024L) errors += "Telegram WEBM sticker exceeds 256 KB"
                if (frameRate !in 1..30) errors += "Telegram WEBM stickers support up to 30 FPS"
            }
            else -> errors += "Telegram animated stickers must use TGS or WEBM, not GIF or animated WebP"
        }
        return ExportValidation(errors.isEmpty(), errors)
    }
}
