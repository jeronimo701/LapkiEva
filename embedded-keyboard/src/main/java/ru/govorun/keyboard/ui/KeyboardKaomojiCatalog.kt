// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.content.res.AssetManager

internal data class KaomojiItem(val index: Int, val text: String)
internal data class KaomojiGroup(val title: String, val items: List<KaomojiItem>)
internal class KeyboardKaomojiCatalog private constructor(val groups: List<KaomojiGroup>, val items: List<KaomojiItem>) {
    companion object {
        private var cached: KeyboardKaomojiCatalog? = null
        @Synchronized fun load(assets: AssetManager): KeyboardKaomojiCatalog = cached ?: run {
            val grouped = linkedMapOf<String, MutableList<KaomojiItem>>()
            val items = mutableListOf<KaomojiItem>()
            val seen = hashSetOf<String>()
            // Unlike emoji single-glyph filtering, a kaomoji contains multiple text glyphs.
            assets.open("keyboard/kaomoji.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (line in lines) {
                    val fields = line.split('\t', limit = 2)
                    if (fields.size != 2 || fields[0].isBlank() || fields[1].isBlank() || !seen.add(fields[1])) continue
                    val item = KaomojiItem(items.size, fields[1])
                    grouped.getOrPut(fields[0]) { mutableListOf() }.add(item)
                    items.add(item)
                }
            }
            KeyboardKaomojiCatalog(grouped.map { KaomojiGroup(it.key, it.value.toList()) }, items.toList()).also { cached = it }
        }
    }
}
