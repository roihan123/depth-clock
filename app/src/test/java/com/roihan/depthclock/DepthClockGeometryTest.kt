package com.roihan.depthclock

import com.roihan.depthclock.data.ImageStorage
import com.roihan.depthclock.model.ClockEffect
import com.roihan.depthclock.model.ClockLayout
import com.roihan.depthclock.model.ClockSettings
import com.roihan.depthclock.model.ClockStyle
import com.roihan.depthclock.model.DisplayMode
import com.roihan.depthclock.render.DepthClockGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
            DepthClockGeometry.formatTimeLines(0, 5, is24Hour = true, layout = ClockLayout.INLINE)
        )
        assertEquals(
            listOf("12:05"),
            DepthClockGeometry.formatTimeLines(0, 5, is24Hour = false, layout = ClockLayout.INLINE)
        )
        assertEquals(
            listOf("9:41"),
            DepthClockGeometry.formatTimeLines(21, 41, is24Hour = false, layout = ClockLayout.INLINE)
        )
        assertEquals(
            listOf("21:41"),
            DepthClockGeometry.formatTimeLines(21, 41, is24Hour = true, layout = ClockLayout.INLINE)
        )
    }

    @Test
    fun stackedTimeFormattingZeroPadsBothRows() {
        assertEquals(
            listOf("09", "07"),
            DepthClockGeometry.formatTimeLines(9, 7, is24Hour = false, layout = ClockLayout.STACKED)
        )
        assertEquals(
            listOf("12", "00"),
            DepthClockGeometry.formatTimeLines(0, 0, is24Hour = false, layout = ClockLayout.STACKED)
        )
        assertEquals(
            listOf("00", "00"),
            DepthClockGeometry.formatTimeLines(0, 0, is24Hour = true, layout = ClockLayout.STACKED)
        )
    }

    @Test
    fun settingsNormalizationClampsStretchAndOffsets() {
        val clamped = ClockSettings(
            sizeFactor = 2.5f,
            scaleY = 5.0f,
            scaleX = 0.1f,
            letterSpacing = 1.0f,
            yPosition = -0.4f,
            xOffset = 0.9f,
            tiltDegrees = -45f,
            intensity = 0.01f,
            strokeStrength = 3.0f,
            shadowDepth = -1.0f
        ).normalized()

        assertEquals(ClockSettings.MAX_SIZE, clamped.sizeFactor, 0.0001f)
        assertEquals(ClockSettings.MAX_SCALE_Y, clamped.scaleY, 0.0001f)
        assertEquals(ClockSettings.MIN_SCALE_X, clamped.scaleX, 0.0001f)
        assertEquals(ClockSettings.MAX_LETTER_SPACING, clamped.letterSpacing, 0.0001f)
        assertEquals(ClockSettings.MIN_Y_POSITION, clamped.yPosition, 0.0001f)
        assertEquals(ClockSettings.MAX_X_OFFSET, clamped.xOffset, 0.0001f)
        assertEquals(ClockSettings.MIN_TILT, clamped.tiltDegrees, 0.0001f)
        assertEquals(ClockSettings.MIN_INTENSITY, clamped.intensity, 0.0001f)
        assertEquals(ClockSettings.MAX_STROKE, clamped.strokeStrength, 0.0001f)
        assertEquals(ClockSettings.MIN_SHADOW, clamped.shadowDepth, 0.0001f)
        assertTrue(clamped.hasCustomShape)
    }

    @Test
    fun hexColorParsingAndFormattingRoundTrips() {
        val parsed = DepthClockGeometry.parseHexColorOrNull("#2563eb")
        assertEquals(0xFF2563EB.toInt(), parsed)
        assertEquals("#2563EB", DepthClockGeometry.formatHexColor(parsed!!))
        assertEquals(0xFF00FF88.toInt(), DepthClockGeometry.parseHexColorOrNull("00ff88"))
        assertNull(DepthClockGeometry.parseHexColorOrNull("#1234"))
        assertNull(DepthClockGeometry.parseHexColorOrNull("#ZZZZZZ"))
    }

    @Test
    fun displayModeControlsLockAndHomeVisibility() {
        assertTrue(DisplayMode.BOTH.shouldShowClock(isKeyguardLocked = true))
        assertTrue(DisplayMode.BOTH.shouldShowClock(isKeyguardLocked = false))
        assertTrue(DisplayMode.LOCK_ONLY.shouldShowClock(isKeyguardLocked = true))
        assertFalse(DisplayMode.LOCK_ONLY.shouldShowClock(isKeyguardLocked = false))
        assertFalse(DisplayMode.HOME_ONLY.shouldShowClock(isKeyguardLocked = true))
        assertTrue(DisplayMode.HOME_ONLY.shouldShowClock(isKeyguardLocked = false))
    }

    @Test
    fun enumLookupAndBackwardCompatLayoutFallbackWorkCleanly() {
        assertEquals(ClockStyle.MODERN, ClockStyle.fromId("unknown"))
        assertEquals(ClockLayout.STACKED, ClockLayout.fromId(null, ClockStyle.GEOMETRIC))
        assertEquals(ClockLayout.INLINE, ClockLayout.fromId(null, ClockStyle.MODERN))
        assertEquals(ClockEffect.LIQUID_GLASS, ClockEffect.fromId(null))
        assertTrue(ClockEffect.CRYSTAL_GLASS.isGlassEffect)
        assertTrue(ClockEffect.DUOTONE.usesSecondaryColor)
    }

    @Test
    fun inSampleSizeStaysPowerOfTwo() {
        assertEquals(1, ImageStorage.computeInSampleSize(1080, 2400, 2400))
        assertEquals(2, ImageStorage.computeInSampleSize(4000, 6000, 2400))
        assertEquals(4, ImageStorage.computeInSampleSize(9000, 12000, 2400))
    }
}
