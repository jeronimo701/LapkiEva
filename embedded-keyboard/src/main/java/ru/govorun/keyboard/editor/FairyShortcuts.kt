// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.editor

import android.view.inputmethod.InputConnection
import android.view.inputmethod.SurroundingText
import ru.govorun.input.EditorCommands
import ru.govorun.keyboard.Appearance
import ru.govorun.keyboard.KeyboardService
import ru.govorun.keyboard.isKeyboardToolTextField
import ru.govorun.keyboard.ui.refreshBar

internal data class FairyShortcutOffer(
    val connection: InputConnection, val epoch: Long, val revision: Long, val end: Int,
    val source: String, val replacement: String,
)

private fun KeyboardService.shortcutSnapshot(ic: InputConnection) = runCatching {
    EditorCommands.surrounding(ic, 64, 1)
}.getOrNull()

private fun KeyboardService.shortcutMatch(ic: InputConnection, snapshot: SurroundingText?,
    config: String, caseSensitive: Boolean): FairyShortcutOffer? {
    val s = snapshot?.takeIf {
        it.offset >= 0 && it.selectionStart == it.selectionEnd &&
            it.selectionStart in 1..it.text.length &&
            it.text.getOrNull(it.selectionEnd)?.let { next -> !next.isLetterOrDigit() && next != '_' } != false
    } ?: return null
    val prefix = s.text.subSequence(0, s.selectionStart)
    val (source, replacement) = fairyShortcut(prefix, s.offset, config, caseSensitive) ?: return null
    return FairyShortcutOffer(ic, epoch, revision, s.offset + s.selectionEnd, source, replacement)
}

internal fun KeyboardService.fairyShortcutOffer(ic: InputConnection): FairyShortcutOffer? {
    if (privateMode || password || surface.rawKeyEditor || !isKeyboardToolTextField(currentInputEditorInfo)) return null
    val prefs = Appearance.prefs(this)
    val config = prefs.getString("fairy_shortcuts", "").orEmpty()
    if (config.isBlank()) return null
    return shortcutMatch(ic, shortcutSnapshot(ic), config, prefs.getBoolean("fairy_shortcuts_case_sensitive", false))
}

/** A literal shortcut is committed only on an explicit suggestion tap or Space. */
internal fun KeyboardService.fairyReplaceShortcut(ic: InputConnection,
    expected: FairyShortcutOffer? = null, withSpace: Boolean = true): Boolean {
    val before = fairyShortcutOffer(ic) ?: return false
    if (expected != null && expected != before) return false
    if (!backspace.release(ic)) return false
    val fresh = fairyShortcutOffer(ic) ?: return false
    if (fresh != before || currentInputConnection !== ic) return false
    val suffix = if (withSpace) " " else ""
    val inserted = fresh.replacement + suffix
    val start = fresh.end - fresh.source.length
    val end = start + inserted.length
    if (!EditorCommands.replaceRange(ic, start, fresh.end, inserted, fresh.end, fresh.end, end, end)) return false
    revision++; spaceTap = null; clearSlate(); refreshBar()
    return true
}
