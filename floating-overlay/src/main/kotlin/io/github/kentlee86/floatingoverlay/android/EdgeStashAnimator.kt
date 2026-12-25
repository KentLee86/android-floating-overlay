package io.github.kentlee86.floatingoverlay.android

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.provider.Settings
import android.view.animation.DecelerateInterpolator

/** Cancellable slide animator that respects Android's animator duration scale. */
class EdgeStashAnimator(
    private val context: Context,
    private val durationMs: Long = 180L,
) {
    private var animator: ValueAnimator? = null
    private val interpolator = DecelerateInterpolator()

    fun cancel() {
        animator?.cancel()
        animator = null
    }

    fun animateTo(
        fromX: Int,
        fromY: Int,
        toX: Int,
        toY: Int,
        onUpdate: (x: Int, y: Int) -> Unit,
        onEnd: () -> Unit,
    ) {
        cancel()
        val scale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        if (scale == 0f || (fromX == toX && fromY == toY)) {
            onUpdate(toX, toY)
            onEnd()
            return
        }
        var cancelled = false
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = this@EdgeStashAnimator.interpolator
            addUpdateListener { anim ->
                val f = anim.animatedFraction
                onUpdate(
                    (fromX + (toX - fromX) * f).toInt(),
                    (fromY + (toY - fromY) * f).toInt(),
                )
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    animator = null
                    if (!cancelled) {
                        onUpdate(toX, toY)
                        onEnd()
                    }
                }
            })
            start()
        }
    }
}
