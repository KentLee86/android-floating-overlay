package io.github.kentlee86.floatingoverlay.core

/** Screen dimensions in px and non-interactive insets (system bars, cutouts, mandatory gestures). */
data class OverlayBounds(
    val width: Int,
    val height: Int,
    val insetTop: Int = 0,
    val insetBottom: Int = 0,
    val insetLeft: Int = 0,
    val insetRight: Int = 0,
) {
    val safeLeft: Int get() = insetLeft.coerceAtLeast(0)
    val safeTop: Int get() = insetTop.coerceAtLeast(0)
    val safeRight: Int get() = (width - insetRight.coerceAtLeast(0)).coerceAtLeast(safeLeft)
    val safeBottom: Int get() = (height - insetBottom.coerceAtLeast(0)).coerceAtLeast(safeTop)
}

/** Screen edge where a floating overlay may be stashed. */
enum class OverlayEdge(val storageValue: String) {
    LEFT("left"),
    RIGHT("right");

    companion object {
        fun fromStorageValue(value: String?): OverlayEdge? =
            values().firstOrNull { it.storageValue == value }
    }
}

/** Visual presentation while the overlay is stashed at a screen edge. */
enum class StashStyle(val storageValue: String) {
    /** Slides the original overlay past the edge, leaving a narrow peeking sliver with a chevron. */
    PEEK("peek"),

    /** Replaces the overlay with a slim edge handle tab containing an accent dot and chevron. */
    HANDLE("handle");

    companion object {
        fun fromStorageValue(value: String?): StashStyle =
            if (value == HANDLE.storageValue) HANDLE else PEEK
    }
}

/** Persistent overlay position expressed as free-range fractions plus optional stashed edge. */
data class OverlayState(
    val xFrac: Float,
    val yFrac: Float,
    val stashedEdge: OverlayEdge? = null,
) {
    val isStashed: Boolean get() = stashedEdge != null
}

/** Rectangle in view-local pixel coordinates. */
data class LocalRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

/** Geometry and gesture thresholds for free positioning and edge stashing. */
data class EdgeStashConfig(
    val verticalMarginPx: Int,
    val peekWidthPx: Int,
    val handleWidthPx: Int,
    val contentInsetLeftPx: Int = 0,
    val contentInsetRightPx: Int = 0,
    val stashOverhangRatio: Float = 0.35f,
    val stashMinOverhangPx: Int,
    val stashFlingVelocityPxPerSec: Float,
    val stashFlingEdgeBandPx: Int,
    val unstashDragDistancePx: Int,
    val unstashFlingVelocityPxPerSec: Float,
    val handleHeightPx: Int = handleWidthPx * 2,
) {
    companion object {
        fun defaults(
            density: Float,
            verticalMarginDp: Float = 8f,
            peekWidthDp: Float = 24f,
            handleWidthDp: Float = 24f,
            handleHeightDp: Float = 56f,
            contentInsetLeftDp: Float = 0f,
            contentInsetRightDp: Float = 0f,
            stashOverhangRatio: Float = 0.35f,
            stashMinOverhangDp: Float = 16f,
            stashFlingVelocityDpPerSec: Float = 900f,
            stashFlingEdgeBandDp: Float = 32f,
            unstashDragDistanceDp: Float = 24f,
            unstashFlingVelocityDpPerSec: Float = 450f,
        ): EdgeStashConfig {
            fun px(dp: Float) = (dp * density + 0.5f).toInt()
            return EdgeStashConfig(
                verticalMarginPx = px(verticalMarginDp),
                peekWidthPx = px(peekWidthDp),
                handleWidthPx = px(handleWidthDp),
                handleHeightPx = px(handleHeightDp),
                contentInsetLeftPx = px(contentInsetLeftDp),
                contentInsetRightPx = px(contentInsetRightDp),
                stashOverhangRatio = stashOverhangRatio,
                stashMinOverhangPx = px(stashMinOverhangDp),
                stashFlingVelocityPxPerSec = stashFlingVelocityDpPerSec * density,
                stashFlingEdgeBandPx = px(stashFlingEdgeBandDp),
                unstashDragDistancePx = px(unstashDragDistanceDp),
                unstashFlingVelocityPxPerSec = unstashFlingVelocityDpPerSec * density,
            )
        }
    }
}
