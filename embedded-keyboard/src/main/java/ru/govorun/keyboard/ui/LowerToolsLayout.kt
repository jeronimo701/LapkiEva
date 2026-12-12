// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import org.json.JSONArray
import org.json.JSONObject

internal enum class LowerAction(val caption: String, val nameInSettings: String) {
    LEFT("←", "Курсор влево"), UP("↑", "Курсор вверх"), DOWN("↓", "Курсор вниз"),
    RIGHT("→", "Курсор вправо"), ALL("Выделить всё", "Выделить весь текст"),
    CUT("Вырезать", "Вырезать выделение"), COPY("Копировать", "Копировать выделение"), PASTE("Вставить", "Вставить из буфера обмена"),
    TEXT("", "Вставить символ или короткий текст"), SPACER("Промежуток", "Пустое место между кнопками");
}

internal data class LowerSlot(val id: String, val action: LowerAction, val text: String = "", val gapUnits: Int = 2) {
    val label get() = if (action == LowerAction.TEXT) text else action.caption
    val description get() = when (action) {
        LowerAction.TEXT -> "Вставить: " + text
        LowerAction.SPACER -> "Ширина: " + LowerToolsLayout.gapLabels.getValue(gapUnits)
        else -> action.nameInSettings
    }
    val layoutUnits get() = if (action == LowerAction.SPACER) gapUnits else LowerToolsGeometry.BUTTON_UNITS
}

internal object LowerToolsLayout {
    const val MAX_BUTTONS = 5
    const val MAX_GAPS = 3
    private const val MAX_SLOTS = MAX_BUTTONS + MAX_GAPS
    private const val CUT_LAYOUT_VERSION = "cutLayoutVersion"
    val gapLabels = linkedMapOf(2 to "узкая", 4 to "обычная", 6 to "широкая")
    fun canAdd(slots: List<LowerSlot>, action: LowerAction): Boolean =
        if (action == LowerAction.SPACER) slots.count { it.action == action } < MAX_GAPS
        else slots.count { it.action != LowerAction.SPACER } < MAX_BUTTONS
    fun validText(value: String) = value.length in 1..32 && value.isNotBlank() &&
        value.none { Character.isISOControl(it) }
    fun key(preset: LowerTools) = LowerTools.PREF + "_slots_" + preset.name
    fun isPreference(key: String?) = key == LowerToolsAlignment.PREF ||
        key == LowerTools.PREF || key?.startsWith(LowerTools.PREF + "_slots_") == true

    fun defaults(preset: LowerTools) = when (preset) {
        LowerTools.ARROWS -> listOf(LowerAction.LEFT, LowerAction.UP, LowerAction.DOWN, LowerAction.RIGHT)
        LowerTools.CLIPBOARD -> listOf(LowerAction.ALL, LowerAction.CUT, LowerAction.COPY, LowerAction.PASTE)
        LowerTools.OFF, LowerTools.CUSTOM -> emptyList()
    }.map { LowerSlot(it.name, it) }

    fun read(preset: LowerTools, raw: String?): List<LowerSlot> {
        if (preset == LowerTools.OFF) return emptyList()
        if (raw == null || raw.length > 4096) return defaults(preset)
        return try {
            val slots = JSONArray(raw)
            val parsed = (0 until minOf(slots.length(), MAX_SLOTS)).mapNotNull { i ->
                val entry = slots.optJSONObject(i) ?: return@mapNotNull null
                val id = entry.optString("id")
                val action = LowerAction.entries.find { it.name == entry.optString("action") } ?: return@mapNotNull null
                val value = entry.optString("text")
                if (id.length !in 1..48 || (action == LowerAction.TEXT &&
                    (preset != LowerTools.CUSTOM || !validText(value))) ||
                    (preset != LowerTools.CUSTOM && action !in defaults(preset).map { it.action })) null
                else LowerSlot(id, action, if (action == LowerAction.TEXT) value else "",
                    entry.optInt("gapUnits", 2).takeIf { it in gapLabels } ?: 2)
            }.distinctBy { it.id }.fold(mutableListOf<LowerSlot>()) { accepted, slot ->
                if (canAdd(accepted, slot.action)) accepted.add(slot)
                accepted
            }
            // Legacy built-in panels gain Cut once, without reordering or deleting old buttons.
            // New saves preserve a deliberate removal, and the user's custom panel never changes.
            if (preset == LowerTools.CLIPBOARD &&
                slots.optJSONObject(0)?.optInt(CUT_LAYOUT_VERSION, 0) != 1 &&
                parsed.none { it.action == LowerAction.CUT } && canAdd(parsed, LowerAction.CUT)) {
                val copy = parsed.indexOfFirst { it.action == LowerAction.COPY }
                if (copy >= 0) parsed.add(copy, LowerSlot(LowerAction.CUT.name, LowerAction.CUT))
            }
            parsed
        } catch (_: org.json.JSONException) {
            defaults(preset)
        }
    }

    fun write(slots: List<LowerSlot>) = JSONArray().apply {
        slots.take(MAX_SLOTS).forEachIndexed { index, slot ->
            put(JSONObject().put("id", slot.id).put("action", slot.action.name).put("text", slot.text)
                .apply {
                    if (index == 0) put(CUT_LAYOUT_VERSION, 1)
                    if (slot.action == LowerAction.SPACER) put("gapUnits", slot.gapUnits)
                })
        }
    }.toString()

    fun move(items: List<LowerSlot>, from: Int, to: Int) =
        if (from == to || from !in items.indices || to !in items.indices) items
        else items.toMutableList().apply { add(to, removeAt(from)) }.toList()
}
