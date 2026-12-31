// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.graphics.*
import android.os.*
import android.view.*
import android.view.accessibility.*
import kotlin.math.*
import ru.govorun.keyboard.*

internal fun KeyboardSurface.layoutKeys(splitSymbols: Boolean = false) {
    keys.clear(); operatorRail = null
    val w = width.toFloat(); if (w <= 0) return
    val prefs = Appearance.prefs(context)
    val splitDeck = splitSymbols && !emoji
    val deck = SymbolDeck.read(prefs.getString(SymbolDeck.PREF, null), splitDeck)
    if (!emoji && !numeric && page == KeyboardPage.NUMBER_PAD && !deck.allowsNumberPad)
        page = KeyboardPage.SYMBOLS
    val page = visiblePage
    val russian = visibleRussian
    var y = firstRowInset
    fun row(values: List<String>, weights: List<Float> = values.map { 1f }, side: Float = 0f,
            height: Float = rowHeight, leading: Float = side, gapBefore: Int = -1, gap: Float = 0f) {
        val edge = KeyboardGeometry.rowEdge(d, resources, values.size == 10 && values.first() == "1" && height < rowHeight)
        val unit = (w - 2 * edge) / (weights.sum() + leading + side + gap)
        var x = edge + leading * unit
        values.forEachIndexed { i, s ->
            if (i == gapBefore) x += gap * unit
            val right = if (i == values.lastIndex) w-edge-side*unit else x + unit * weights[i]
            keys.add(KeyArea(s, RectF(x, y, right, y + height))); x = right
        }; y += height
    }
    if (compact) { invalidate();return }
    if (emoji) {
        emojiPanel.layout(keys, w, height.toFloat(), emojiToolbarHeight.toFloat(), searchResultsHeight.toFloat(),
            d, keyFontSize(14f), KeyboardTypography.typeface(context), emojiDrag)
        if (!emojiSearching) { invalidate(); return }
        y += emojiToolbarHeight + searchResultsHeight
    }

    val mainRowsHeight = 3f * rowHeight + numberHeight
    val numericRows = when (numericKeyboard) {
        NumericKeyboard.NUMBER -> listOf(
            listOf("1", "2", "3", "-"),
            listOf("4", "5", "6", "Пробел"),
            listOf("7", "8", "9", "⌫"),
            listOf(",", "0", ".", "↵"),
        )
        NumericKeyboard.PHONE_OR_DATETIME -> listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("+", "0", "."),
            listOf("АБВ", "⌫", "↵"),
        )
        null -> null
    }
    if (numericRows != null) {
        val numericRowHeight = (mainRowsHeight + bottomRowHeight) / numericRows.size
        for (values in numericRows) row(values, height = numericRowHeight)
        invalidate()
        return
    }
    val bottomTop = y + mainRowsHeight
    val symbolHeight = mainRowsHeight / 3
    val tabletLetters = !floatingKeys && page == KeyboardPage.LETTERS && KeyboardGeometry.tabletLetterLayout(resources)
    val utility = if (emojiKey && !emojiSearching) "Эмодзи" else "Язык"
    val swapped = prefs.getBoolean(KeyboardPreferences.SWAP_COMMA_AND_UTILITY, false)
    // Only the literal comma and language key: keep URI/email keys and the emoji utility.
    val hideComma = prefs.getBoolean(KeyboardPreferences.HIDE_LETTER_COMMA, false)
    val hideLanguage = prefs.getBoolean(KeyboardPreferences.HIDE_LETTER_LANGUAGE, false)
    fun hideLetterKey(value: String) = value == "," && hideComma || value == "Язык" && hideLanguage
    if (page == KeyboardPage.LETTERS && splitSymbols && !emoji) {
        layoutSplitLetters(y, russian, utility, swapped, ::hideLetterKey)
        invalidate()
        return
    }
    fun chars(value: String) = value.map { it.toString() }
    fun tabletRow(first: String, middle: List<String>, last: String, left: Float, right: Float, height: Float = rowHeight) {
        row(listOf(first) + middle + last, listOf(left) + List(middle.size) { 1f } + right, height = height)
    }
    when (page) {
        KeyboardPage.LETTERS -> {
            val rows = if (russian) listOf("йцукенгшщзх", "фывапролджэ", "ячсмитьбю")
                else listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
            if (tabletLetters) {
                if (numberRow) {
                    val digits = if (russian) "1234567890-=" else "1234567890"
                    tabletRow(if (russian) "ё" else "`", chars(digits), "⌫", 1.2f, 1.2f, numberHeight)
                }
                letterTop = y
                val firstLetters = if (russian) rows[0] + "ъ" else rows[0]
                tabletRow(TABLET_TAB, chars(firstLetters), if (numberRow) "\\" else "⌫", 1.2f, 1.2f)
                tabletRow(TABLET_CAPS_LOCK, chars(rows[1]), "↵", 1.4f, 2f)
                val comma = if (swapped) utility else punctuation
                tabletRow("⇧", chars(rows[2]) + listOf(comma, ".").filterNot(::hideLetterKey), "⇧", 2f, 1.4f)
            } else {
                if (numberRow) row(chars("1234567890"), weights = KeyboardGeometry.numberWeights(resources), height = numberHeight)
                letterTop = y
                row(chars(rows[0]))
                row(chars(rows[1]), side = if (russian) 0f else .5f)
                val outer = if (russian) 1.3f else 1.5f
                row(listOf("⇧") + chars(rows[2]) + "⌫", listOf(outer) + rows[2].map { 1f } + outer)
                if (russian) {
                    val delete = keys.last().rect
                    val boundary = floor(delete.left)
                    keys[keys.lastIndex - 1].rect.right = boundary
                    delete.left = boundary
                }
            }
        }
        KeyboardPage.SYMBOLS -> if (deck != SymbolDeck.ORIGINAL && !emoji) {
            val digits = SymbolDeck.digits
            val symbols = SymbolDeck.symbols(russian)
            fun banks(symbolBank: List<String>, digitBank: List<String>, height: Float, bottomRow: Boolean = false) {
                val digitWeights = List(digitBank.size) { 5f / digitBank.size }
                val symbolWeights = if (bottomRow) listOf(1f, .8f, 2.4f, .8f)
                    else List(symbolBank.size) { 5f / symbolBank.size }
                val gap = if (splitDeck) 1.2f else 0f
                if (deck == SymbolDeck.DIGITS_LEFT)
                    row(digitBank + symbolBank, digitWeights + symbolWeights, height = height,
                        gapBefore = digitBank.size, gap = gap)
                else row(symbolBank + digitBank, symbolWeights + digitWeights, height = height,
                    gapBefore = symbolBank.size, gap = gap)
            }
            for (i in 0..2) banks(symbols[i], digits[i], symbolHeight)
            y = bottomTop
            letterBottom = y
            banks(symbols[3], digits[3], bottomRowHeight, bottomRow = true)
            invalidate()
            return
        } else {
            val second = if (russian) "&#₽%_-+()/" else "&#\$%_-+()/"
            val third = "@*\"':;!?"
            row(chars("1234567890"), height = symbolHeight)
            row(chars(second), height = symbolHeight)
            row(listOf("=\\<") + chars(third) + "⌫",
                listOf(1.5f) + third.map { 1f } + 1.5f, height = symbolHeight)
        }
        KeyboardPage.MORE_SYMBOLS -> {
            val rows = SymbolDeck.secondary(russian, deck == SymbolDeck.ORIGINAL || emoji)
            val splitMore = splitDeck && deck != SymbolDeck.ORIGINAL
            for (i in 0..2) {
                val weights = if (i == 2) listOf(1.5f) + List(8) { 1f } + 1.5f else List(rows[i].size) { 1f }
                row(rows[i], weights, height = symbolHeight, gapBefore = 5, gap = if (splitMore) 1.2f else 0f)
            }
            y = bottomTop
            letterBottom = y
            val weights = when {
                splitMore -> listOf(2.6f, 2.4f, 2.5f, 1f, 1.5f)
                deck.allowsNumberPad || emoji -> listOf(1.5f, 1f, 1f, 4f, 1f, 1.5f)
                else -> listOf(1.5f, 1f, 5f, 1f, 1.5f)
            }
            row(rows[3], weights, height = bottomRowHeight, gapBefore = 2, gap = if (splitMore) 1.2f else 0f)
            invalidate()
            return
        }
        KeyboardPage.NUMBER_PAD -> {
            val edge = 2 * d
            operatorRail = RectF(edge, y, edge + (w - 2 * edge) * .15f, bottomTop)
            val weights = listOf(7f / 3, 7f / 3, 7f / 3, 1.5f)
            row(chars("123%"), weights, height = symbolHeight, leading = 1.5f)
            row(chars("456") + "Пробел", weights, height = symbolHeight, leading = 1.5f)
            row(chars("789") + "⌫", weights, height = symbolHeight, leading = 1.5f)
            updateOperators()
        }
    }
    y = bottomTop
    letterBottom = y
    val bottom = when (page) {
        KeyboardPage.LETTERS -> {
            if (tabletLetters) {
                listOf("?123", if (swapped) punctuation else utility, "Пробел", TABLET_CURSOR_LEFT, TABLET_CURSOR_RIGHT, "?123")
            } else {
                val pair = if (swapped) listOf(utility, punctuation) else listOf(punctuation, utility)
                listOf("?123") + pair + listOf("Пробел", ".", "↵")
            }
        }
        KeyboardPage.SYMBOLS -> listOf("АБВ", "Цифры", ",", "Пробел", ".", "↵")
        KeyboardPage.MORE_SYMBOLS -> error("Secondary symbol deck is rendered above")
        KeyboardPage.NUMBER_PAD -> listOf("АБВ", ",", "!?#", "0", "=", ".", "↵")
    }
    val bottomWeights = when {
        page == KeyboardPage.NUMBER_PAD -> listOf(1.5f, 1f, 4f / 3, 7f / 3, 4f / 3, 1f, 1.5f)
        tabletLetters -> listOf(1.5f, 1.5f, if (russian) 8.2f else 6.2f, 1f, 1f, 1.2f)
        else -> listOf(1.5f, 1f, 1f, 4f, 1f, 1.5f)
    }
    val visible = bottom.indices.filter { page != KeyboardPage.LETTERS || !hideLetterKey(bottom[it]) }
    val spaceWeight = bottomWeights.indices.filter { it !in visible }.sumOf { bottomWeights[it].toDouble() }.toFloat()
    row(visible.map(bottom::get), visible.map { i ->
        bottomWeights[i] + if (bottom[i] == "Пробел") spaceWeight else 0f
    }, height = bottomRowHeight)
    invalidate()
}

internal fun KeyboardSurface.updateOperators() {
    val rail = operatorRail ?: return
    keys.removeAll { it.operator }
    val step = rail.height() / 4
    operators.forEachIndexed { index, label ->
        val top = rail.top + (index - operatorScroll) * step
        val hit = RectF(rail.left, top, rail.right, top + step)
        if (hit.intersect(rail)) keys.add(KeyArea(label, hit, operator = true, labelY = top + step / 2))
    }
}

internal fun KeyboardSurface.letterCenters(): Map<Char, Pair<Float, Float>> {
    if (page != KeyboardPage.LETTERS || emoji || numeric) return emptyMap()
    return keys.filter { it.value.length == 1 && it.value[0] in swipeAlphabet }
        .associate { it.value[0] to Pair(it.rect.centerX() / width, (it.rect.centerY() - letterTop) / (letterBottom - letterTop)) }
}

internal fun KeyboardSurface.normalizedLetterBounds(): Map<Char,FloatArray> {
    if (width <= 0 || letterBottom <= letterTop || page != KeyboardPage.LETTERS || emoji || numeric) return emptyMap()
    val h=letterBottom-letterTop
    return keys.filter { it.value.length==1 && it.value[0] in swipeAlphabet }
        .associate { it.value[0] to floatArrayOf(it.rect.left/width,(it.rect.top-letterTop)/h,it.rect.right/width,(it.rect.bottom-letterTop)/h) }
}

internal fun KeyboardSurface.normalized(x: Float, y: Float, time: Long) = TracePoint((x / width).toDouble(),
    ((y - letterTop) / (letterBottom - letterTop).coerceAtLeast(1f)).toDouble(), time.toDouble())
