package com.roihan.depthclock

import com.roihan.depthclock.data.ImageStorage
import com.roihan.depthclock.model.ClockEffect
import com.roihan.depthclock.model.ClockSettings
import com.roihan.depthclock.model.ClockStyle
import com.roihan.depthclock.render.DepthClockGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DepthClockGeometryTest {

    @Test
    fun centerCropExactAspectRatioFillsCanvasExactly() {
        val rect = DepthClockGeometry.computeCenterCropBounds(
            srcWidth = 1080f,
            srcHeight = 2400f,
            dstWidth = 1080f,
            dstHeight = 2400f
        )
        assertEquals(0f, rect.left, 0.01f)
        assertEquals(0f, rect.top, 0.01f)
        assertEquals(1080f, rect.right, 0.01f)
        assertEquals(2400f, rect.bottom, 0.01f)
    }

    @Test
    fun centerCropLandscapePreservesAspectRatioWithoutStretching() {
        val rect = DepthClockGeometry.computeCenterCropBounds(
            srcWidth = 4000f,
            srcHeight = 3000f,
            dstWidth = 1080f,
            dstHeight = 2400f
        )
        // Height matches canvas exactly, width overflows symmetrically
        assertEquals(0f, rect.top, 0.01f)
        assertEquals(2400f, rect.bottom, 0.01f)
        assertEquals(3200f, rect.width, 0.01f)
        assertEquals(-1060f, rect.left, 0.01f)
        assertEquals(2140f, rect.right, 0.01f)
        assertEquals(4000f / 3000f, rect.width / rect.height, 0.001f)
    }

    @Test
    fun centerCropUltraTallImageCropsVerticallySymmetrically() {
        val rect = DepthClockGeometry.computeCenterCropBounds(
            srcWidth = 1000f,
            srcHeight = 3000f,
            dstWidth = 1080f,
            dstHeight = 2400f
        )
        assertEquals(0f, rect.left, 0.01f)
        assertEquals(1080f, rect.right, 0.01f)
        assertEquals(3240f, rect.height, 0.01f)
        assertEquals(-420f, rect.top, 0.01f)
    }

    @Test
    fun timeFormattingRespects24HourAnd12HourModes() {
        assertEquals(
            listOf("00:05"),
            DepthClockGeometry.formatTimeLines(0, 5, is24Hour = true, style = ClockStyle.INLINE)
        )
        assertEquals(
            listOf("12:05"),
            DepthClockGeometry.formatTimeLines(0, 5, is24Hour = false, style = ClockStyle.INLINE)
        )
        assertEquals(
            listOf("9:41"),
            DepthClockGeometry.formatTimeLines(21, 41, is24Hour = false, style = ClockStyle.MINIMAL)
        )
        assertEquals(
            listOf("21:41"),
            DepthClockGeometry.formatTimeLines(21, 41, is24Hour = true, style = ClockStyle.TALL_MAGAZINE)
        )
    }

    @Test
    fun stackedTimeFormattingZeroPadsBothRows() {
        assertEquals(
            listOf("09", "07"),
            DepthClockGeometry.formatTimeLines(9, 7, is24Hour = false, style = ClockStyle.STACKED)
        )
        assertEquals(
            listOf("12", "00"),
            DepthClockGeometry.formatTimeLines(0, 0, is24Hour = false, style = ClockStyle.STACKED)
        )
        assertEquals(
            listOf("00", "00"),
            DepthClockGeometry.formatTimeLines(0, 0, is24Hour = true, style = ClockStyle.STACKED)
        )
    }

    @Test
    fun settingsNormalizationClampsOutOfRangeValues() {
        val clamped = ClockSettings(
            sizeFactor = 2.5f,
            yPosition = -0.4f,
            intensity = 0.01f
        ).normalized()

        assertEquals(ClockSettings.MAX_SIZE, clamped.sizeFactor, 0.0001f)
        assertEquals(ClockSettings.MIN_Y_POSITION, clamped.yPosition, 0.0001f)
        assertEquals(ClockSettings.MIN_INTENSITY, clamped.intensity, 0.0001f)
    }

    @Test
    fun enumLookupFallsBackCleanly() {
        assertEquals(ClockStyle.INLINE, ClockStyle.fromId("unknown"))
        assertEquals(ClockEffect.LIQUID_GLASS, ClockEffect.fromId(null))
        assertTrue(ClockEffect.LIQUID_GLASS.isGlassEffect)
        assertTrue(ClockEffect.GRADIENT_LIQUID.isGlassEffect)
    }

    @Test
    fun inSampleSizeStaysPowerOfTwo() {
        assertEquals(1, ImageStorage.computeInSampleSize(1080, 2400, 2400))
        assertEquals(2, ImageStorage.computeInSampleSize(4000, 6000, 2400))
        assertEquals(4, ImageStorage.computeInSampleSize(9000, 12000, 2400))
    }
}
