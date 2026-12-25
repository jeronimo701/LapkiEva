// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.graphics.Canvas
import android.graphics.RectF
import ru.govorun.keyboard.KeyboardGeometry
import ru.govorun.keyboard.KeyboardSurface
import ru.govorun.keyboard.Palette
import ru.govorun.keyboard.editor.CursorZones

/** A temporary set of blank, key-like surfaces for the active space drag. */
internal fun KeyboardSurface.drawCursorZones(canvas: Canvas, palette: Palette, borders: Boolean, keyDepth: Boolean): Boolean {
    if (zonedCursor == null || !cursorFeedback || rawKeyEditor || emoji || numeric) return false
    val space = down?.takeIf { it.value == "Пробел" } ?: return false
    if (keys.isEmpty()) return false

    val left = keys.minOf { it.rect.left }
    val right = keys.maxOf { it.rect.right }
    val top = keys.minOf { it.rect.top }.coerceAtLeast(0f)
    val bottom = keys.maxOf { it.rect.bottom }.coerceAtMost(height.toFloat())
    val deckWidth = (right - left).coerceAtLeast(1f)
    val spaceTop = space.rect.top + keyFaceInset(space)
    val spaceHeight = space.rect.height().coerceAtLeast(1f)
    val layout = spaceCursor.zones
    val divider = spaceTop - layout.seamFraction * spaceHeight
    val yGap = layout.halfGap * spaceHeight
    val edge = layout.edgeFraction * deckWidth
    val xGap = layout.halfGap * deckWidth
    val horizontalMargin = KeyboardGeometry.horizontalInset(d, resources, false)
    val verticalMargin = keyFaceInset(space)
    val corner = KeyboardGeometry.keyCornerRadius(resources)
    val active = if (spaceCursor.zoneSampled) spaceCursor.zone else layout.hit(
        (downX - left) / deckWidth, (downY - spaceTop) / spaceHeight
    )

    fun cap(x0: Float, x1: Float, y0: Float, y1: Float, mode: CursorZones.Mode, direction: Int) {
        val r = RectF(x0 + horizontalMargin, y0 + verticalMargin, x1 - horizontalMargin, y1 - verticalMargin)
        if (r.isEmpty) return
        val half = minOf(r.width(), r.height()) / 2f
        val radius = if (borders) minOf(half, corner) else half
        if (keyDepth) {
            val lift = minOf(1.5f * d, bottom - r.bottom)
            if (lift > 0f) {
                paint.color = 0x48000000
                canvas.drawRoundRect(r.left, r.top + lift, r.right, r.bottom + lift, radius, radius, paint)
            }
        }
        paint.color = if (active?.let { it.mode == mode && it.direction == direction } == true) palette.pressed else palette.key
        canvas.drawRoundRect(r, radius, radius, paint)
    }

    // The same measured boundary and gap as hit testing in moveSpaceSample.
    val upperBottom = (divider - yGap).coerceIn(top, bottom)
    val lowerTop = (divider + yGap).coerceIn(top, bottom)
    val centerLeft = left + edge + xGap
    val centerRight = right - edge - xGap
    cap(centerLeft, centerRight, top, upperBottom, CursorZones.Mode.SELECT, 0)
    cap(centerLeft, centerRight, lowerTop, bottom, CursorZones.Mode.CURSOR, 0)
    cap(left, left + edge - xGap, top, upperBottom, CursorZones.Mode.AUTO_SELECT, -1)
    cap(right - edge + xGap, right, top, upperBottom, CursorZones.Mode.AUTO_SELECT, 1)
    cap(left, left + edge - xGap, lowerTop, bottom, CursorZones.Mode.AUTO_CURSOR, -1)
    cap(right - edge + xGap, right, lowerTop, bottom, CursorZones.Mode.AUTO_CURSOR, 1)
    return true
}
