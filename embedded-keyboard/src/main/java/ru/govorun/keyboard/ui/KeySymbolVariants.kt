// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.content.SharedPreferences
import ru.govorun.keyboard.*
import kotlin.math.roundToInt

internal fun KeyboardSurface.supportsSpaceLanguageSwipe(key: String?) =
    key == "Пробел" && !emoji && !numeric && page == KeyboardPage.LETTERS

internal fun KeyboardSurface.holdsEmoji(key: String?) =
    wordSwipeLayout && (key == "Эмодзи" || key == "," && !emojiKey)

internal fun KeyboardSurface.letterHoldDigits(prefs: SharedPreferences) =
    !numberRow && prefs.getBoolean(KeyboardPreferences.LONG_PRESS_DIGITS, true)

internal fun KeyboardSurface.symbolVariants(key: KeyArea, gesture: Boolean = false): SymbolVariants? {
    val prefs = Appearance.prefs(context)
    if (emoji || numeric || (!gesture && KeyboardPreferences.symbolHoldMs(prefs) == 0)) return null
    if (key.value == ".") {
        val custom = prefs.getString("fairy_period_symbols", "").orEmpty().trim()
            .split(Regex("\\s+")).filter { it.isNotBlank() && it.length <= 8 }.distinct().take(8)
        val stock = if (custom.isEmpty()) {
            if (page == KeyboardPage.LETTERS) KeyboardLetterAlternates.find(key.value, russian, letterHoldDigits(prefs))
            else KeyboardSymbolAlternates.find(page, russian, key.value)
        } else null
        val values = custom.ifEmpty {
            val defaults = stock?.rows?.flatten().orEmpty()
            if (page == KeyboardPage.LETTERS) (defaults + "...").distinct() else defaults
        }
        if (values.isNotEmpty()) {
            val spacing = resources.displayMetrics.density
            val capacity = (((width - (34 * spacing).roundToInt()) / (44 * spacing)).toInt()).coerceAtLeast(1)
            val mode = prefs.getInt("fairy_period_columns", 0)
            val columns = when (mode) {
                1 -> values.size
                in 2..8 -> mode
                else -> capacity
            }.coerceIn(1, values.size)
            return SymbolVariants(values.chunked(columns), stock?.default ?: custom.first(), stableRows = true)
        }
    }
    if (page != KeyboardPage.LETTERS) return KeyboardSymbolAlternates.find(page, russian, key.value)
    if (key.value.singleOrNull()?.isDigit() == true) {
        return KeyboardSymbolAlternates.find(KeyboardPage.SYMBOLS, russian, key.value)
    }
    return KeyboardLetterAlternates.find(key.value, russian, letterHoldDigits(prefs))
}

internal fun KeyboardSurface.showSymbolAlternates(key: KeyArea, gesture: Boolean = false): Boolean {
    val variants = symbolVariants(key, gesture) ?: return false
    if (!symbolPopup.show(key, variants, upper && page == KeyboardPage.LETTERS)) return false
    held = true
    invalidate()
    overlayHost?.invalidate()
    return true
}

internal fun KeyboardSurface.maySwipeFromPeriod(key: KeyArea?) =
    key?.value == "." && !privateField && !emoji && !numeric &&
        Appearance.prefs(context).getBoolean("fairy_period_swipe", true)
