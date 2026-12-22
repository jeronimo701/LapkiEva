// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.suggestions

internal const val KEY_NEURAL_IDLE = "lapki_neural_idle_unload"
internal const val KEY_NEURAL_IDLE_SECONDS = "lapki_neural_idle_seconds"
internal val NEURAL_IDLE_SECONDS = listOf(15, 30, 60, 120, 300)
internal fun neuralIdleSeconds(value: Int) = value.takeIf { it in NEURAL_IDLE_SECONDS } ?: 60

/** Clock-independent idle deadline. Only successful typing moves an active deadline. */
internal class NeuralIdleState {
    private var limitMs: Long? = null
    private var lastActivity: Long? = null
    var waitingForTyping = false
        private set
    fun configure(enabled: Boolean, seconds: Int, now: Long, active: Boolean) {
        limitMs = if (enabled) neuralIdleSeconds(seconds).toLong() * 1000 else null
        if (!enabled) { lastActivity = null; waitingForTyping = false }
        else if (active) start(now)
    }
    fun start(now: Long) {
        if (limitMs != null && !waitingForTyping && lastActivity == null) lastActivity = now
    }
    fun suspend() { lastActivity = null }
    fun typed(now: Long) {
        waitingForTyping = false
        lastActivity = now.takeIf { limitMs != null }
    }
    fun remaining(now: Long): Long? = if (waitingForTyping) null else
        limitMs?.let { max -> lastActivity?.let { start -> (max - (now - start).coerceAtLeast(0)).coerceAtLeast(0) } }
    fun expire(now: Long): Boolean {
        if (remaining(now) != 0L) return false
        waitingForTyping = true
        lastActivity = null
        return true
    }
}
