// SPDX-License-Identifier: MIT
package ru.govorun.keyboard.suggestions

/** Only an attested full-word spelling, and only one possible ё variant. Never an auto edit. */
internal fun manualYoChoice(surface: String, variants: Sequence<String>, allowed: (String) -> Boolean): String? {
    if (surface.length !in 2..32 || surface.none { it.lowercaseChar() == 'е' }) return null
    var choice: String? = null
    var literal = false
    for (word in variants) {
        if (word.length != surface.length) continue
        if (word.equals(surface, ignoreCase = true)) literal = true
        if (word.equals(surface, ignoreCase = true) || !allowed(word)) continue
        if (!surface.indices.all { index ->
                val from = surface[index].lowercaseChar(); val to = word[index].lowercaseChar()
                from == to || (from == 'е' && to == 'ё')
            }) continue
        if (choice != null && !choice.equals(word, ignoreCase = true)) return null
        choice = word
    }
    return choice.takeIf { literal }
}
