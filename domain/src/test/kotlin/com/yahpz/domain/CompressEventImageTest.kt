package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompressEventImageTest {
    @Test
    fun rejectEmptyVideoAndOversized() {
        assertEquals(EVENT_MEDIA_BAD_TYPE, rejectOriginalFile("image/jpeg", 0))
        assertEquals(EVENT_MEDIA_BAD_TYPE, rejectOriginalFile("video/mp4", 1000))
        assertEquals(EVENT_MEDIA_BAD_TYPE, rejectOriginalFile("application/pdf", 1000))
        assertEquals(
            EVENT_MEDIA_ORIGINAL_TOO_LARGE,
            rejectOriginalFile("image/jpeg", EVENT_MEDIA_MAX_ORIGINAL_BYTES + 1),
        )
    }

    @Test
    fun allowCommonImageTypesUnderCap() {
        assertNull(rejectOriginalFile("image/jpeg", 1000))
        assertNull(rejectOriginalFile("image/png", 1000))
        assertNull(rejectOriginalFile("image/webp", 1000))
        assertNull(rejectOriginalFile("image/heic", 1000))
        assertNull(rejectOriginalFile("image/heif", 1000))
    }

    @Test
    fun aRawPhotoIsNamedByItsTypeOrItsFileName() {
        assertTrue(isRawPhotoFile("image/x-adobe-dng", "IMG_1.dng"))
        assertTrue(isRawPhotoFile("image/x-canon-cr2", null))
        assertTrue(isRawPhotoFile("application/octet-stream", "IMG_1.DNG"))
        assertFalse(isRawPhotoFile("image/jpeg", "IMG_1.dng"))
        assertFalse(isRawPhotoFile("image/heic", "IMG_1.heic"))
    }

    @Test
    fun aPhotoOfFiftyMegabytesIsAccepted() {
        assertNull(rejectOriginalFile("image/jpeg", 50L * 1024 * 1024))
    }

    @Test
    fun neverUpscale() {
        assertEquals(800 to 600, targetDimensions(800, 600))
    }

    @Test
    fun fitLongEdgeTo1600() {
        assertEquals(1600 to 1200, targetDimensions(3200, 2400))
        assertEquals(600 to 1600, targetDimensions(1200, 3200))
        assertEquals(1600, EVENT_MEDIA_MAX_LONG_EDGE)
    }

    @Test
    fun aHugePhotoIsShrunkWhileItIsRead() {
        assertEquals(1, decodeSampleSize(1600, 1200))
        assertEquals(1, decodeSampleSize(3000, 2000))
        assertEquals(2, decodeSampleSize(3200, 2400))
        assertEquals(4, decodeSampleSize(12_000, 9_000))
    }

    @Test
    fun nextJpegQualityStopsWhenSmallEnough() {
        assertNull(nextJpegQuality(500_000, 0))
    }

    @Test
    fun nextJpegQualityStepsThenNull() {
        assertEquals(0.6, nextJpegQuality(800_000, 0))
        assertEquals(0.5, nextJpegQuality(800_000, 1))
        assertNull(nextJpegQuality(800_000, 2))
    }

    @Test
    fun jpegQualityPercentMatchesAndroidCompressScale() {
        assertEquals(72, jpegQualityPercent(0.72))
        assertEquals(60, jpegQualityPercent(0.6))
        assertEquals(50, jpegQualityPercent(0.5))
    }

    @Test
    fun pickedTypeKeepsAReportedImageType() {
        assertEquals("image/png", resolvePickedMimeType("image/png", "x.heic"))
        assertEquals("image/heic", resolvePickedMimeType("IMAGE/HEIC", null))
    }

    @Test
    fun pickedTypeFallsBackToTheFileNameForEveryAcceptedPhotoFormat() {
        val expected = mapOf(
            "a.HEIC" to "image/heic",
            "a.heif" to "image/heif",
            "a.png" to "image/png",
            "a.jpg" to "image/jpeg",
            "a.jpeg" to "image/jpeg",
            "a.webp" to "image/webp",
            "a.gif" to "image/gif",
            "a.avif" to "image/avif",
        )
        for ((name, type) in expected) {
            assertEquals(name, type, resolvePickedMimeType("application/octet-stream", name))
            assertEquals(name, type, resolvePickedMimeType(null, name))
            assertEquals(EventMediaKind.IMAGE, eventMediaKind(resolvePickedMimeType(null, name)))
        }
    }

    @Test
    fun pickedTypeLeavesAnUnknownFileUnsupported() {
        assertEquals("application/octet-stream", resolvePickedMimeType("application/octet-stream", "notes.txt"))
        assertNull(resolvePickedMimeType(null, null))
        assertNull(eventMediaKind(resolvePickedMimeType(null, "notes.txt")))
    }
}
