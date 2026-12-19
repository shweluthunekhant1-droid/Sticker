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

    @Test fun validStaticWebpPassesWhenTransparentAndWithinLimit() {
        assertTrue(StickerExportRules.validateStatic(512, 512, 4096, StickerExportFormat.WEBP).valid)
    }

    @Test fun invalidStaticDimensionsFail() {
        assertFalse(StickerExportRules.validateStatic(256, 256, 4096, StickerExportFormat.PNG).valid)
    }

    @Test fun opaqueStaticStickerFails() {
        assertFalse(StickerExportRules.validateStatic(512, 512, 4096, StickerExportFormat.WEBP, hasTransparency = false).valid)
    }

    @Test fun oversizedStaticStickerFails() {
        assertFalse(StickerExportRules.validateStatic(512, 512, 600_000, StickerExportFormat.WEBP).valid)
    }

    @Test fun validWhatsAppStaticStickerPasses() {
        assertTrue(StickerExportRules.validateWhatsAppStatic(512, 512, 99_000, true).valid)
    }

    @Test fun oversizedWhatsAppStickerFails() {
        assertFalse(StickerExportRules.validateWhatsAppStatic(512, 512, 110_000, true).valid)
    }

    @Test fun opaqueWhatsAppStickerFails() {
        assertFalse(StickerExportRules.validateWhatsAppStatic(512, 512, 90_000, false).valid)
    }


    @Test fun validWhatsAppAnimatedStickerPasses() {
        assertTrue(StickerExportRules.validateWhatsAppAnimated(512, 512, 450_000, true, 9_500, 20).valid)
    }

    @Test fun oversizedOrTooLongWhatsAppAnimationFails() {
        assertFalse(StickerExportRules.validateWhatsAppAnimated(512, 512, 510_000, true, 9_500, 20).valid)
        assertFalse(StickerExportRules.validateWhatsAppAnimated(512, 512, 450_000, true, 10_500, 20).valid)
    }

    @Test fun WhatsAppPackRequiresThreeToThirtyStickers() {
        assertFalse(StickerExportRules.validateWhatsAppPack(2).valid)
        assertTrue(StickerExportRules.validateWhatsAppPack(3).valid)
        assertTrue(StickerExportRules.validateWhatsAppPack(30).valid)
        assertFalse(StickerExportRules.validateWhatsAppPack(31).valid)
    }

    @Test fun validAnimatedWebmPasses() {
        assertTrue(StickerExportRules.validateAnimated(512, 512, 2500, 200_000, StickerExportFormat.WEBM, frameRate = 30).valid)
    }

    @Test fun validTgsRequiresSixtyFps() {
        assertTrue(StickerExportRules.validateAnimated(512, 512, 2500, 40_000, StickerExportFormat.TGS, frameRate = 60).valid)
        assertFalse(StickerExportRules.validateAnimated(512, 512, 2500, 40_000, StickerExportFormat.TGS, frameRate = 30).valid)
    }

    @Test fun gifIsNotAcceptedAsTelegramAnimatedSticker() {
        assertFalse(StickerExportRules.validateAnimated(512, 512, 1000, 8192, StickerExportFormat.GIF).valid)
    }

    @Test fun oversizedWebmFails() {
        assertFalse(StickerExportRules.validateAnimated(512, 512, 1000, 300_000, StickerExportFormat.WEBM).valid)
    }

    @Test fun wrongAnimatedDimensionsFail() {
        assertFalse(StickerExportRules.validateAnimated(256, 256, 1000, 8192, StickerExportFormat.WEBM).valid)
    }
}
