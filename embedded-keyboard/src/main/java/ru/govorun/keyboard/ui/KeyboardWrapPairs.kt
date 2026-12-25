// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import ru.govorun.keyboard.editor.SelectionWrapPolicy

internal data class WrapPair(val label: String, val prefix: String, val suffix: String, val enabled: Boolean = true) {
    val valid: Boolean get() = label.isNotBlank() && label.length <= 32 &&
        label.none(Char::isISOControl) && SelectionWrapPolicy.validPair(prefix, suffix)
}

internal object KeyboardWrapPairs {
    const val PREF = "fairy_selection_wrap_pairs_v1"
    private val tick = 96.toChar().toString()
    private val fence = tick.repeat(3)
    val defaults = listOf(
        WrapPair("«…»", "«", "»"), WrapPair("„…“", "„", "“"), WrapPair("“…”", "“", "”"),
        WrapPair("(...)", "(", ")"), WrapPair("[...]", "[", "]"), WrapPair("{...}", "{", "}"),
        WrapPair("‹…›", "‹", "›"), WrapPair(tick + "…" + tick, tick, tick),
        WrapPair(fence + " … " + fence, fence + "\n", "\n" + fence),
        WrapPair("**…**", "**", "**"), WrapPair("~…~", "~", "~"),
        WrapPair("<…>", "<", ">"), WrapPair("…", "\"","\""),
    )
    fun read(prefs: SharedPreferences): List<WrapPair> {
        val raw = prefs.getString(PREF, null) ?: return defaults
        return runCatching {
            val array = JSONArray(raw)
            require(array.length() <= SelectionWrapPolicy.MAX_PAIRS)
            (0 until array.length()).map {
                val item = array.getJSONObject(it)
                WrapPair(item.getString("label"), item.getString("prefix"), item.getString("suffix"),
                    item.optBoolean("enabled", true)).also { pair -> require(pair.valid) }
            }
        }.getOrElse { defaults }
    }
    fun write(prefs: SharedPreferences, pairs: List<WrapPair>) {
        require(pairs.size <= SelectionWrapPolicy.MAX_PAIRS && pairs.all { it.valid })
        val arr = JSONArray()
        pairs.forEach { arr.put(JSONObject().put("label", it.label).put("prefix", it.prefix)
            .put("suffix", it.suffix).put("enabled", it.enabled)) }
        prefs.edit().putString(PREF, arr.toString()).apply()
    }
}
