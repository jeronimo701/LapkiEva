// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import com.product.ui.SettingsLinkRow
import ru.govorun.keyboard.ui.KeyboardPreferences
import ru.govorun.keyboard.ui.SymbolDeck

@Composable
internal fun SymbolDeckSettings(prefs: SharedPreferences, save: (SharedPreferences.Editor.() -> Unit) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    var saved by remember { mutableStateOf(prefs.getString(SymbolDeck.PREF, null)) }
    val profile = KeyboardPreferences.profile(LocalConfiguration.current)
    val selected = SymbolDeck.read(saved, KeyboardPreferences.split(prefs, profile))
    SettingsLinkRow(title = "Раскладка ?123", summary = selected.title, onClick = { choosing = true })
    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text("Раскладка ?123") },
        text = { Column {
            Text("Положение цифр и знаков на первой странице. Не меняет цифровую клавиатуру в полях с числами.")
            for (mode in SymbolDeck.values()) TextButton(onClick = {
                save { putString(SymbolDeck.PREF, mode.id) }
                saved = mode.id
                choosing = false
            }) { Text((if (mode == selected) "✓ " else "") + mode.title) }
        } },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text("Закрыть") } },
    )
}
