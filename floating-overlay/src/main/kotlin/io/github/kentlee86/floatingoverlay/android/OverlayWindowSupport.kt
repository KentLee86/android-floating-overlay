package io.github.kentlee86.floatingoverlay.android

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import io.github.kentlee86.floatingoverlay.core.OverlayBounds
import io.github.kentlee86.floatingoverlay.core.OverlayGeometry

/** Android WindowManager helpers shared by floating overlay hosts. */
object OverlayWindowSupport {
    private const val MAX_EXCLUSION_HEIGHT_DP = 200f

    /** Reads display bounds excluding system bars, display cutouts, and mandatory home gestures. */
    fun readOverlayBounds(wm: WindowManager, context: Context): OverlayBounds {
        if (Build.VERSION.SDK_INT >= 30) {
            val metrics = wm.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or
                    WindowInsets.Type.displayCutout() or
                    WindowInsets.Type.mandatorySystemGestures(),
            )
            return OverlayBounds(
                width = metrics.bounds.width(),
                height = metrics.bounds.height(),
                insetTop = insets.top,
                insetBottom = insets.bottom,
                insetLeft = insets.left,
                insetRight = insets.right,
            )
        }
        @Suppress("DEPRECATION")
        val size = Point().also { wm.defaultDisplay.getRealSize(it) }
        val res = context.resources
        val statusBarId = res.getIdentifier("status_bar_height", "dimen", "android")
        val top = if (statusBarId > 0) res.getDimensionPixelSize(statusBarId) else 0
        return OverlayBounds(width = size.x, height = size.y, insetTop = top)
    }

    /**
     * Creates overlay [WindowManager.LayoutParams] supporting exact off-edge coordinates on API 26+.
     * Setting `fitInsetsTypes = 0` on API 30+ prevents system-bar clamping from interfering with stashing.
     */
    fun createOverlayLayoutParams(
        title: String,
        extraFlags: Int = 0,
    ): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                extraFlags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            this.title = title
            gravity = Gravity.TOP or Gravity.LEFT
            windowAnimations = 0
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= 30) {
                fitInsetsTypes = 0
            }
            if (Build.VERSION.SDK_INT >= 34) {
                setCanPlayMoveAnimation(false)
            }
        }
    }

    /** Excludes only the visible on-screen portion of [view] from Android's back gesture. */
    fun applyVisibleGestureExclusion(
        view: View,
        windowX: Int,
        windowY: Int,
        bounds: OverlayBounds,
    ) {
        if (Build.VERSION.SDK_INT < 29) return
        val maxHeightPx = (MAX_EXCLUSION_HEIGHT_DP * view.resources.displayMetrics.density).toInt()
        val rect = OverlayGeometry.visibleLocalRect(
            windowX = windowX,
            windowY = windowY,
            windowWidth = view.width,
            windowHeight = view.height,
            bounds = bounds,
            maxExclusionHeightPx = maxHeightPx,
        )
        view.systemGestureExclusionRects = if (rect != null) {
            listOf(Rect(rect.left, rect.top, rect.right, rect.bottom))
        } else {
            emptyList()
        }
    }
}
