package io.github.kentlee86.floatingoverlay.android

import android.content.SharedPreferences
import io.github.kentlee86.floatingoverlay.core.OverlayEdge
import io.github.kentlee86.floatingoverlay.core.OverlayState

/** SharedPreferences persistence helper for [OverlayState] with optional legacy edge migration. */
object EdgeStashPrefs {
    fun readState(
        prefs: SharedPreferences,
        xKey: String,
        yKey: String,
        stashKey: String,
        legacyEdgeKey: String? = null,
        defaultX: Float = 1f,
        defaultY: Float = 0.3f,
    ): OverlayState? {
        val y = prefs.getFloat(yKey, defaultY)
        val stash = OverlayEdge.fromStorageValue(prefs.getString(stashKey, null))
        if (prefs.contains(xKey)) {
            return OverlayState(
                xFrac = prefs.getFloat(xKey, defaultX).coerceIn(0f, 1f),
                yFrac = y.coerceIn(0f, 1f),
                stashedEdge = stash,
            )
        }
        if (legacyEdgeKey != null) {
            val edge = prefs.getString(legacyEdgeKey, null) ?: return null
            return OverlayState(
                xFrac = if (edge == OverlayEdge.LEFT.storageValue) 0f else 1f,
                yFrac = y.coerceIn(0f, 1f),
                stashedEdge = stash,
            )
        }
        return null
    }

    fun writeState(
        prefs: SharedPreferences,
        xKey: String,
        yKey: String,
        stashKey: String,
        state: OverlayState,
        legacyEdgeKey: String? = null,
    ) {
        val editor = prefs.edit()
            .putFloat(xKey, state.xFrac.coerceIn(0f, 1f))
            .putFloat(yKey, state.yFrac.coerceIn(0f, 1f))
        val edge = state.stashedEdge
        if (edge != null) {
            editor.putString(stashKey, edge.storageValue)
        } else {
            editor.remove(stashKey)
        }
        if (legacyEdgeKey != null) {
            editor.remove(legacyEdgeKey)
        }
        editor.apply()
    }
}
