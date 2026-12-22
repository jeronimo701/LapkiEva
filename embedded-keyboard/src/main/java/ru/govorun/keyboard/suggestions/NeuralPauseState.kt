// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.suggestions

/** Independent owner gates. Automatic refresh after a tool never warms S2. */
internal class NeuralPauseState {
    private var editorBusy = false
    private var voiceBusy = false
    private var awaitTyping = false
    val paused get() = editorBusy || voiceBusy || awaitTyping
    fun editor(value: Boolean) { editorBusy = value; if (value) awaitTyping = true }
    fun voice(value: Boolean) { voiceBusy = value; if (value) awaitTyping = true }
    fun typed() { if (!editorBusy && !voiceBusy) awaitTyping = false }
}
