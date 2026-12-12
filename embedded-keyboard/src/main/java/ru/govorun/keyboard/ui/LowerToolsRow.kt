// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.KeyEvent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import ru.govorun.keyboard.*
import ru.govorun.keyboard.editor.*

internal enum class LowerTools(val title: String) {
    OFF("Выключена"), ARROWS("Стрелки"), CLIPBOARD("Буфер обмена"), CUSTOM("Своя панель");
    companion object {
        const val PREF = "lapki_lower_tools"
        fun read(context: Context): LowerTools {
            val value = Appearance.prefs(context).getString(PREF, null)
            return entries.firstOrNull { it.name == value } ?: OFF
        }
    }
}

internal enum class LowerToolsAlignment(val title: String) {
    LEFT("Слева"), CENTER("По центру"), RIGHT("Справа");

    companion object {
        const val PREF = "lapki_lower_tools_alignment"
        fun read(context: Context): LowerToolsAlignment {
            val value = Appearance.prefs(context).getString(PREF, null)
            return entries.firstOrNull { it.name == value } ?: RIGHT
        }
    }
}

/** Occupies the manual bottom gap so the controls are centered above system navigation. */
internal class LowerToolsRow(private val ime: KeyboardService) : ViewGroup(ime) {
    private var preset = LowerTools.OFF
    private var alignment = LowerToolsAlignment.RIGHT
    private var expanded = false
    private var rawSlots: String? = null
    private var slots = emptyList<LowerSlot>()
    private var palette: Palette? = null
    private var lastReserve = 0
    private val tools = ArrayList<View>()
    private val disclosure = icon(R.drawable.ic_lower_tools_caret, "Показать нижнюю панель").apply {
        setOnClickListener {
            if (this@LowerToolsRow.visibility == View.VISIBLE && ime.lowerToolsAllowed()) {
                expanded = !expanded
                updateDisclosure()
                revealTools(ValueAnimator.areAnimatorsEnabled())
            }
        }
    }

    init {
        isClickable = true // Blank strip must not start a word swipe.
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        clipChildren = true
        clipToPadding = true
        setPadding(dp(5), 0, dp(5), 0)
        addView(disclosure, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        visibility = View.GONE
        updateDisclosure()
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
    val reservedHeight: Int get() =
        if (visibility == View.VISIBLE) maxOf(dp(44), keyboardExtraBottom(ime.root)) else 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        // The enclosing vertical layout uses this same reservedHeight to subtract the gap
        // from bottom padding. Keep the dock's geometry fixed through expansion/collapse.
        val height = reservedHeight
        val available = (width - paddingLeft - paddingRight).coerceAtLeast(0)
        val g = geometry(available)
        val childHeight = MeasureSpec.makeMeasureSpec(minOf(height, dp(44)), MeasureSpec.EXACTLY)
        disclosure.measure(MeasureSpec.makeMeasureSpec(g.cellWidth, MeasureSpec.EXACTLY), childHeight)
        for ((i, tool) in tools.withIndex()) {
            tool.measure(MeasureSpec.makeMeasureSpec(g.toolWidth(i), MeasureSpec.EXACTLY), childHeight)
        }
        setMeasuredDimension(width, height)
    }

    private fun geometry(available: Int) = LowerToolsGeometry(available, dp(48),
        slots.map { it.layoutUnits }.toIntArray(), alignment.ordinal)

    /** Extend into the gap left by compressed keys without changing the reserved window height. */
    fun centerInInset(lastKeyBottom: Int) {
        val insetTop = lastKeyBottom.coerceIn(0, top)
        if (insetTop != top) layout(left, insetTop, right, bottom)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val available = (right - left - paddingLeft - paddingRight).coerceAtLeast(0)
        val g = geometry(available)
        fun place(button: View, offset: Int) {
            val x = paddingLeft + offset
            val y = ((bottom - top - button.measuredHeight) / 2).coerceAtLeast(0)
            button.layout(x, y, x + button.measuredWidth, y + button.measuredHeight)
        }
        place(disclosure, g.disclosureLeft())
        for ((i, tool) in tools.withIndex()) place(tool, g.toolLeft(i))
    }

    override fun dispatchDraw(canvas: Canvas) {
        val checkpoint = canvas.save()
        canvas.clipRect(0, 0, width, height)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(checkpoint)
    }

    fun refresh(p: Palette) {
        val prefs = Appearance.prefs(ime)
        val next = LowerTools.read(ime)
        val nextAlignment = LowerToolsAlignment.read(ime)
        val changed = next != preset
        val raw = prefs.getString(LowerToolsLayout.key(next), null)
        val slotsChanged = raw != rawSlots || changed
        val colorChanged = p != palette
        palette = p
        preset = next
        if (slotsChanged) {
            rawSlots = raw
            slots = LowerToolsLayout.read(next, raw)
            if (changed) expanded = false
            for (tool in tools) {
                tool.animate().cancel()
                removeView(tool)
            }
            tools.clear()
            for (slot in slots) add(slot)
        }
        if (colorChanged) {
            style(disclosure, p)
            for ((i, tool) in tools.withIndex()) if (slots[i].action != LowerAction.SPACER) style(tool, p)
        }
        if (alignment != nextAlignment) {
            alignment = nextAlignment
            requestLayout()
        }
        val show = slots.any { it.action != LowerAction.SPACER } && ime.lowerToolsAllowed()
        if (!show) expanded = false
        val visibilityNow = if (show) View.VISIBLE else View.GONE
        if (visibility != visibilityNow || lastReserve != reservedHeight) {
            visibility = visibilityNow
            lastReserve = reservedHeight
            requestLayout()
            ime.root.requestApplyInsets()
        }
        updateDisclosure()
        if (slotsChanged || !show) revealTools(false)
    }

    fun collapse() {
        expanded = false
        updateDisclosure()
        revealTools(false)
    }

    private fun updateDisclosure() {
        disclosure.rotation = if (expanded) 180f else 0f
        val label = if (expanded) "Свернуть нижнюю панель" else "Показать нижнюю панель"
        if (disclosure.contentDescription != label) disclosure.contentDescription = label
    }

    private fun revealTools(animate: Boolean) {
        for ((i, tool) in tools.withIndex()) {
            if (slots[i].action == LowerAction.SPACER) continue
            tool.animate().cancel()
            tool.isClickable = expanded
            tool.isFocusable = expanded
            tool.importantForAccessibility = if (expanded) View.IMPORTANT_FOR_ACCESSIBILITY_YES
                else View.IMPORTANT_FOR_ACCESSIBILITY_NO
            val offset = -(maxOf(height, dp(44)) + dp(44)) / 2f
            if (expanded) {
                if (animate && tool.visibility != View.VISIBLE) {
                    tool.alpha = 0f
                    tool.translationY = offset
                }
                tool.visibility = View.VISIBLE
                if (animate) {
                    tool.animate().alpha(1f).translationY(0f)
                        .setDuration(180).setInterpolator(DecelerateInterpolator()).start()
                } else {
                    tool.alpha = 1f
                    tool.translationY = 0f
                }
            } else if (animate && tool.visibility == View.VISIBLE) {
                tool.animate().alpha(0f).translationY(offset)
                    .setDuration(150).setInterpolator(AccelerateInterpolator()).withEndAction {
                        if (!expanded) tool.visibility = View.INVISIBLE
                    }.start()
            } else {
                tool.visibility = View.INVISIBLE
                tool.alpha = 0f
                tool.translationY = offset
            }
        }
    }

    private fun icon(resource: Int, description: String) = ImageView(ime).apply {
        setImageResource(resource)
        contentDescription = description
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        isFocusable = true
    }

    private fun add(slot: LowerSlot) {
        val view: View = when (slot.action) {
            LowerAction.TEXT -> TextView(ime).apply {
                text = slot.text
                contentDescription = slot.description
                gravity = Gravity.CENTER
                textSize = 13f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            LowerAction.ALL -> icon(R.drawable.ic_keyboard_select_all, slot.description)
            LowerAction.CUT -> icon(R.drawable.ic_keyboard_cut, slot.description)
            LowerAction.COPY -> icon(R.drawable.ic_keyboard_copy, slot.description)
            LowerAction.PASTE -> icon(R.drawable.ic_keyboard_clipboard, slot.description)
            // Rotations are in the vectors, not the View, keeping hit boxes fixed.
            LowerAction.LEFT -> icon(R.drawable.ic_lower_tools_left, slot.description)
            LowerAction.UP -> icon(R.drawable.ic_lower_tools_up, slot.description)
            LowerAction.DOWN -> icon(R.drawable.ic_lower_tools_down, slot.description)
            LowerAction.RIGHT -> icon(R.drawable.ic_arrow_forward, slot.description)
            LowerAction.SPACER -> View(ime).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                visibility = View.INVISIBLE
            }
        }
        if (slot.action != LowerAction.SPACER) view.setOnClickListener {
            if (!expanded || visibility != View.VISIBLE || !ime.lowerToolsAllowed()) return@setOnClickListener
            when (slot.action) {
                LowerAction.LEFT -> cursor(KeyEvent.KEYCODE_DPAD_LEFT)
                LowerAction.UP -> cursor(KeyEvent.KEYCODE_DPAD_UP)
                LowerAction.DOWN -> cursor(KeyEvent.KEYCODE_DPAD_DOWN)
                LowerAction.RIGHT -> cursor(KeyEvent.KEYCODE_DPAD_RIGHT)
                LowerAction.ALL -> ime.selectAll()
                LowerAction.CUT -> ime.cutSelection()
                LowerAction.COPY -> ime.copySelection()
                LowerAction.PASTE -> paste()
                LowerAction.TEXT -> ime.pasteClipboard(slot.text)
                LowerAction.SPACER -> Unit
            }
        }
        if (slot.action != LowerAction.SPACER) palette?.let { style(view, it) }
        tools += view
        addView(view, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    private fun style(view: View, p: Palette) {
        when (view) {
            is TextView -> view.setTextColor(p.text)
            is ImageView -> view.imageTintList = ColorStateList.valueOf(p.text)
        }
        val mask = GradientDrawable().apply {
            setColor(android.graphics.Color.WHITE)
            cornerRadius = dp(12).toFloat()
        }
        view.background = android.graphics.drawable.InsetDrawable(
            RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(p.text, 38)), null, mask),
            dp(3), dp(3), dp(3), dp(3),
        )
    }

    private fun cursor(key: Int) {
        val ic = ime.currentInputConnection ?: return
        if (ime.backspace.release(ic)) {
            ime.clearSlate()
            EditorOps.sendEditingKey(ic, key)
        }
    }

    private fun paste() {
        val ic = ime.currentInputConnection ?: return
        if (ime.canUseClipboard() && ime.backspace.release(ic) &&
            ic.performContextMenuAction(android.R.id.paste)) {
            ime.resetTextImprovement()
            ime.afterToolEdit()
        }
    }
}

private fun KeyboardService.lowerToolsAllowed(): Boolean =
    canUseTextTools() && !password && !surface.compact && !surface.rawKeyEditor &&
        surface.letterPunctuationLayout && toolPane?.visibility != View.VISIBLE
