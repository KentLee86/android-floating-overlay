package io.github.kentlee86.floatingoverlay.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Pure Kotlin positioning and edge-stash geometry. Safe for JVM unit testing without Android SDK. */
object OverlayGeometry {
    /** Canonical screen-shape bucket key (e.g. `compact-port`, `large-land`). */
    fun bucket(smallestWidthDp: Int, landscape: Boolean, separator: String = "-"): String =
        (if (smallestWidthDp >= 600) "large" else "compact") + separator + (if (landscape) "land" else "port")

    /** Allowed top coordinate range for the overlay window within [bounds]. */
    fun yRange(bounds: OverlayBounds, windowHeight: Int, verticalMarginPx: Int): IntRange {
        val lo = bounds.safeTop + verticalMarginPx
        val hi = bounds.safeBottom - windowHeight - verticalMarginPx
        return lo..max(lo, hi)
    }

    /** Allowed left coordinate range when the overlay is resting freely on screen. */
    fun xRange(bounds: OverlayBounds, windowWidth: Int): IntRange =
        bounds.safeLeft..max(bounds.safeLeft, bounds.safeRight - windowWidth)

    fun clampY(y: Int, bounds: OverlayBounds, windowHeight: Int, verticalMarginPx: Int): Int {
        val range = yRange(bounds, windowHeight, verticalMarginPx)
        return y.coerceIn(range.first, range.last)
    }

    fun clampFreeX(x: Int, bounds: OverlayBounds, windowWidth: Int): Int {
        val range = xRange(bounds, windowWidth)
        return x.coerceIn(range.first, range.last)
    }

    fun yFromFrac(frac: Float, bounds: OverlayBounds, windowHeight: Int, verticalMarginPx: Int): Int {
        val range = yRange(bounds, windowHeight, verticalMarginPx)
        return range.first + ((range.last - range.first) * frac.coerceIn(0f, 1f)).roundToInt()
    }

    fun fracFromY(y: Int, bounds: OverlayBounds, windowHeight: Int, verticalMarginPx: Int): Float {
        val range = yRange(bounds, windowHeight, verticalMarginPx)
        if (range.last == range.first) return 0f
        return ((y.coerceIn(range.first, range.last) - range.first).toFloat() / (range.last - range.first))
            .coerceIn(0f, 1f)
    }

    fun xFromFrac(frac: Float, bounds: OverlayBounds, windowWidth: Int): Int {
        val range = xRange(bounds, windowWidth)
        return range.first + ((range.last - range.first) * frac.coerceIn(0f, 1f)).roundToInt()
    }

    fun fracFromX(x: Int, bounds: OverlayBounds, windowWidth: Int): Float {
        val range = xRange(bounds, windowWidth)
        if (range.last == range.first) return 0f
        return ((x.coerceIn(range.first, range.last) - range.first).toFloat() / (range.last - range.first))
            .coerceIn(0f, 1f)
    }

    /** Horizontal half of the screen containing [centerX]. Exact midpoint returns [OverlayEdge.RIGHT]. */
    fun sideOf(centerX: Int, bounds: OverlayBounds): OverlayEdge =
        if (centerX * 2 < bounds.width) OverlayEdge.LEFT else OverlayEdge.RIGHT

    fun isTap(dx: Float, dy: Float, slopPx: Int, heldMs: Long, longPressMs: Long): Boolean =
        abs(dx) <= slopPx && abs(dy) <= slopPx && heldMs < longPressMs

    /** Visual width of the host content excluding transparent shadow/glow padding. */
    fun visualWidth(windowWidth: Int, config: EdgeStashConfig): Int =
        max(1, windowWidth - config.contentInsetLeftPx.coerceAtLeast(0) - config.contentInsetRightPx.coerceAtLeast(0))

    /** Visible peeking sliver width in px for [StashStyle.PEEK]. */
    fun effectivePeekWidth(windowWidth: Int, config: EdgeStashConfig): Int {
        val visualW = visualWidth(windowWidth, config)
        return min(max(1, config.peekWidthPx), max(1, visualW / 2))
    }

    /**
     * Window `left` coordinate when stashed on [edge].
     *
     * For [StashStyle.PEEK], compensates for transparent left/right insets so the exact visible
     * sliver width stays inside the safe area even as overlay width changes.
     * For [StashStyle.HANDLE], aligns the handle window flush with the safe edge.
     */
    fun stashedX(
        edge: OverlayEdge,
        bounds: OverlayBounds,
        windowWidth: Int,
        style: StashStyle,
        config: EdgeStashConfig,
    ): Int {
        if (style == StashStyle.HANDLE) {
            return when (edge) {
                OverlayEdge.LEFT -> bounds.safeLeft
                OverlayEdge.RIGHT -> bounds.safeRight - windowWidth
            }
        }
        val peek = effectivePeekWidth(windowWidth, config)
        val insetLeft = config.contentInsetLeftPx.coerceAtLeast(0)
        val insetRight = config.contentInsetRightPx.coerceAtLeast(0)
        return when (edge) {
            OverlayEdge.LEFT -> bounds.safeLeft + peek - (windowWidth - insetRight)
            OverlayEdge.RIGHT -> bounds.safeRight - peek - insetLeft
        }
    }

    /** Resolved window `left` coordinate for [state]. */
    fun resolveX(
        state: OverlayState,
        bounds: OverlayBounds,
        windowWidth: Int,
        style: StashStyle,
        config: EdgeStashConfig,
    ): Int {
        val edge = state.stashedEdge
        return if (edge != null) {
            stashedX(edge, bounds, windowWidth, style, config)
        } else {
            xFromFrac(state.xFrac, bounds, windowWidth)
        }
    }

    /** Resolved window `top` coordinate for [state]. */
    fun resolveY(
        state: OverlayState,
        bounds: OverlayBounds,
        windowHeight: Int,
        config: EdgeStashConfig,
    ): Int = yFromFrac(state.yFrac, bounds, windowHeight, config.verticalMarginPx)

    /**
     * Allowed horizontal range during an active drag gesture. When [allowStash] is true,
     * the overlay may slide past either edge up to its [StashStyle.PEEK] position.
     */
    fun dragXRange(
        bounds: OverlayBounds,
        windowWidth: Int,
        allowStash: Boolean,
        config: EdgeStashConfig,
    ): IntRange {
        if (!allowStash) return xRange(bounds, windowWidth)
        val lo = stashedX(OverlayEdge.LEFT, bounds, windowWidth, StashStyle.PEEK, config)
        val hi = stashedX(OverlayEdge.RIGHT, bounds, windowWidth, StashStyle.PEEK, config)
        return lo..max(lo, hi)
    }

    fun clampDragX(
        x: Int,
        bounds: OverlayBounds,
        windowWidth: Int,
        allowStash: Boolean,
        config: EdgeStashConfig,
    ): Int {
        val range = dragXRange(bounds, windowWidth, allowStash, config)
        return x.coerceIn(range.first, range.last)
    }

    /** Resolves where an unstashed drag ends: either stashed at an edge or resting freely on screen. */
    fun resolveDragRelease(
        x: Int,
        y: Int,
        vxPxPerSec: Float,
        bounds: OverlayBounds,
        windowWidth: Int,
        windowHeight: Int,
        allowStash: Boolean,
        config: EdgeStashConfig,
    ): OverlayState {
        val yFrac = fracFromY(y, bounds, windowHeight, config.verticalMarginPx)
        val freeRange = xRange(bounds, windowWidth)
        if (!allowStash) {
            return OverlayState(fracFromX(x, bounds, windowWidth), yFrac, stashedEdge = null)
        }
        val leftOverhang = (freeRange.first - x).coerceAtLeast(0)
        val rightOverhang = (x - freeRange.last).coerceAtLeast(0)
        val visualW = visualWidth(windowWidth, config)
        val threshold = max(config.stashMinOverhangPx, (visualW * config.stashOverhangRatio).roundToInt())

        val flingLeft = vxPxPerSec <= -config.stashFlingVelocityPxPerSec &&
            (leftOverhang > 0 || x <= freeRange.first + config.stashFlingEdgeBandPx)
        val flingRight = vxPxPerSec >= config.stashFlingVelocityPxPerSec &&
            (rightOverhang > 0 || x >= freeRange.last - config.stashFlingEdgeBandPx)

        val stashEdge = when {
            flingLeft && !flingRight -> OverlayEdge.LEFT
            flingRight && !flingLeft -> OverlayEdge.RIGHT
            leftOverhang >= threshold && leftOverhang >= rightOverhang -> OverlayEdge.LEFT
            rightOverhang >= threshold -> OverlayEdge.RIGHT
            else -> null
        }

        return if (stashEdge != null) {
            val restXFrac = if (stashEdge == OverlayEdge.LEFT) 0f else 1f
            OverlayState(restXFrac, yFrac, stashedEdge = stashEdge)
        } else {
            OverlayState(fracFromX(x, bounds, windowWidth), yFrac, stashedEdge = null)
        }
    }

    /** Resolves releasing a drag that started while stashed on [edge]. */
    fun resolveStashedDragRelease(
        edge: OverlayEdge,
        dragDx: Float,
        currentX: Int,
        currentY: Int,
        vxPxPerSec: Float,
        bounds: OverlayBounds,
        windowWidth: Int,
        windowHeight: Int,
        config: EdgeStashConfig,
    ): OverlayState {
        val yFrac = fracFromY(currentY, bounds, windowHeight, config.verticalMarginPx)
        val inwardDrag = if (edge == OverlayEdge.LEFT) dragDx else -dragDx
        val inwardVelocity = if (edge == OverlayEdge.LEFT) vxPxPerSec else -vxPxPerSec
        val shouldUnstash = inwardDrag >= config.unstashDragDistancePx ||
            inwardVelocity >= config.unstashFlingVelocityPxPerSec
        return if (shouldUnstash) {
            val clamped = clampFreeX(currentX, bounds, windowWidth)
            OverlayState(fracFromX(clamped, bounds, windowWidth), yFrac, stashedEdge = null)
        } else {
            val restXFrac = if (edge == OverlayEdge.LEFT) 0f else 1f
            OverlayState(restXFrac, yFrac, stashedEdge = edge)
        }
    }

    /** Returns an unstashed state on the matching side of the screen, keeping vertical fraction. */
    fun unstashState(current: OverlayState): OverlayState {
        val edge = current.stashedEdge ?: return current
        val restXFrac = if (edge == OverlayEdge.LEFT) 0f else 1f
        return current.copy(xFrac = restXFrac, stashedEdge = null)
    }

    /**
     * Computes the view-local rectangle visible on screen (clamped to `[0, width] x [0, height]`)
     * for `View.setSystemGestureExclusionRects`. Caps vertical height to [maxExclusionHeightPx]
     * when positive to respect Android's per-edge gesture exclusion limit.
     */
    fun visibleLocalRect(
        windowX: Int,
        windowY: Int,
        windowWidth: Int,
        windowHeight: Int,
        bounds: OverlayBounds,
        maxExclusionHeightPx: Int = 0,
    ): LocalRect? {
        val screenLeft = max(0, windowX)
        val screenTop = max(0, windowY)
        val screenRight = min(bounds.width, windowX + windowWidth)
        val screenBottom = min(bounds.height, windowY + windowHeight)
        if (screenRight <= screenLeft || screenBottom <= screenTop) return null

        var localLeft = screenLeft - windowX
        var localTop = screenTop - windowY
        val localRight = screenRight - windowX
        var localBottom = screenBottom - windowY
        if (maxExclusionHeightPx > 0 && localBottom - localTop > maxExclusionHeightPx) {
            val mid = (localTop + localBottom) / 2
            localTop = mid - maxExclusionHeightPx / 2
            localBottom = localTop + maxExclusionHeightPx
        }
        return LocalRect(localLeft, localTop, localRight, localBottom)
    }
}
