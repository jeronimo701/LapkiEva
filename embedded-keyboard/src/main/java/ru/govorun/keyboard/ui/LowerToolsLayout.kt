// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import org.json.JSONArray
import org.json.JSONObject

internal enum class LowerAction(val caption: String, val nameInSettings: String) {
    LEFT("←", "Курсор влево"), UP("↑", "Курсор вверх"), DOWN("↓", "Курсор вниз"),
    RIGHT("→", "Курсор вправо"), ALL("Выделить всё", "Выделить весь текст"),
    COPY("Копировать", "Копировать выделение"), PASTE("Вставить", "Вставить из буфера обмена"),
    TEXT("", "Вставить символ или короткий текст");
}

internal data class LowerSlot(val id: String, val action: LowerAction, val text: String = "") {
    val label get() = if (action == LowerAction.TEXT) text else action.caption
    val description get() = if (action == LowerAction.TEXT) "Вставить: " + text else action.nameInSettings
}

internal object LowerToolsLayout {
    const val MAX_BUTTONS = 5
    fun validText(value: String) = value.length in 1..32 && value.isNotBlank() &&
        value.none { Character.isISOControl(it) }
    fun key(preset: LowerTools) = LowerTools.PREF + "_slots_" + preset.name
    fun isPreference(key: String?) = key == LowerToolsAlignment.PREF ||
        key == LowerTools.PREF || key?.startsWith(LowerTools.PREF + "_slots_") == true

    fun defaults(preset: LowerTools) = when (preset) {
        LowerTools.ARROWS -> listOf(LowerAction.LEFT, LowerAction.UP, LowerAction.DOWN, LowerAction.RIGHT)
        LowerTools.CLIPBOARD -> listOf(LowerAction.ALL, LowerAction.COPY, LowerAction.PASTE)
        LowerTools.OFF, LowerTools.CUSTOM -> emptyList()
    }.map { LowerSlot(it.name, it) }

    fun read(preset: LowerTools, raw: String?): List<LowerSlot> {
        if (preset == LowerTools.OFF) return emptyList()
        if (raw == null || raw.length > 4096) return defaults(preset)
        return try {
            val slots = JSONArray(raw)
            (0 until minOf(slots.length(), MAX_BUTTONS)).mapNotNull { i ->
                val entry = slots.optJSONObject(i) ?: return@mapNotNull null
                val id = entry.optString("id")
                val action = LowerAction.entries.find { it.name == entry.optString("action") } ?: return@mapNotNull null
                val value = entry.optString("text")
                if (id.length !in 1..48 || (action == LowerAction.TEXT &&
                    (preset != LowerTools.CUSTOM || !validText(value))) ||
                    (preset != LowerTools.CUSTOM && action !in defaults(preset).map { it.action })) null
                else LowerSlot(id, action, if (action == LowerAction.TEXT) value else "")
            }.distinctBy { it.id }
        } catch (_: org.json.JSONException) {
            defaults(preset)
        }
    }

    fun write(slots: List<LowerSlot>) = JSONArray().apply {
        slots.take(MAX_BUTTONS).forEach { slot ->
            put(JSONObject().put("id", slot.id).put("action", slot.action.name).put("text", slot.text))
        }
    }.toString()

    fun move(items: List<LowerSlot>, from: Int, to: Int) =
        if (from == to || from !in items.indices || to !in items.indices) items
        else items.toMutableList().apply { add(to, removeAt(from)) }.toList()
}
