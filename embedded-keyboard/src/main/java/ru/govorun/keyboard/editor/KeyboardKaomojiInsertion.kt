// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.editor

import ru.govorun.input.EditorCommands
import ru.govorun.keyboard.KeyboardService
import ru.govorun.keyboard.RecoveryText
import ru.govorun.keyboard.ui.startManualEdit

/** This is a literal insertion, not a sequence of keyboard key actions. */
internal fun KeyboardService.insertKaomoji(text: String) {
    if (!surface.emoji || voice.active || surface.rawKeyEditor || text.isBlank()) return
    val connection = currentInputConnection ?: return
    val session = epoch
    startManualEdit()
    if (currentInputConnection !== connection || epoch != session || !backspace.release(connection)) return
    var committed = false
    EditorCommands.batch(connection) {
        if (currentInputConnection === connection && epoch == session) {
            committed = connection.commitText(text, 1)
        }
    }
    if (committed && currentInputConnection === connection && epoch == session) {
        RecoveryText.clear()
        afterToolEdit()
    }
}
