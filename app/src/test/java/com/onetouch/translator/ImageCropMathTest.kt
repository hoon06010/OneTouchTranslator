package com.onetouch.translator

import com.onetouch.translator.vision.ImageCropMath
import com.onetouch.translator.vision.NormalizedRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageCropMathTest {

    @Test
    fun normalizedRectClamp_enforcesBoundsAndMinimumSize() {
        val outOfBounds = NormalizedRect(left = -0.3f, top = -0.2f, right = 1.4f, bottom = 1.2f).clamp()
        assertEquals(0f, outOfBounds.left, 0.0001f)
        assertEquals(0f, outOfBounds.top, 0.0001f)
        assertEquals(1f, outOfBounds.right, 0.0001f)
        assertEquals(1f, outOfBounds.bottom, 0.0001f)

        val tiny = NormalizedRect(left = 0.5f, top = 0.5f, right = 0.51f, bottom = 0.51f).clamp(minFraction = 0.12f)
        assertTrue(tiny.width >= 0.119f)
        assertTrue(tiny.height >= 0.119f)
        assertTrue(tiny.right <= 1f)
        assertTrue(tiny.bottom <= 1f)
    }

    @Test
    fun mapNormalizedToPixels_mapsAccuratelyInsideImageBounds() {
        val rect = NormalizedRect(left = 0.25f, top = 0.1f, right = 0.75f, bottom = 0.6f)
        val bounds = ImageCropMath.mapNormalizedToPixels(rect, imageWidth = 2000, imageHeight = 1000)

        assertEquals(500, bounds.left)
        assertEquals(100, bounds.top)
        assertEquals(1000, bounds.width)
        assertEquals(500, bounds.height)
    }

    @Test
    fun calculateScaledDimensions_capsMode1To1024AndMode2To1536WithoutUpscaling() {
        // Landscape larger than 1024
        val (w1, h1) = ImageCropMath.calculateScaledDimensions(width = 4096, height = 2048, maxLongEdge = 1024)
        assertEquals(1024, w1)
        assertEquals(512, h1)

        // Portrait larger than 1536
        val (w2, h2) = ImageCropMath.calculateScaledDimensions(width = 2304, height = 3072, maxLongEdge = 1536)
        assertEquals(1152, w2)
        assertEquals(1536, h2)

        // Smaller image must never be upscaled
        val (w3, h3) = ImageCropMath.calculateScaledDimensions(width = 800, height = 600, maxLongEdge = 1024)
        assertEquals(800, w3)
        assertEquals(600, h3)
    }

    @Test
    fun calculateInSampleSize_returnsPowerOfTwoForLargePhotos() {
        assertEquals(1, ImageCropMath.calculateInSampleSize(rawWidth = 2000, rawHeight = 1500, targetMaxLongEdge = 3072))
        assertEquals(2, ImageCropMath.calculateInSampleSize(rawWidth = 8000, rawHeight = 6000, targetMaxLongEdge = 3072))
        assertEquals(4, ImageCropMath.calculateInSampleSize(rawWidth = 12800, rawHeight = 9600, targetMaxLongEdge = 3072))
    }
}
