// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import ru.govorun.keyboard.Appearance
import ru.govorun.keyboard.R
import kotlin.math.roundToInt

internal object KeyboardEditReview {
    fun show(anchor: View, original: String, suggestion: String, notice: String?, reply: (Boolean) -> Unit): (() -> Unit)? {
        if (!anchor.isAttachedToWindow || anchor.windowToken == null) return null
        val ctx = anchor.context
        val dm = anchor.resources.displayMetrics
        fun dp(n: Int) = (n * dm.density).roundToInt()
        val p = Appearance.palette(ctx)
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
            background = Appearance.background(p.key, dp(16).toFloat())
        }
        fun label(value: CharSequence, size: Float) = TextView(ctx).apply {
            text = value
            textSize = size
            setTextColor(p.text)
            setPadding(0, dp(4), 0, dp(4))
        }
        column.addView(label(ctx.getText(R.string.keyboard_llm_review_heading), 17f))
        if (!notice.isNullOrBlank()) column.addView(label(notice, 13f))
        val scroll = ScrollView(ctx)
        val sections = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(label(ctx.getText(R.string.keyboard_llm_review_original), 12f))
            addView(label(original, 15f))
            addView(label(ctx.getText(R.string.keyboard_llm_review_candidate), 12f))
            addView(label(suggestion, 15f))
        }
        scroll.addView(sections)
        column.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        var accepted = false
        val w = (dm.widthPixels - dp(20)).coerceAtLeast(dp(160)).coerceAtMost(dp(456))
        val h = (dm.heightPixels / 2).coerceIn(dp(152), dp(286))
        val popup = PopupWindow(column, w, h, false).apply {
            setBackgroundDrawable(Appearance.background(p.key, dp(16).toFloat()))
            elevation = dp(8).toFloat()
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            windowLayoutType = WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG
            isOutsideTouchable = true
            setIsLaidOutInScreen(true)
            setIsClippedToScreen(true)
        }
        val row = LinearLayout(ctx).apply { gravity = Gravity.END }
        fun action(id: Int, apply: Boolean) = Button(ctx).apply {
            setText(id)
            setTextColor(p.text)
            setOnClickListener { accepted = apply; popup.dismiss() }
        }
        row.addView(action(R.string.keyboard_llm_review_cancel, false), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(action(R.string.keyboard_llm_review_apply, true), LinearLayout.LayoutParams(0, -2, 1f))
        column.addView(row)
        try {
            val location = IntArray(2)
            anchor.getLocationOnScreen(location)
            popup.showAtLocation(anchor, Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0,
                (location[1] - h - dp(4)).coerceAtLeast(dp(8)))
        } catch (_: WindowManager.BadTokenException) {
            return null
        }
        popup.setOnDismissListener { reply(accepted) }
        return { popup.dismiss() }
    }
}
