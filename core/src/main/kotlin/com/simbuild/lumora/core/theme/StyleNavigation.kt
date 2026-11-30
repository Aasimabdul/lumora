package com.simbuild.lumora.core.theme

import kotlin.math.abs
import kotlin.math.max

enum class SwipeDirection { NONE, NEXT, PREVIOUS }

/**
 * Decides whether a finished drag on the standby clock is a deliberate "change style" swipe.
 * Kept free of Android types so the thresholds are unit-tested.
 *
 * A swipe counts only when it is long enough (at least [MIN_DISTANCE_DP] and [MIN_FRACTION_OF_WIDTH]
 * of the screen width) and clearly horizontal ([DOMINANCE] times further across than up or down), so a
 * brush against the screen or a vertical drag never changes the style by accident.
 */
object StyleSwipe {
    const val MIN_DISTANCE_DP = 96f
    const val MIN_FRACTION_OF_WIDTH = 0.2f
    const val DOMINANCE = 2f

    /** Minimum horizontal travel in pixels for a screen [widthPx] wide at [density] pixels per dp. */
    fun minDistancePx(widthPx: Float, density: Float): Float =
        max(MIN_DISTANCE_DP * density, widthPx * MIN_FRACTION_OF_WIDTH)

    /** Swiping left (negative [totalDx]) shows the next style, swiping right the previous one. */
    fun direction(totalDx: Float, totalDy: Float, minDistancePx: Float): SwipeDirection {
        if (!totalDx.isFinite() || !totalDy.isFinite() || !minDistancePx.isFinite()) return SwipeDirection.NONE
        val across = abs(totalDx)
        if (across < minDistancePx || across < DOMINANCE * abs(totalDy)) return SwipeDirection.NONE
        return if (totalDx < 0f) SwipeDirection.NEXT else SwipeDirection.PREVIOUS
    }
}

/** The ordered list of styles the user can step through on the standby clock. */
object StyleCycle {
    /** Every built-in clock style (not the "create your own" template), then the user's saved themes. */
    fun ids(customThemeIds: List<String>): List<String> =
        ThemeCatalog.all.map { it.id }.filter { it !in ThemeCatalog.TEMPLATE_IDS } + customThemeIds.distinct()

    /**
     * The style [delta] steps from [currentId], wrapping around at both ends. When [currentId] is not in
     * [ids] (for example a deleted custom theme) stepping forward starts at the first style and
     * stepping back at the last. Returns null only for an empty list.
     */
    fun step(ids: List<String>, currentId: String, delta: Int): String? {
        if (ids.isEmpty()) return null
        val i = ids.indexOf(currentId)
        if (i < 0) return if (delta >= 0) ids.first() else ids.last()
        return ids[Math.floorMod(i + delta, ids.size)]
    }
}
