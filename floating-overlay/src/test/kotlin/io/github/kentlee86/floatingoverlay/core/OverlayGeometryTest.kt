package io.github.kentlee86.floatingoverlay.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayGeometryTest {
    private val phone = OverlayBounds(width = 1080, height = 2400, insetTop = 90, insetBottom = 120)
    private val landCutout = OverlayBounds(width = 2400, height = 1080, insetTop = 0, insetBottom = 63, insetLeft = 90, insetRight = 40)
    private val cfg = EdgeStashConfig(
        verticalMarginPx = 24,
        peekWidthPx = 72,
        handleWidthPx = 72,
        handleHeightPx = 168,
        contentInsetLeftPx = 30,
        contentInsetRightPx = 30,
        stashOverhangRatio = 0.35f,
        stashMinOverhangPx = 48,
        stashFlingVelocityPxPerSec = 2700f,
        stashFlingEdgeBandPx = 96,
        unstashDragDistancePx = 72,
        unstashFlingVelocityPxPerSec = 1350f,
    )

    @Test
    fun bucketFormatsWidthAndOrientation() {
        assertEquals("compact-port", OverlayGeometry.bucket(411, false))
        assertEquals("compact-land", OverlayGeometry.bucket(411, true))
        assertEquals("large-port", OverlayGeometry.bucket(600, false))
        assertEquals("large_land", OverlayGeometry.bucket(800, true, separator = "_"))
    }

    @Test
    fun freeFractionRoundTripsAndHandlesTinyBounds() {
        for (x in listOf(0, 120, 420, 780)) {
            val f = OverlayGeometry.fracFromX(x, phone, windowWidth = 300)
            assertEquals(x, OverlayGeometry.xFromFrac(f, phone, windowWidth = 300))
        }
        val tiny = OverlayBounds(width = 200, height = 200)
        assertEquals(0, OverlayGeometry.clampFreeX(50, tiny, windowWidth = 300))
        assertEquals(0f, OverlayGeometry.fracFromX(50, tiny, windowWidth = 300))
        assertEquals(24, OverlayGeometry.clampY(500, tiny, windowHeight = 250, verticalMarginPx = 24))
        assertEquals(0f, OverlayGeometry.fracFromY(10, tiny, windowHeight = 250, verticalMarginPx = 24))
    }

    @Test
    fun peekStashedXCompensatesForTransparentInsetsAndDynamicWidth() {
        // Window widths 220 and 520 (visual widths 160 and 460) must both show exactly 72px visual content.
        for (windowW in listOf(220, 520)) {
            val leftX = OverlayGeometry.stashedX(OverlayEdge.LEFT, phone, windowW, StashStyle.PEEK, cfg)
            val visualRightVisible = leftX + windowW - cfg.contentInsetRightPx
            assertEquals("left visible for w=$windowW", 72, visualRightVisible)

            val rightX = OverlayGeometry.stashedX(OverlayEdge.RIGHT, phone, windowW, StashStyle.PEEK, cfg)
            val visualLeftVisible = rightX + cfg.contentInsetLeftPx
            assertEquals("right visible for w=$windowW", phone.safeRight - 72, visualLeftVisible)
        }
    }

    @Test
    fun peekStashedXRespectsCutoutInsets() {
        val leftX = OverlayGeometry.stashedX(OverlayEdge.LEFT, landCutout, 260, StashStyle.PEEK, cfg)
        assertEquals(landCutout.safeLeft + 72, leftX + 260 - cfg.contentInsetRightPx)

        val rightX = OverlayGeometry.stashedX(OverlayEdge.RIGHT, landCutout, 260, StashStyle.PEEK, cfg)
        assertEquals(landCutout.safeRight - 72, rightX + cfg.contentInsetLeftPx)
    }

    @Test
    fun peekWidthCapsAtHalfVisualWidthForNarrowOverlay() {
        val noInsetCfg = cfg.copy(contentInsetLeftPx = 0, contentInsetRightPx = 0, peekWidthPx = 80)
        assertEquals(45, OverlayGeometry.effectivePeekWidth(windowWidth = 90, config = noInsetCfg))
        assertEquals(1, OverlayGeometry.effectivePeekWidth(windowWidth = 1, config = noInsetCfg))
    }

    @Test
    fun handleStashedXAlignsFlushWithSafeEdge() {
        assertEquals(90, OverlayGeometry.stashedX(OverlayEdge.LEFT, landCutout, 72, StashStyle.HANDLE, cfg))
        assertEquals(2400 - 40 - 72, OverlayGeometry.stashedX(OverlayEdge.RIGHT, landCutout, 72, StashStyle.HANDLE, cfg))
    }

    @Test
    fun dragReleaseStashesOnOverhangOrEdgeFling() {
        val w = 300 // visualW = 240, 35% threshold = 84
        // Below threshold, slow release -> stays unstashed.
        val stay = OverlayGeometry.resolveDragRelease(-50, 500, 0f, phone, w, 120, allowStash = true, config = cfg)
        assertNull(stay.stashedEdge)
        assertEquals(0f, stay.xFrac)

        // At/above overhang threshold on left -> stashes LEFT.
        val stashL = OverlayGeometry.resolveDragRelease(-84, 500, 0f, phone, w, 120, allowStash = true, config = cfg)
        assertEquals(OverlayEdge.LEFT, stashL.stashedEdge)

        // Right overhang -> stashes RIGHT.
        val stashR = OverlayGeometry.resolveDragRelease(780 + 90, 500, 0f, phone, w, 120, allowStash = true, config = cfg)
        assertEquals(OverlayEdge.RIGHT, stashR.stashedEdge)

        // Fast fling near right edge even without overhang -> stashes RIGHT.
        val flingR = OverlayGeometry.resolveDragRelease(720, 500, 3000f, phone, w, 120, allowStash = true, config = cfg)
        assertEquals(OverlayEdge.RIGHT, flingR.stashedEdge)

        // Fast fling in middle of screen -> does NOT stash.
        val flingMid = OverlayGeometry.resolveDragRelease(400, 500, 3500f, phone, w, 120, allowStash = true, config = cfg)
        assertNull(flingMid.stashedEdge)

        // Disallowed stash clamps back onto screen even past threshold.
        val blocked = OverlayGeometry.resolveDragRelease(-180, 500, -4000f, phone, w, 120, allowStash = false, config = cfg)
        assertNull(blocked.stashedEdge)
        assertEquals(0f, blocked.xFrac)
    }

    @Test
    fun stashedDragReleaseHandlesVerticalSlideAndInwardPull() {
        val stayVertical = OverlayGeometry.resolveStashedDragRelease(
            edge = OverlayEdge.RIGHT,
            dragDx = -10f,
            currentX = 978,
            currentY = 1200,
            vxPxPerSec = 0f,
            bounds = phone,
            windowWidth = 260,
            windowHeight = 120,
            config = cfg,
        )
        assertEquals(OverlayEdge.RIGHT, stayVertical.stashedEdge)
        assertTrue(stayVertical.yFrac > 0.4f)

        val pulledLeft = OverlayGeometry.resolveStashedDragRelease(
            edge = OverlayEdge.LEFT,
            dragDx = 80f,
            currentX = 200,
            currentY = 800,
            vxPxPerSec = 0f,
            bounds = phone,
            windowWidth = 260,
            windowHeight = 120,
            config = cfg,
        )
        assertNull(pulledLeft.stashedEdge)
        assertEquals(200, OverlayGeometry.xFromFrac(pulledLeft.xFrac, phone, 260))

        val flungRight = OverlayGeometry.resolveStashedDragRelease(
            edge = OverlayEdge.RIGHT,
            dragDx = -20f,
            currentX = 950,
            currentY = 800,
            vxPxPerSec = -2000f,
            bounds = phone,
            windowWidth = 260,
            windowHeight = 120,
            config = cfg,
        )
        assertNull(flungRight.stashedEdge)
        assertEquals(1f, flungRight.xFrac)
    }

    @Test
    fun visibleLocalRectExcludesOnlyOnScreenSliceAndCapsHeight() {
        // Right peek: window [978, 1238) on width 1080 -> visible local [0, 102)
        val rightRect = OverlayGeometry.visibleLocalRect(978, 500, 260, 120, phone)
        assertEquals(LocalRect(0, 0, 102, 120), rightRect)

        // Left peek: window [-158, 102) -> visible local [158, 260)
        val leftRect = OverlayGeometry.visibleLocalRect(-158, 500, 260, 120, phone)
        assertEquals(LocalRect(158, 0, 260, 120), leftRect)

        // Completely off-screen -> null
        assertNull(OverlayGeometry.visibleLocalRect(1200, 500, 260, 120, phone))

        // Height cap applied centered vertically
        val capped = OverlayGeometry.visibleLocalRect(100, 200, 80, 1000, phone, maxExclusionHeightPx = 400)
        assertEquals(LocalRect(0, 300, 80, 700), capped)
    }

    @Test
    fun unstashStateAndEnumParsing() {
        assertEquals(OverlayState(0f, 0.4f, null), OverlayGeometry.unstashState(OverlayState(0.5f, 0.4f, OverlayEdge.LEFT)))
        assertEquals(OverlayState(1f, 0.4f, null), OverlayGeometry.unstashState(OverlayState(0.5f, 0.4f, OverlayEdge.RIGHT)))
        assertEquals(StashStyle.PEEK, StashStyle.fromStorageValue(null))
        assertEquals(StashStyle.PEEK, StashStyle.fromStorageValue("unknown"))
        assertEquals(StashStyle.HANDLE, StashStyle.fromStorageValue("handle"))
        assertEquals(OverlayEdge.LEFT, OverlayEdge.fromStorageValue("left"))
        assertNull(OverlayEdge.fromStorageValue("middle"))
    }
}
