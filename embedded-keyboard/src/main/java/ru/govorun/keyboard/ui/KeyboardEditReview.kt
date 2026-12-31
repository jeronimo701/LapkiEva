// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.TextPaint
import android.util.TypedValue
import android.widget.ImageView
import android.graphics.Color
import androidx.core.graphics.ColorUtils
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
        val googleTranslation = notice?.startsWith("Powered by Google Translate") == true
        val details = if (googleTranslation) notice?.substringAfter("\n", "") else notice
        if (!details.isNullOrBlank()) column.addView(label(details, 13f))
        val scroll = ScrollView(ctx)
        val sections = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(label(ctx.getText(R.string.keyboard_llm_review_original), 12f))
            addView(label(original, 15f))
            addView(label(ctx.getText(R.string.keyboard_llm_review_candidate), 12f))
            addView(label(suggestion, 15f))
            if (googleTranslation) addView(ImageView(ctx).apply {
                val keyColor = p.key or Color.BLACK
                val whiteContrast = ColorUtils.calculateContrast(Color.WHITE, keyColor)
                val greyContrast = ColorUtils.calculateContrast(Color.rgb(117,117,117), keyColor)
                setImageResource(if (GoogleBadgePolicy.useWhite(Appearance.prefs(ctx).getString(GoogleBadgePolicy.KEY, GoogleBadgePolicy.AUTO), whiteContrast, greyContrast)) R.drawable.google_translate_attribution_white
                    else R.drawable.google_translate_attribution)
                contentDescription = "Powered by Google Translate"
                scaleType = ImageView.ScaleType.FIT_CENTER
                adjustViewBounds = true
            }, LinearLayout.LayoutParams(dp(150), dp(24)))
        }
        scroll.addView(sections)
        column.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        var accepted = false
        val w = (dm.widthPixels - dp(20)).coerceAtLeast(dp(160)).coerceAtMost(dp(456))
        val actionTextSize = 14f
        val actionPaint = TextPaint().apply {
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, actionTextSize, dm)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val gap = dp(8)
        val actionPadding = dp(12)
        val stacked = ReviewActionColors.stack(w - dp(32),
            kotlin.math.ceil(actionPaint.measureText(ctx.getString(R.string.keyboard_llm_review_cancel))).toInt(),
            kotlin.math.ceil(actionPaint.measureText(ctx.getString(R.string.keyboard_llm_review_apply))).toInt(),
            dp(112), gap, actionPadding)
        val h = (dm.heightPixels / 2).coerceIn(dp(if(stacked) 208 else 152), dp(if(stacked) 320 else 286))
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
        val row = LinearLayout(ctx).apply {
            orientation = if(stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        fun action(id: Int, apply: Boolean) = Button(ctx).apply {
            val style = ReviewActionColors.choose(p.key, p.special, p.accent, p.text, p.onAccent, p.muted, apply)
            val disabled = intArrayOf(-android.R.attr.state_enabled)
            val focused = intArrayOf(android.R.attr.state_focused, android.R.attr.state_enabled)
            fun pill(fill: Int, stroke: Int = 0, strokeWidth: Int = 0) = GradientDrawable().apply {
                setColor(fill)
                cornerRadius = dp(100).toFloat()
                if(strokeWidth>0) setStroke(strokeWidth,stroke)
            }
            val content = StateListDrawable().apply {
                addState(disabled, pill(style.disabledFill()))
                addState(focused, pill(style.fill(),style.ink(),dp(2)))
                addState(intArrayOf(), pill(style.fill(),style.outline(),if(style.outline()!=0)dp(1) else 0))
            }
            backgroundTintList = null
            stateListAnimator = null
            elevation = 0f
            isForceDarkAllowed = false
            background = RippleDrawable(
                ColorStateList(arrayOf(disabled,intArrayOf()),intArrayOf(Color.TRANSPARENT,style.ripple())),
                content,pill(Color.WHITE))
            // Setting a background can alter platform default padding; override AFTER it.
            setPaddingRelative(actionPadding,dp(8),actionPadding,dp(8))
            minWidth = 0; minimumWidth = 0
            minHeight = dp(48); minimumHeight = dp(48)
            isAllCaps = false
            isSingleLine = false
            maxLines = Int.MAX_VALUE
            gravity = Gravity.CENTER
            textSize = actionTextSize
            typeface = actionPaint.typeface
            setText(id)
            setTextColor(ColorStateList(arrayOf(disabled,intArrayOf()),intArrayOf(style.disabledInk(),style.ink())))
            isFocusable = true
            setOnClickListener { accepted = apply; popup.dismiss() }
        }
        val cancelParams = if(stacked) LinearLayout.LayoutParams(-1,-2)
            else LinearLayout.LayoutParams(0,-1,1f)
        val applyParams = if(stacked) LinearLayout.LayoutParams(-1,-2).apply { topMargin=gap }
            else LinearLayout.LayoutParams(0,-1,1f).apply { marginStart=gap }
        row.addView(action(R.string.keyboard_llm_review_cancel, false), cancelParams)
        row.addView(action(R.string.keyboard_llm_review_apply, true), applyParams)
        column.addView(row, LinearLayout.LayoutParams(-1,-2))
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
