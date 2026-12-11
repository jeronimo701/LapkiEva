// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard

import android.animation.ValueAnimator
import android.view.View
import android.view.animation.DecelerateInterpolator

internal fun <T : View> T.withCommandPulse(action: () -> Unit): T = apply {
    setOnClickListener {
        pulseCommand(it)
        action()
    }
}

internal fun resetCommandPulse(button: View) {
    button.animate().cancel()
    button.scaleX = 1f
    button.scaleY = 1f
}

internal fun pulseCommand(button: View) {
    resetCommandPulse(button)
    if (!button.isEnabled || !button.isShown || !button.isAttachedToWindow ||
        !ValueAnimator.areAnimatorsEnabled()) return
    button.animate().scaleX(1.08f).scaleY(1.08f).setDuration(70L)
        .setInterpolator(DecelerateInterpolator()).withEndAction {
            button.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
        }.start()
}
