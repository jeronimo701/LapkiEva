// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

internal enum class SymbolDeck(val id: String, val title: String) {
    ORIGINAL("original", "Оригинальная"),
    DIGITS_RIGHT("digits_right", "Цифры справа"),
    DIGITS_LEFT("digits_left", "Цифры слева");

    val allowsNumberPad: Boolean get() = this == ORIGINAL

    companion object {
        const val PREF = "keyboard_symbol_deck"

        fun read(id: String?, split: Boolean) = values().firstOrNull { it.id == id }
            ?: if (split) DIGITS_RIGHT else ORIGINAL

        val digits = listOf(listOf("1", "2", "3", "?"), listOf("4", "5", "6", "!"),
            listOf("7", "8", "9", "⌫"), listOf(",", "0", ".", "↵"))

        fun symbols(russian: Boolean) = listOf(
            listOf("#", if (russian) "₽" else "\$", "&", "_", "-"),
            listOf("@", "(", ")", "=", "+"),
            listOf("=\\<", "'", ":", "%", "/"),
            listOf("АБВ", "\"", "Пробел", "*"),
        )

        fun secondary(russian: Boolean, original: Boolean) = listOf(
            (if (russian) "\$€¥¢©®™~¿¡" else "₽€¥¢©®™~¿¡").map { it.toString() },
            "×÷^√∆–±<>≠".map { it.toString() },
            listOf("?123", "α", "°", "•", "|", "{", "}", "[", "]", "⌫"),
            listOf("АБВ") + (if (original) listOf("Цифры", "…") else listOf(";")) + listOf("Пробел", "`", "↵"),
        )
    }
}
