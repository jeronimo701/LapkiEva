// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.editor

internal data class CursorZones(val edge: Int = 15, val seam: Int = 30, val gap: Int = 5) {
    enum class Mode(val selecting: Boolean, val automatic: Boolean) {
        CURSOR(false, false), SELECT(true, false),
        AUTO_CURSOR(false, true), AUTO_SELECT(true, true)
    }
    data class Hit(val mode: Mode, val direction: Int = 0)
    val edgeFraction get() = edge.coerceIn(8, 28) / 100f
    val seamFraction get() = seam.coerceIn(10, 65) / 100f
    val halfGap get() = gap.coerceIn(0, 16) / 200f

    // x is normalized to the actual key-deck width. y and the vertical
    // neutral gap are measured in bottom-row heights relative to Space.
    fun hit(x: Float, y: Float): Hit? {
        val divider = -seamFraction
        val selecting = when {
            y < divider - halfGap -> true
            y >= divider + halfGap -> false
            else -> return null
        }
        val direction = when {
            x < edgeFraction - halfGap -> -1
            x >= 1f - edgeFraction + halfGap -> 1
            x >= edgeFraction + halfGap && x < 1f - edgeFraction - halfGap -> 0
            else -> return null
        }
        return Hit(when {
            direction != 0 && selecting -> Mode.AUTO_SELECT
            direction != 0 -> Mode.AUTO_CURSOR
            selecting -> Mode.SELECT
            else -> Mode.CURSOR
        }, direction)
    }

    companion object {
        const val EDGE = "space_cursor_edge_percent"
        const val SEAM = "space_cursor_seam_percent"
        const val GAP = "space_cursor_gap_percent"
    }
}
