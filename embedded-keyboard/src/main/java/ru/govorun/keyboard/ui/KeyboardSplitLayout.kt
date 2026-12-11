// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.graphics.RectF
import ru.govorun.keyboard.KeyArea
import ru.govorun.keyboard.KeyboardGeometry
import ru.govorun.keyboard.KeyboardSurface

/** Two independent columns of real keys; the center is not a virtual key or touch target. */
internal fun KeyboardSurface.layoutSplitLetters(
    top: Float, russian: Boolean, utility: String, swapped: Boolean, hide: (String) -> Boolean,
) {
    val full = width.toFloat()
    val outer = KeyboardGeometry.rowEdge(d, resources, false).coerceIn(0f, full * .04f)
    val span = full - 2 * outer
    var y = top
    fun chars(s: String) = s.map(Char::toString)
    fun both(left: List<String>, right: List<String>, step: Float, mainGap: Float = .22f,
        lw: List<Float> = List(left.size) { 1f }, rw: List<Float> = List(right.size) { 1f }) {
        val half = span * (1f - mainGap) / 2
        fun halfRow(values: List<String>, weights: List<Float>, start: Float) {
            val total = weights.sum()
            if (total <= 0f) return
            val unit = half / total
            var x = start
            values.forEachIndexed { index, value ->
                val end = if (index == values.lastIndex) start + half else x + weights[index] * unit
                keys.add(KeyArea(value, RectF(x, y, end, y + step)))
                x = end
            }
        }
        halfRow(left, lw, outer)
        halfRow(right, rw, full - outer - half)
        y += step
    }
    if (numberRow) both(chars("12345"), chars("67890"), numberHeight, .25f)
    letterTop = y
    if (russian) {
        both(chars("йцукен"), chars("гшщзх"), rowHeight)
        both(chars("фывапр"), chars("олджэ"), rowHeight)
        both(listOf("⇧") + chars("ячсми"), chars("тьбю") + "⌫", rowHeight)
    } else {
        both(chars("qwert"), chars("yuiop"), rowHeight)
        both(chars("asdfg"), chars("hjkl"), rowHeight)
        both(listOf("⇧") + chars("zxcv"), chars("bnm") + "⌫", rowHeight)
    }
    letterBottom = y
    val pair = if (swapped) listOf(utility, punctuation) else listOf(punctuation, utility)
    val left = (listOf("?123") + pair).filterNot(hide) + "Пробел"
    val right = listOf("Пробел", ".", "↵")
    val leftWeights = left.map { if (it == "Пробел") 2.8f + (4 - left.size) else if (it == "?123") 1.15f else 1f }
    both(left, right, bottomRowHeight, .12f, leftWeights, listOf(3.1f, 1f, 1.18f))
}
