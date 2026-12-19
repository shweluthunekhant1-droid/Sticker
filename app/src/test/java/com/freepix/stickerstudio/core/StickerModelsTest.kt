package com.freepix.stickerstudio.core

import org.junit.Assert.*
import org.junit.Test

class StickerModelsTest {
    private val sticker = StickerDocument("content://image/1", 512, 512)

    @Test fun captionIsLimitedToEightyCharacters() {
        assertEquals(80, sticker.withCaption("x".repeat(100)).caption.length)
    }

    @Test fun outlineIsClampedToSupportedRange() {
        assertEquals(32, sticker.withOutline(99).outlineWidth)
        assertEquals(0, sticker.withOutline(-1).outlineWidth)
    }

    @Test fun packCanAddAndRemoveSticker() {
        val pack = StickerPack("pack-1", "My Pack", "FREEPIX")
        val updated = pack.add(sticker)
        assertEquals(1, updated.stickers.size)
        assertEquals(0, updated.removeAt(0).stickers.size)
    }

    @Test fun validStaticWebpPasses() {
        assertTrue(StickerExportRules.validateStatic(512, 512, 4096, StickerExportFormat.WEBP).valid)
    }

    @Test fun invalidStaticDimensionsFail() {
        assertFalse(StickerExportRules.validateStatic(256, 256, 4096, StickerExportFormat.PNG).valid)
    }

    @Test fun validAnimatedWebpPasses() {
        assertTrue(StickerExportRules.validateAnimated(512, 512, 2500, 8192, StickerExportFormat.WEBP_ANIMATED).valid)
    }

    @Test fun wrongAnimatedFormatFails() {
        assertFalse(StickerExportRules.validateAnimated(512, 512, 1000, 8192, StickerExportFormat.GIF).valid)
    }
}
