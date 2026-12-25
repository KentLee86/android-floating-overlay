package io.github.kentlee86.floatingoverlay.android

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import io.github.kentlee86.floatingoverlay.core.EdgeStashConfig
import io.github.kentlee86.floatingoverlay.core.OverlayBounds
import io.github.kentlee86.floatingoverlay.core.OverlayEdge
import io.github.kentlee86.floatingoverlay.core.OverlayGeometry
import io.github.kentlee86.floatingoverlay.core.OverlayState
import io.github.kentlee86.floatingoverlay.core.StashStyle
import kotlin.math.abs

/**
 * Full touch handler combining free drag, edge-stash overhang/fling, stashed vertical slide,
 * stashed tap-to-unstash, and stashed horizontal pull-to-unstash.
 */
class EdgeStashTouchController(
    context: Context,
    private val animator: EdgeStashAnimator,
    private val readBounds: () -> OverlayBounds,
    private val readConfig: () -> EdgeStashConfig,
    private val readState: () -> OverlayState,
    private val readStashStyle: () -> StashStyle,
    private val canStash: () -> Boolean,
    private val getWindowX: () -> Int,
    private val getWindowY: () -> Int,
    private val getWindowWidth: () -> Int,
    private val getWindowHeight: () -> Int,
    private val setWindowPosition: (x: Int, y: Int) -> Unit,
    private val onStateChanged: (state: OverlayState) -> Unit,
    private val onTapUnstashed: () -> Unit,
    private val onVisualModeChanged: (edge: OverlayEdge?, style: StashStyle) -> Unit = { _, _ -> },
    private val onTouchingChanged: (touching: Boolean) -> Unit = {},
) : View.OnTouchListener {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()

    private var velocityTracker: VelocityTracker? = null
    private var origDownX = 0f
    private var origDownY = 0f
    private var anchorX = 0f
    private var downAt = 0L
    private var startLeft = 0
    private var startTop = 0
    private var startedStashedEdge: OverlayEdge? = null
    private var pulledOutFromHandle = false
    var isDragging = false
        private set

    fun cancelActiveDrag() {
        animator.cancel()
        velocityTracker?.recycle()
        velocityTracker = null
        isDragging = false
        startedStashedEdge = null
        pulledOutFromHandle = false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(v: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                animator.cancel()
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().also { it.addMovement(event) }
                origDownX = event.rawX
                origDownY = event.rawY
                anchorX = event.rawX
                downAt = SystemClock.uptimeMillis()
                startLeft = getWindowX()
                startTop = getWindowY()
                startedStashedEdge = readState().stashedEdge
                pulledOutFromHandle = false
                isDragging = false
                onTouchingChanged(true)
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val totalDx = event.rawX - origDownX
                val totalDy = event.rawY - origDownY
                if (!isDragging && (abs(totalDx) > slop || abs(totalDy) > slop)) {
                    isDragging = true
                }
                if (isDragging) moveTo(event)
            }

            MotionEvent.ACTION_UP -> {
                velocityTracker?.addMovement(event)
                velocityTracker?.computeCurrentVelocity(1000)
                val vx = velocityTracker?.xVelocity ?: 0f
                val totalDx = event.rawX - origDownX
                val totalDy = event.rawY - origDownY
                if (isDragging) moveTo(event)
                val heldMs = SystemClock.uptimeMillis() - downAt
                val wasTap = !isDragging && OverlayGeometry.isTap(totalDx, totalDy, slop, heldMs, longPressTimeout)
                val wasDragging = isDragging
                val wasStashed = startedStashedEdge
                cleanupGesture()
                finishGesture(v, wasTap, wasDragging, wasStashed, totalDx, vx)
            }

            MotionEvent.ACTION_CANCEL -> {
                velocityTracker?.computeCurrentVelocity(1000)
                val vx = velocityTracker?.xVelocity ?: 0f
                val totalDx = event.rawX - origDownX
                val wasDragging = isDragging
                val wasStashed = startedStashedEdge
                cleanupGesture()
                if (wasDragging) {
                    finishGesture(v, wasTap = false, wasDragging = true, wasStashed, totalDx, vx)
                } else {
                    onTouchingChanged(false)
                }
            }
        }
        return true
    }

    private fun moveTo(event: MotionEvent) {
        val bounds = readBounds()
        val config = readConfig()
        val style = readStashStyle()
        val edge = startedStashedEdge

        if (edge != null) {
            val totalDx = event.rawX - origDownX
            val totalDy = event.rawY - origDownY
            val inwardDrag = if (edge == OverlayEdge.LEFT) totalDx else -totalDx
            if (style == StashStyle.HANDLE && !pulledOutFromHandle && inwardDrag > slop) {
                // Swap back to full content view before pulling inward across the screen.
                pulledOutFromHandle = true
                onVisualModeChanged(null, style)
                startLeft = OverlayGeometry.stashedX(edge, bounds, getWindowWidth(), StashStyle.PEEK, config)
                anchorX = event.rawX
            }
            val nextY = OverlayGeometry.clampY(startTop + totalDy.toInt(), bounds, getWindowHeight(), config.verticalMarginPx)
            val nextX = if (style == StashStyle.HANDLE && !pulledOutFromHandle) {
                OverlayGeometry.stashedX(edge, bounds, getWindowWidth(), StashStyle.HANDLE, config)
            } else {
                OverlayGeometry.clampDragX(
                    x = startLeft + (event.rawX - anchorX).toInt(),
                    bounds = bounds,
                    windowWidth = getWindowWidth(),
                    allowStash = true,
                    config = config,
                )
            }
            setWindowPosition(nextX, nextY)
        } else {
            val dx = event.rawX - origDownX
            val dy = event.rawY - origDownY
            val nextX = OverlayGeometry.clampDragX(
                x = startLeft + dx.toInt(),
                bounds = bounds,
                windowWidth = getWindowWidth(),
                allowStash = canStash(),
                config = config,
            )
            val nextY = OverlayGeometry.clampY(startTop + dy.toInt(), bounds, getWindowHeight(), config.verticalMarginPx)
            setWindowPosition(nextX, nextY)
        }
    }

    private fun cleanupGesture() {
        isDragging = false
        startedStashedEdge = null
        pulledOutFromHandle = false
        velocityTracker?.recycle()
        velocityTracker = null
    }

    private fun finishGesture(
        view: View,
        wasTap: Boolean,
        wasDragging: Boolean,
        wasStashedEdge: OverlayEdge?,
        totalDx: Float,
        vxPxPerSec: Float,
    ) {
        val bounds = readBounds()
        val config = readConfig()
        val style = readStashStyle()
        val currentState = readState()

        if (wasTap) {
            onTouchingChanged(false)
            view.performClick()
            if (wasStashedEdge != null) {
                val unstashed = OverlayGeometry.unstashState(currentState)
                val fromX = getWindowX()
                val fromY = getWindowY()
                onStateChanged(unstashed)
                onVisualModeChanged(null, style)
                val toX = OverlayGeometry.resolveX(unstashed, bounds, getWindowWidth(), style, config)
                val toY = OverlayGeometry.resolveY(unstashed, bounds, getWindowHeight(), config)
                animator.animateTo(fromX, fromY, toX, toY, setWindowPosition) {
                    setWindowPosition(toX, toY)
                }
            } else {
                onTapUnstashed()
            }
            return
        }

        if (!wasDragging) {
            onTouchingChanged(false)
            return
        }

        val currentX = getWindowX()
        val currentY = getWindowY()
        val nextState = if (wasStashedEdge != null) {
            OverlayGeometry.resolveStashedDragRelease(
                edge = wasStashedEdge,
                dragDx = totalDx,
                currentX = currentX,
                currentY = currentY,
                vxPxPerSec = vxPxPerSec,
                bounds = bounds,
                windowWidth = getWindowWidth(),
                windowHeight = getWindowHeight(),
                config = config,
            )
        } else {
            OverlayGeometry.resolveDragRelease(
                x = currentX,
                y = currentY,
                vxPxPerSec = vxPxPerSec,
                bounds = bounds,
                windowWidth = getWindowWidth(),
                windowHeight = getWindowHeight(),
                allowStash = canStash(),
                config = config,
            )
        }

        onStateChanged(nextState)
        val nextEdge = nextState.stashedEdge
        if (nextEdge != null && style == StashStyle.HANDLE) {
            val animTargetX = OverlayGeometry.stashedX(nextEdge, bounds, getWindowWidth(), StashStyle.PEEK, config)
            val animTargetY = OverlayGeometry.resolveY(nextState, bounds, getWindowHeight(), config)
            animator.animateTo(currentX, currentY, animTargetX, animTargetY, setWindowPosition) {
                onVisualModeChanged(nextEdge, style)
                val handleX = OverlayGeometry.stashedX(nextEdge, bounds, getWindowWidth(), StashStyle.HANDLE, config)
                val handleY = OverlayGeometry.resolveY(nextState, bounds, getWindowHeight(), config)
                setWindowPosition(handleX, handleY)
                onTouchingChanged(false)
            }
        } else {
            onVisualModeChanged(nextEdge, style)
            val toX = OverlayGeometry.resolveX(nextState, bounds, getWindowWidth(), style, config)
            val toY = OverlayGeometry.resolveY(nextState, bounds, getWindowHeight(), config)
            animator.animateTo(currentX, currentY, toX, toY, setWindowPosition) {
                setWindowPosition(toX, toY)
                onTouchingChanged(false)
            }
        }
    }
}
