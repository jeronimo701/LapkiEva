// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.editor

import android.text.InputType
import android.view.inputmethod.InputConnection
import ru.govorun.input.EditorCommands
import ru.govorun.keyboard.Appearance
import ru.govorun.keyboard.KeyboardService
import ru.govorun.keyboard.KeyboardTextContext
import ru.govorun.keyboard.isKeyboardLookup

/** One uncommitted space tied to the punctuation inserted by this IME in this field. */
internal class PendingPunctuation private constructor(
    private val connection: InputConnection, private val epoch: Long, private val end: Int, private val tail: String,
    private val beforeEnd: Int? = null,
) {
    fun expects(start: Int, finish: Int) = start == end && finish == end

    fun matches(current: InputConnection, fieldEpoch: Long): Boolean {
        if (connection !== current || epoch != fieldEpoch) return false
        val snapshot = EditorCommands.surrounding(current, tail.length, 0) ?: return false
        val caret = snapshot.selectionEnd
        return snapshot.selectionStart == caret && caret >= tail.length && snapshot.offset + caret == end &&
            snapshot.text.subSequence(caret - tail.length, caret).contentEquals(tail)
    }

    // A delayed callback can repeat the pre-insert position. An actual move from the
    // confirmed end back to that position is not stale and must cancel this token.
    fun canBeLateSelection(oldStart: Int, oldEnd: Int, start: Int, finish: Int): Boolean =
        beforeEnd != null && start == beforeEnd && finish == beforeEnd && !expects(oldStart, oldEnd)

    companion object {
        fun expectInsert(connection: InputConnection, epoch: Long, sign: String, keepPrefix: Boolean): PendingPunctuation? {
            val context = if (keepPrefix) 8 else 0
            val snapshot = EditorCommands.surrounding(connection, context, 0) ?: return null
            val caret = snapshot.selectionEnd
            if (snapshot.selectionStart != caret) return null
            val oldEnd = snapshot.offset + caret
            val prefix = snapshot.text.subSequence((caret - context).coerceAtLeast(0), caret).toString()
            return PendingPunctuation(connection, epoch, oldEnd + sign.length, prefix + sign, oldEnd)
        }

        fun afterEdit(connection: InputConnection, epoch: Long, sign: String,
                      before: PendingPunctuation?, correctionEnd: Int?, keepPrefix: Boolean): PendingPunctuation? =
            if (correctionEnd != null) PendingPunctuation(connection, epoch, correctionEnd, sign, before?.beforeEnd)
            else before ?: capture(connection, epoch, sign, keepPrefix)

        fun capture(connection: InputConnection, epoch: Long, sign: String, keepPrefix: Boolean): PendingPunctuation? {
            val context = if (keepPrefix) 8 else 0
            val snapshot = EditorCommands.surrounding(connection, sign.length + context, 0) ?: return null
            val caret = snapshot.selectionEnd
            if (snapshot.selectionStart != caret || caret < sign.length ||
                !snapshot.text.subSequence(caret - sign.length, caret).contentEquals(sign)) return null
            val tail = snapshot.text.subSequence((caret - sign.length - context).coerceAtLeast(0), caret).toString()
            return PendingPunctuation(connection, epoch, snapshot.offset + caret, tail)
        }
    }
}

internal fun KeyboardService.hasSmartPunctuation(ic: InputConnection): Boolean =
    smartPunctuation?.let { pending ->
        punctuationSpacingEnabled(allowNoLearning = true) && Appearance.prefs(this).getBoolean("fairy_smart_punctuation_space", false) &&
            pending.matches(ic, epoch)
    } == true

internal fun KeyboardService.punctuationSpacingEnabled(includeSymbolPage: Boolean = false, allowNoLearning: Boolean = false): Boolean {
    val allowedLayout = surface.letterPunctuationLayout ||
        (includeSymbolPage && surface.isSymbolPage && !surface.numeric && !surface.emoji && !surface.compact)
    if (!allowedLayout || (privateMode && !allowNoLearning) || password || surface.rawKeyEditor || voice.active) return false
    val editor = currentInputEditorInfo ?: return false
    val inputType = editor.inputType
    return inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
        !isKeyboardLookup(editor) && !KeyboardTextContext.isAddressField(inputType) &&
        Appearance.prefs(this).getBoolean("fairy_period_trailing_space", false)
}
