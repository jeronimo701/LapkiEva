// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.editor

private val lastShortcutWord = Regex("""[\p{L}\p{N}_]+$""")

private val caseOverride = Regex("[\\t \\u00A0]+\\[Aa\\]$")
internal fun fairyShortcut(prefix: CharSequence, offset: Int, config: String,
    caseSensitive: Boolean = false): Pair<String, String>? {
    val match = lastShortcutWord.find(prefix) ?: return null
    if (match.value.length > 30 || (match.range.first == 0 && offset > 0)) return null
    val source = match.value
    val result = config.lineSequence().mapNotNull { row ->
        if (row.trimStart().startsWith("#")) return@mapNotNull null
        val separator = row.indexOf('→')
        if (separator <= 0) return@mapNotNull null
        val alias = row.substring(0, separator).trim()
        val rhs = row.substring(separator + 1).trim()
        val marker = caseOverride.find(rhs)
        val effectiveCase = caseSensitive xor (marker != null)
        if (!alias.equals(source, ignoreCase = !effectiveCase)) return@mapNotNull null
        val value = if (marker == null) rhs else rhs.substring(0, marker.range.first).trimEnd()
        value.takeIf { it.length in 1..120 }
    }.firstOrNull() ?: return null
    return source to result
}
