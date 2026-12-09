package com.example.live_translation

import com.example.live_translation.ocr.OcrTextCleaner
import com.example.live_translation.ocr.PixelRect
import com.example.live_translation.ocr.RegionMath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OcrRegionTest {

    @Test
    fun fromDragNormalizesReversedDrag() {
        val rect = PixelRect.fromDrag(300f, 400f, 100f, 150f)
        assertEquals(PixelRect(100, 150, 300, 400), rect)
    }

    @Test
    fun scaleRectMapsOverlayToBitmapSpace() {
        val rect = PixelRect(100, 200, 300, 400)
        val mapped = RegionMath.scaleRect(rect, 1080, 2400, 2160, 4800)
        assertNotNull(mapped)
        assertEquals(PixelRect(200, 400, 600, 800), mapped)
    }

    @Test
    fun scaleRectClampsToTargetBounds() {
        val rect = PixelRect(-50, -50, 2000, 3000)
        val mapped = RegionMath.scaleRect(rect, 1080, 2400, 1080, 2400)
        assertNotNull(mapped)
        assertEquals(PixelRect(0, 0, 1080, 2400), mapped)
    }

    @Test
    fun scaleRectReturnsNullForInvalidSource() {
        assertNull(RegionMath.scaleRect(PixelRect(0, 0, 10, 10), 0, 2400, 1080, 2400))
        assertNull(RegionMath.scaleRect(PixelRect(0, 0, 10, 10), 1080, 2400, 0, 2400))
    }

    @Test
    fun meaningfulSelectionRejectsTaps() {
        assertFalse(RegionMath.isMeaningfulSelection(PixelRect(10, 10, 20, 20)))
        assertTrue(RegionMath.isMeaningfulSelection(PixelRect(10, 10, 200, 200)))
    }

    @Test
    fun sameRegionWithinTolerance() {
        assertTrue(RegionMath.isSameRegion(PixelRect(10, 10, 100, 100), PixelRect(12, 11, 102, 99)))
        assertFalse(RegionMath.isSameRegion(PixelRect(10, 10, 100, 100), PixelRect(50, 10, 100, 100)))
    }

    @Test
    fun cleanerRemovesSpacesBetweenJapaneseCharacters() {
        val cleaned = OcrTextCleaner.clean("こんにちは 世界 です")
        assertEquals("こんにちは世界です", cleaned)
    }

    @Test
    fun cleanerCollapsesWhitespaceAndTrimsLines() {
        val cleaned = OcrTextCleaner.clean("  テスト  です  \n\n\n  次の行  ")
        assertEquals("テストです\n次の行", cleaned)
    }

    @Test
    fun cleanerDetectsNoiseOnlyText() {
        assertTrue(OcrTextCleaner.isMostlyNoise("..."))
        assertTrue(OcrTextCleaner.isMostlyNoise(""))
        assertFalse(OcrTextCleaner.isMostlyNoise("こんにちは"))
    }
}
