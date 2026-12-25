// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.editor

import android.text.InputType
import android.view.inputmethod.InputConnection
import android.view.inputmethod.SurroundingText
import ru.govorun.input.EditorCommands
import ru.govorun.keyboard.*
import ru.govorun.keyboard.suggestions.*
import ru.govorun.keyboard.ui.KeyboardPreferences

internal fun KeyboardService.accidentalShiftEnabled(): Boolean {
    if (!Appearance.prefs(this).getBoolean(KeyboardPreferences.ACCIDENTAL_SHIFT, false) ||
        !surfaceInitialized || surface.compact || surface.rawKeyEditor || !surface.russian ||
        surface.isSymbolPage || privateMode || password || voice.active || capsLock || wordEdit.replacement != null)
        return false
    val editor = currentInputEditorInfo ?: return false
    val type = editor.inputType
    if (isKeyboardLookup(editor) || !isKeyboardToolTextField(editor) ||
        type and (InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE) != 0)
        return false
    return KeyboardTextContext.allowsTypedCorrection(type)
}

internal fun KeyboardService.normalizeAccidentalShift(input: BackspaceEditing.TypedEvidence, ic: InputConnection,
    snapshot: SurroundingText? = null): BackspaceEditing.TypedEvidence {
    if (!accidentalShiftEnabled() || input.manualShiftIndex < 0) return input
    val word = input.word
    val normalized = AccidentalShiftPolicy.normalize(word, input.manualShiftIndex, true, false, input.automaticInitial)
    if (normalized == word) return input
    // Exact personal spellings, saved Android dictionary terms and the user's literal preference win.
    val profile = PersonalDictionary.profile(this)
    if (systemWords("ru").protects(word) || profile.spellings("ru").contains(word) ||
        profile.properNames.knows(word) ||
        profile.words("ru").entries().any { it.word == word } ||
        profile.feedback.prefersLiteral("ru", word, normalized)) return input
    val around = snapshot ?: EditorCommands.surrounding(ic, 128, 1) ?: return input
    val end = around.selectionEnd
    val start = end - word.length
    if (around.selectionStart != end || start < 0 || !around.text.subSequence(start, end).toString().equals(word) ||
        around.text.getOrNull(end)?.let { it.isLetterOrDigit() || it in "@./_-" } == true ||
        !AccidentalShiftPolicy.ordinaryContext(around.text.subSequence(0, start), around.offset == 0)) return input
    // The raw editor word remains the commit/undo anchor. Only the ranker's evidence is normalized.
    return input.copy(word = normalized)
}
