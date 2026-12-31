// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.suggestions

import java.util.Locale

internal object TypedSafeRepair {
    private val alphabet = "абвгдежзийклмнопрстуфхцчшщъыьэюя"
    fun choose(surface: String, neighbors: List<Char?>, count: (String) -> Int, expired: () -> Boolean): String? {
        val raw = surface.lowercase(Locale.ROOT)
        if (raw.length !in 4..14 || surface.drop(1).any(Char::isUpperCase) || raw.any { it !in alphabet } || count(raw) > 0 || expired()) return null
        val ranked = mutableMapOf<String, Int>()
        fun add(word: String, score: Int) { if (score >= 10000) ranked[word] = maxOf(ranked[word] ?: 0, score) }
        for (i in raw.indices) {
            if (expired()) return null
            val n = neighbors.getOrNull(i) ?: continue
            if (n in alphabet && n != raw[i]) {
                val word = raw.replaceRange(i, i+1, n.toString())
                add(word, count(word))
            }
        }
        for (i in 1 until raw.length) {
            if (expired()) return null
            for (letter in alphabet) {
                val word = raw.substring(0,i) + letter + raw.substring(i)
                add(word, count(word) / 3)
            }
        }
        for (i in 2..raw.length-3) {
            if (expired()) return null
            val left = raw.substring(0,i); val right = raw.substring(i)
            val score = minOf(count(left), count(right))
            add("$left $right", score / 2)
        }
        val candidates = ranked.entries.sortedByDescending { it.value }
        val best = candidates.firstOrNull() ?: return null
        return best.key.takeIf { !expired() && (candidates.getOrNull(1)?.value ?: 0) * 5L < best.value }
    }
    fun completion(surface: String, candidates: List<Pair<String,Int>>, known: Boolean): String? {
        if (known || surface.length !in 3..20 || surface.drop(1).any(Char::isUpperCase)) return null
        val valid = candidates.filter { (word, _) -> word.length > surface.length && word.length <= surface.length + 4 && word.startsWith(surface, true) && word.all(Char::isLetter) }.sortedByDescending { it.second }
        val first = valid.firstOrNull() ?: return null
        return first.first.takeIf { first.second >= 30000 && (valid.getOrNull(1)?.second ?: 0) * 8L < first.second }
    }
}
