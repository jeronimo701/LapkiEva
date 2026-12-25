// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.editor

import android.text.SpannableString
import android.text.Spanned
import android.text.style.CharacterStyle
import android.text.style.ParagraphStyle
import android.text.style.ReplacementSpan
import android.text.style.SuggestionSpan
import android.view.inputmethod.InputConnection
import ru.govorun.input.EditorCommands
import ru.govorun.keyboard.*
import ru.govorun.keyboard.ui.KeyboardWrapPairs
import ru.govorun.keyboard.ui.WrapPair
import ru.govorun.keyboard.ui.refreshBar
import ru.govorun.keyboard.ui.observeSelectionForTextEdit

internal data class SelectionWrapOffer(val connection: InputConnection, val epoch: Long, val start: Int, val end: Int,
    val text: String, val pairs: List<WrapPair>)

private fun KeyboardService.canWrapSelection(): Boolean =
    visible && surfaceInitialized && !surface.compact && !surface.emoji && !surface.numeric &&
        !surface.rawKeyEditor && !password && !privateMode && !voice.active &&
        isKeyboardToolTextField(currentInputEditorInfo)

private data class WrapSelection(val start: Int, val end: Int, val text: CharSequence)

private fun readWrapSelection(ic: InputConnection): WrapSelection? = runCatching {
    val data = EditorCommands.surrounding(ic, 0, 0, InputConnection.GET_TEXT_WITH_STYLES) ?: return null
    val from = data.offset.toLong() + data.selectionStart
    val to = data.offset.toLong() + data.selectionEnd
    if (from !in 0..Int.MAX_VALUE.toLong() || to !in 0..Int.MAX_VALUE.toLong()) return null
    val text = data.text.subSequence(minOf(data.selectionStart, data.selectionEnd), maxOf(data.selectionStart, data.selectionEnd))
    if (!SelectionWrapPolicy.validSelection(from.toInt(), to.toInt(), text.toString())) return null
    // Confirm the editor returns the same selection via its selected-text API.
    val direct = ic.getSelectedText(InputConnection.GET_TEXT_WITH_STYLES) ?: return null
    if (!text.toString().contentEquals(direct)) return null
    if (direct is Spanned && direct.getSpans(0, direct.length, ReplacementSpan::class.java).isNotEmpty()) return null
    WrapSelection(from.toInt(), to.toInt(), direct)
}.getOrNull()

internal fun KeyboardService.selectionWrapOffer(): SelectionWrapOffer? {
    if (!canWrapSelection()) return null
    val reported = editing.selection ?: return null
    val ic = currentInputConnection ?: return null
    val selected = readWrapSelection(ic) ?: return null
    if (!SelectionWrapPolicy.sameRange(reported.first, reported.second, selected.start, selected.end)) return null
    val enabled = KeyboardWrapPairs.read(Appearance.prefs(this)).filter { it.enabled }
    if (enabled.isEmpty()) return null
    return SelectionWrapOffer(ic, epoch, selected.start, selected.end, selected.text.toString(), enabled)
}

private fun styledWrap(pair: WrapPair, selected: CharSequence): CharSequence? {
    val result = SelectionWrapPolicy.wrapped(pair.prefix, selected.toString(), pair.suffix) ?: return null
    if (selected !is Spanned) return result
    return runCatching {
        val span = SpannableString(result)
        for (style in selected.getSpans(0, selected.length, Any::class.java)) {
            val flags = selected.getSpanFlags(style)
            if (style is ReplacementSpan) return null
            if ((style is CharacterStyle || style is ParagraphStyle) && style !is SuggestionSpan &&
                flags and Spanned.SPAN_COMPOSING == 0) {
                span.setSpan(style, pair.prefix.length + selected.getSpanStart(style),
                    pair.prefix.length + selected.getSpanEnd(style), flags)
            }
        }
        span
    }.getOrNull() // Unsafe paragraph/span boundaries should leave the editor entirely unchanged.
}

internal fun KeyboardService.applySelectionWrap(offer: SelectionWrapOffer, pair: WrapPair) {
    fun current() = canWrapSelection() && epoch == offer.epoch && currentInputConnection === offer.connection &&
        editing.selection?.let { SelectionWrapPolicy.sameRange(it.first, it.second, offer.start, offer.end) } == true &&
        pair in offer.pairs && pair in KeyboardWrapPairs.read(Appearance.prefs(this)).filter { it.enabled }
    if (!current()) { refreshBar(); return }
    val ic = offer.connection
    val accepted = runCatching {
        EditorCommands.batch(ic) {
            if (!current()) return@batch false
            val before = readWrapSelection(ic) ?: return@batch false
            if (!SelectionWrapPolicy.sameRange(offer.start, offer.end, before.start, before.end) ||
                !offer.text.contentEquals(before.text)) return@batch false
            if (!backspace.release(ic)) return@batch false
            val live = readWrapSelection(ic) ?: return@batch false
            if (!current() || !SelectionWrapPolicy.sameRange(offer.start, offer.end, live.start, live.end) ||
                !offer.text.contentEquals(live.text)) return@batch false
            val replacement = styledWrap(pair, live.text) ?: return@batch false
            // Exactly one text mutation: replaces the selected content by prefix + original + suffix.
            ic.commitText(replacement, 1)
        }
    }.getOrDefault(false)
    if (accepted && currentInputConnection === ic && epoch == offer.epoch) {
        resetTextImprovement()
        afterToolEdit()
        // Restore ordinary suggestions when the editor confirms its collapsed selection.
        editorSelection(ic)?.let { observeSelectionForTextEdit(it.first, it.second) }
    }
    refreshBar()
}
