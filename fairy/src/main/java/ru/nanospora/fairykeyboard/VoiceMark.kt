// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.ListItem
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.product.ui.SettingsLinkRow
import com.product.ui.SettingsSection
import ru.govorun.keyboard.Appearance

internal enum class VoiceMark(val title: String, val light: Int, val dark: Int = light) {
    MICROPHONE("Микрофон", R.drawable.fairy_voice_mic),
    WINGS("Крылья", R.drawable.fairy_voice_wings),
    CAT("Котик", R.drawable.fairy_voice_cat),
    FAIRY("Феечка", R.drawable.fairy_voice_fairy_light, R.drawable.fairy_voice_fairy_dark),
    RETRO("Ретро", R.drawable.fairy_voice_retro_light, R.drawable.fairy_voice_retro_dark),
    FAIRY_OUTLINE("Феечка · контур", R.drawable.fairy_voice_fairy_outline),
    RETRO_OUTLINE("Ретро · контур", R.drawable.fairy_voice_retro_outline),
    PURPLE("Фиолетовая феечка", R.drawable.fairy_voice_purple),
    PURPLE_OUTLINE("Фиолетовая феечка · контур", R.drawable.fairy_voice_purple_outline);

    val colored get() = light != dark || this == PURPLE
    val gentleBlink get() = this == PURPLE || this == PURPLE_OUTLINE
    fun idleFrame(darkTheme: Boolean) = when (this) {
        FAIRY -> if (darkTheme) R.drawable.fairy_voice_fairy_dark_flap else R.drawable.fairy_voice_fairy_light_flap
        RETRO -> if (darkTheme) R.drawable.fairy_voice_retro_dark_flap else R.drawable.fairy_voice_retro_light_flap
        FAIRY_OUTLINE -> R.drawable.fairy_voice_fairy_outline_flap
        RETRO_OUTLINE -> R.drawable.fairy_voice_retro_outline_flap
        PURPLE -> R.drawable.fairy_voice_purple_blink
        PURPLE_OUTLINE -> R.drawable.fairy_voice_purple_outline_blink
        else -> 0
    }
    fun drawable(darkTheme: Boolean) = if (darkTheme) dark else light

    companion object {
        private const val KEY = "fairy_voice_mark"
        fun load(context: Context): VoiceMark {
            val stored = Appearance.prefs(context).getString(KEY, null)
            return entries.firstOrNull { it.name == stored } ?: MICROPHONE
        }
        fun save(context: Context, mark: VoiceMark) =
            Appearance.prefs(context).edit().putString(KEY, mark.name).apply()
    }
}

@Composable internal fun VoiceMarkSettings() {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    var selected by remember { mutableStateOf(VoiceMark.load(context)) }
    var show by remember { mutableStateOf(false) }
    SettingsSection(title = "Диктовка") {
        SettingsLinkRow(title = "Значок диктовки", summary = selected.title, onClick = { show = true })
    }
    if (show) AlertDialog(
        onDismissRequest = { show = false },
        title = { Text("Значок диктовки") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                VoiceMark.entries.forEach { mark ->
                    ListItem(
                        modifier = Modifier.selectable(
                            selected = mark == selected, role = Role.RadioButton,
                            onClick = { VoiceMark.save(context, mark); selected = mark; show = false },
                        ),
                        headlineContent = { Text(mark.title) },
                        leadingContent = {
                            Icon(painterResource(mark.drawable(dark)), contentDescription = null,
                                tint = if (mark.colored) Color.Unspecified else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.requiredSize(26.dp))
                        },
                        trailingContent = { RadioButton(selected = mark == selected, onClick = null) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { show = false }) { Text("Закрыть") } },
    )
}
