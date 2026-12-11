// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.animation.ValueAnimator
import android.content.Context
import android.widget.ImageView

/** Only the attached, visible idle mark animates; the dictation waveform remains separate. */
internal class FairyIdleMarkView(context: Context) : ImageView(context) {
    private var rest = 0
    private var active = 0
    private var blink = false
    private var shown = false
    private var frame = 0
    private var requestedFrame = 0
    private val move = object : Runnable {
        override fun run() {
            if (!mayMove()) { drawFrame(rest); return }
            requestedFrame++
            if (blink) {
                val closed = requestedFrame == 1
                drawFrame(if (closed) active else rest)
                if (closed) postDelayed(this, 140) else restart()
            } else {
                drawFrame(if (requestedFrame % 2 == 1) active else rest)
                if (requestedFrame < 4) postDelayed(this, 100) else restart()
            }
        }
    }

    init { scaleType = ScaleType.CENTER_INSIDE }
    private fun mayMove() = shown && isAttachedToWindow && active != 0 && ValueAnimator.areAnimatorsEnabled()
    private fun drawFrame(id: Int) { if (frame != id) { frame = id; setImageResource(id) } }
    private fun restart() {
        removeCallbacks(move)
        requestedFrame = 0
        drawFrame(rest)
        if (mayMove()) postDelayed(move, if (blink) 4800 else 5400)
    }
    fun show(base: Int, alternate: Int, eyeBlink: Boolean) {
        if (rest == base && active == alternate && blink == eyeBlink) return
        rest = base
        active = alternate
        blink = eyeBlink
        restart()
    }
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        shown = isVisible
        restart()
    }
    override fun onDetachedFromWindow() {
        shown = false
        restart()
        super.onDetachedFromWindow()
    }
}
