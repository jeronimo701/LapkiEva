// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.content.SharedPreferences
import android.graphics.Color
import androidx.core.graphics.ColorUtils

internal enum class KeyboardAccentGroup(val label: String) {
    ENTER("Enter"), SYMBOLS("?123"), OTHER("Другие служебные клавиши");
    val colorKey: String get() = "lapki_accent_color_" + name
    val shapeKey: String get() = "lapki_accent_shape_" + name
}

internal enum class KeyboardAccentColor(val label: String, val argb: Int?) {
    THEME("Из темы", null),
    LAVENDER("Лаванда", 0xffc7b1f5.toInt()),
    INDIGO("Индиго", 0xff4b428f.toInt()),
    MINT("Мята", 0xff85c9b0.toInt()),
    BLUE("Синий", 0xff39689b.toInt()),
    AMBER("Янтарь", 0xffe6ae55.toInt()),
    CRIMSON("Бордовый", 0xff873451.toInt()),
    GRAPHITE("Графит", 0xff464953.toInt());

    companion object {
        fun read(prefs: SharedPreferences, group: KeyboardAccentGroup): KeyboardAccentColor =
            entries.firstOrNull { it.name == prefs.getString(group.colorKey, null) } ?: THEME
    }
}

internal enum class KeyboardAccentShape(val label: String) {
    DEFAULT("Как сейчас"), ROUND("Круглая"), MATCH_KEYS("Как у остальных клавиш");

    companion object {
        fun read(prefs: SharedPreferences, group: KeyboardAccentGroup): KeyboardAccentShape =
            entries.firstOrNull { it.name == prefs.getString(group.shapeKey, null) } ?: DEFAULT
    }
}

internal object KeyboardAccentKeys {
    val preferenceKeys = KeyboardAccentGroup.entries.flatMap { group ->
        if (group == KeyboardAccentGroup.OTHER) listOf(group.colorKey) else listOf(group.colorKey, group.shapeKey)
    }

    /** Keep theme ink when readable; otherwise use the higher-contrast extreme. */
    fun ink(fill: Int, preferred: Int): Int {
        if (Color.alpha(preferred) == 255 && ColorUtils.calculateContrast(preferred, fill) >= 4.5) return preferred
        return if (ColorUtils.calculateContrast(Color.BLACK, fill) >= ColorUtils.calculateContrast(Color.WHITE, fill))
            Color.BLACK else Color.WHITE
    }
}
