package io.github.kentlee86.floatingoverlay.android

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import io.github.kentlee86.floatingoverlay.core.EdgeStashConfig
import io.github.kentlee86.floatingoverlay.core.OverlayEdge
import io.github.kentlee86.floatingoverlay.core.OverlayGeometry
import io.github.kentlee86.floatingoverlay.core.StashStyle
import kotlin.math.min

/**
 * Container view that wraps any host floating overlay and renders either:
 * - [StashStyle.PEEK]: keeps the host content visible with a subtle translucent badge and chevron
 *   drawn over the exact visible peeking sliver.
 * - [StashStyle.HANDLE]: hides the host content and shows a slim edge tab with an accent dot and chevron.
 */
class EdgeStashContainer(
    context: Context,
    val contentView: View,
    private var config: EdgeStashConfig,
) : FrameLayout(context) {
    var onConfigurationChangedCallback: (() -> Unit)? = null

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    var stashedEdge: OverlayEdge? = null
        private set
    var stashStyle: StashStyle = StashStyle.PEEK
        private set

    private var accentColor: Int = Color.parseColor("#4EA1FF")
    private var surfaceColor: Int = Color.parseColor("#E61E242B")
    private var borderColor: Int = Color.parseColor("#66FFFFFF")
    private var chevronColor: Int = Color.WHITE

    private val peekBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(145, 16, 20, 26)
        style = Paint.Style.FILL
    }
    private val peekBadgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val peekChevronPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val peekRect = RectF()
    private val chevronPath = Path()

    private val handleView = HandleTabView(context)

    init {
        clipChildren = false
        clipToPadding = false
        val contentLp = if (contentView.layoutParams != null) {
            LayoutParams(contentView.layoutParams.width, contentView.layoutParams.height)
        } else {
            LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        addView(contentView, contentLp)
        addView(
            handleView,
            LayoutParams(config.handleWidthPx.coerceAtLeast(1), config.handleHeightPx.coerceAtLeast(1)),
        )
        handleView.visibility = View.GONE
    }

    fun setConfig(next: EdgeStashConfig) {
        config = next
        val lp = handleView.layoutParams
        val w = next.handleWidthPx.coerceAtLeast(1)
        val h = next.handleHeightPx.coerceAtLeast(1)
        if (lp.width != w || lp.height != h) {
            lp.width = w
            lp.height = h
            handleView.layoutParams = lp
        }
        invalidate()
    }

    fun setHandleStyle(
        accentColor: Int,
        surfaceColor: Int = this.surfaceColor,
        borderColor: Int = this.borderColor,
        chevronColor: Int = this.chevronColor,
    ) {
        this.accentColor = accentColor
        this.surfaceColor = surfaceColor
        this.borderColor = borderColor
        this.chevronColor = chevronColor
        handleView.invalidate()
        invalidate()
    }

    /** Updates the rendered stash state. Returns true if view visibility or style changed. */
    fun setStashVisual(edge: OverlayEdge?, style: StashStyle): Boolean {
        val changed = edge != stashedEdge || style != stashStyle
        stashedEdge = edge
        stashStyle = style
        val showHandle = edge != null && style == StashStyle.HANDLE
        val targetContentVis = if (showHandle) View.GONE else View.VISIBLE
        val targetHandleVis = if (showHandle) View.VISIBLE else View.GONE
        if (contentView.visibility != targetContentVis) contentView.visibility = targetContentVis
        if (handleView.visibility != targetHandleVis) handleView.visibility = targetHandleVis
        if (changed) {
            requestLayout()
            invalidate()
        }
        handleView.invalidate()
        return changed
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        onConfigurationChangedCallback?.invoke()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val edge = stashedEdge ?: return
        if (stashStyle != StashStyle.PEEK) return

        val w = width
        val h = height
        if (w <= 0 || h <= 0) return

        val peek = OverlayGeometry.effectivePeekWidth(w, config)
        val insetLeft = config.contentInsetLeftPx.coerceAtLeast(0)
        val insetRight = config.contentInsetRightPx.coerceAtLeast(0)
        val stripLeft = when (edge) {
            OverlayEdge.LEFT -> (w - insetRight - peek).toFloat()
            OverlayEdge.RIGHT -> insetLeft.toFloat()
        }
        val stripRight = stripLeft + peek
        val cx = (stripLeft + stripRight) / 2f
        val cy = h / 2f

        val badgeW = min(dp(16f), peek - dp(4f)).coerceAtLeast(dp(10f))
        val badgeH = min(dp(26f), h - dp(4f)).coerceAtLeast(dp(16f))
        peekRect.set(cx - badgeW / 2f, cy - badgeH / 2f, cx + badgeW / 2f, cy + badgeH / 2f)
        val radius = badgeW / 2f
        canvas.drawRoundRect(peekRect, radius, radius, peekBadgePaint)
        canvas.drawRoundRect(peekRect, radius, radius, peekBadgeBorderPaint)

        val halfH = dp(4.5f)
        val halfW = dp(2.5f)
        chevronPath.reset()
        if (edge == OverlayEdge.RIGHT) {
            // Point inward (left: ‹)
            chevronPath.moveTo(cx + halfW, cy - halfH)
            chevronPath.lineTo(cx - halfW, cy)
            chevronPath.lineTo(cx + halfW, cy + halfH)
        } else {
            // Point inward (right: ›)
            chevronPath.moveTo(cx - halfW, cy - halfH)
            chevronPath.lineTo(cx + halfW, cy)
            chevronPath.lineTo(cx - halfW, cy + halfH)
        }
        canvas.drawPath(chevronPath, peekChevronPaint)
    }

    private inner class HandleTabView(ctx: Context) : View(ctx) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1f)
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val chevPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(2f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val tabPath = Path()
        private val rect = RectF()
        private val radii = FloatArray(8)
        private val cPath = Path()

        override fun onDraw(canvas: Canvas) {
            val edge = stashedEdge ?: return
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val corner = min(dp(12f), min(w, h) / 2f)
            val stroke = strokePaint.strokeWidth
            val half = stroke / 2f
            if (edge == OverlayEdge.LEFT) {
                // Flat on left edge, rounded on right.
                rect.set(-stroke, half, w - half, h - half)
                radii[0] = 0f; radii[1] = 0f
                radii[2] = corner; radii[3] = corner
                radii[4] = corner; radii[5] = corner
                radii[6] = 0f; radii[7] = 0f
            } else {
                // Rounded on left, flat on right edge.
                rect.set(half, half, w + stroke, h - half)
                radii[0] = corner; radii[1] = corner
                radii[2] = 0f; radii[3] = 0f
                radii[4] = 0f; radii[5] = 0f
                radii[6] = corner; radii[7] = corner
            }

            tabPath.reset()
            tabPath.addRoundRect(rect, radii, Path.Direction.CW)
            bgPaint.color = surfaceColor
            canvas.drawPath(tabPath, bgPaint)
            strokePaint.color = borderColor
            canvas.drawPath(tabPath, strokePaint)

            val cx = w / 2f
            val dotRadius = dp(3.5f)
            dotPaint.color = accentColor
            canvas.drawCircle(cx, h * 0.32f, dotRadius, dotPaint)

            chevPaint.color = chevronColor
            val cy = h * 0.68f
            val halfH = dp(4.5f)
            val halfW = dp(2.5f)
            cPath.reset()
            if (edge == OverlayEdge.RIGHT) {
                cPath.moveTo(cx + halfW, cy - halfH)
                cPath.lineTo(cx - halfW, cy)
                cPath.lineTo(cx + halfW, cy + halfH)
            } else {
                cPath.moveTo(cx - halfW, cy - halfH)
                cPath.lineTo(cx + halfW, cy)
                cPath.lineTo(cx - halfW, cy + halfH)
            }
            canvas.drawPath(cPath, chevPaint)
        }
    }
}
