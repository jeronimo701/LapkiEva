// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.editor

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.View
import ru.govorun.keyboard.KeyboardIcons
import ru.govorun.keyboard.R

internal fun keyboardTextEditIcon(selfHosted: Boolean) = if (selfHosted)
    com.product.ui.R.drawable.ic_keyboard_text_own else com.product.ui.R.drawable.ic_keyboard_text_official

internal enum class KeyboardContextualEdit { NONE, TYPED, SELECTED, WORKING, UNDO, REDO }

internal class KeyboardEditIcon(
    context: Context,
    private val label: String = context.getString(R.string.keyboard_improve),
    private val icon: Int = com.product.ui.R.drawable.ic_keyboard_text_official,
    click: () -> Unit,
) {
    val view = KeyboardIcons.headerButton(context, icon, label, click)
    private val progress by lazy { InlineEditDots(context.resources.displayMetrics.density) }
    private var showingProgress = false
    private var shownIcon = icon
    private var progressLabel: String? = null

    fun setProgressLabel(label: String?) {
        if (progressLabel == label) return
        progressLabel = label
        progress.setLabel(label)
        if (showingProgress) {
            val description = label ?: view.context.getString(R.string.keyboard_improve_busy)
            view.contentDescription = description
            view.tooltipText = description
        }
    }

    fun render(enabled: Boolean, busy: Boolean = false, history: KeyboardContextualEdit = KeyboardContextualEdit.NONE,
               readyIcon: Int = icon, muted: Boolean = false,
               labelOverride: String? = null) {
        val nextIcon = when (history) {
            KeyboardContextualEdit.UNDO -> R.drawable.ic_restore_dictation
            KeyboardContextualEdit.REDO -> R.drawable.ic_redo_text_edit
            else -> readyIcon
        }
        if (showingProgress != busy || shownIcon != nextIcon) {
            (view.drawable as? Animatable)?.stop()
            if (busy) {
                view.setImageDrawable(progress)
                (progress as? Animatable)?.start()
            } else view.setImageResource(nextIcon)
            showingProgress = busy
            shownIcon = nextIcon
        }
        val description = when {
            busy -> progressLabel ?: view.context.getString(R.string.keyboard_improve_busy)
            history == KeyboardContextualEdit.UNDO -> view.context.getString(R.string.keyboard_proofread_undo)
            history == KeyboardContextualEdit.REDO -> view.context.getString(R.string.keyboard_proofread_redo)
            else -> labelOverride ?: label
        }
        if (view.contentDescription != description) view.contentDescription = description
        if (view.tooltipText != description) view.tooltipText = description
        view.isEnabled = enabled
        view.alpha = if ((enabled || busy) && !muted) 1f else .38f
    }

    fun signalFailure() {
        view.signalKeyboardFailure()
    }
}

/** Intrinsic view icon box stays unchanged; three ~2 dp dots are drawn only in its centre. */
private class InlineEditDots(density: Float) : Drawable(), Animatable {
    private val size = (24 * density).toInt().coerceAtLeast(1)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.GRAY }
    private var inactiveAlpha = 255
    private var phase = 0
    private var running = false
    private var requested = false
    private var label: String? = null
    fun setLabel(value: String?) { label = value; invalidateSelf() }
    private val step = object : Runnable {
        override fun run() {
            if (!running || !isVisible || !ValueAnimator.areAnimatorsEnabled()) { pause(); return }
            phase = (phase + 1) % 3
            invalidateSelf()
            scheduleSelf(this, SystemClock.uptimeMillis() + 220)
        }
    }

    override fun draw(canvas: Canvas) {
        val unit = minOf(bounds.width(), bounds.height()).toFloat()
        if (unit <= 0f) return
        val number = label
        if (number != null) {
            paint.alpha = inactiveAlpha
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = unit * .39f
            val width = paint.measureText(number)
            if (width > unit * .96f) paint.textSize *= unit * .96f / width
            canvas.drawText(number, bounds.exactCenterX(), bounds.top + unit * .46f, paint)
        }
        val y = if (number == null) bounds.exactCenterY() else bounds.top + unit * .76f
        for (i in 0..2) {
            paint.alpha = if (i == phase || !ValueAnimator.areAnimatorsEnabled()) inactiveAlpha else inactiveAlpha * 3 / 8
            canvas.drawCircle(bounds.exactCenterX() + (i - 1) * unit * .18f, y, unit * .056f, paint)
        }
    }

    override fun getIntrinsicWidth() = size
    override fun getIntrinsicHeight() = size
    @Suppress("DEPRECATION") override fun getOpacity() = PixelFormat.TRANSLUCENT
    override fun setAlpha(alpha: Int) { inactiveAlpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
    override fun setTintList(tint: ColorStateList?) {
        paint.color = tint?.defaultColor ?: Color.GRAY
        invalidateSelf()
    }
    override fun isRunning() = running
    override fun start() {
        requested = true
        resumeIfVisible()
    }
    private fun resumeIfVisible() {
        if (!requested || running || !ValueAnimator.areAnimatorsEnabled() || !isVisible) return
        running = true
        step.run()
    }
    override fun stop() {
        requested = false
        pause()
    }
    private fun pause() {
        running = false
        phase = 0
        unscheduleSelf(step)
        invalidateSelf()
    }
    override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
        val changed = super.setVisible(visible, restart)
        if (!visible) pause()
        else if (changed || restart) resumeIfVisible()
        return changed
    }
}

internal fun View.signalKeyboardFailure(): ObjectAnimator {
    val distance = 4 * resources.displayMetrics.density
    return ObjectAnimator.ofFloat(this, View.TRANSLATION_X,
        0f, -distance, distance, -distance / 2, 0f).setDuration(200L).apply { start() }
}
