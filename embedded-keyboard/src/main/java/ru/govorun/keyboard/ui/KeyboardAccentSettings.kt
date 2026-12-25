// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.product.ui.SettingsCells
import com.product.ui.SettingsLinkRow
import ru.govorun.keyboard.Appearance
import ru.govorun.keyboard.KeyboardGeometry
import ru.govorun.keyboard.KeyboardIcons
import ru.govorun.keyboard.Palette

@Composable
internal fun KeyboardAccentSettings(
    mode: String,
    theme: String,
    contours: Boolean,
    keyDepth: Boolean,
    save: (SharedPreferences.Editor.() -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val prefs = Appearance.prefs(context)
    val palette = Appearance.palette(context, mode, theme)
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    SettingsCells(KeyboardAccentGroup.entries.size, title = "Акцентные клавиши") { index ->
        val group = KeyboardAccentGroup.entries[index]
        val color = remember(prefs, group, revision) { KeyboardAccentColor.read(prefs, group) }
        val shape = remember(prefs, group, revision) { KeyboardAccentShape.read(prefs, group) }
        SettingsLinkRow(
            title = group.label,
            summary = color.label + if (group == KeyboardAccentGroup.OTHER) "" else " · " + shape.label,
            onClick = { editing = group.name },
        )
    }

    editing?.let { name ->
        val group = KeyboardAccentGroup.entries.firstOrNull { it.name == name } ?: return@let
        var selectedColor by rememberSaveable(name) { mutableStateOf(KeyboardAccentColor.read(prefs, group).name) }
        var selectedShape by rememberSaveable(name) { mutableStateOf(KeyboardAccentShape.read(prefs, group).name) }
        var colorMenu by remember { mutableStateOf(false) }
        var shapeMenu by remember { mutableStateOf(false) }
        val currentColor = KeyboardAccentColor.valueOf(selectedColor)
        val currentShape = KeyboardAccentShape.valueOf(selectedShape)
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(group.label) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeyboardAccentPreview(theme, palette, group, currentColor, currentShape, contours, keyDepth)
                    Box {
                        OutlinedButton(onClick = { colorMenu = true }) { Text("Цвет: " + currentColor.label) }
                        DropdownMenu(expanded = colorMenu, onDismissRequest = { colorMenu = false }) {
                            KeyboardAccentColor.entries.forEach { color ->
                                DropdownMenuItem(
                                    leadingIcon = {
                                        AccentPreviewKey(palette, group, color, currentShape,
                                            modifier = Modifier.width(46.dp).height(36.dp))
                                    },
                                    text = { Text(color.label) },
                                    onClick = { selectedColor = color.name; colorMenu = false },
                                )
                            }
                        }
                    }
                    if (group != KeyboardAccentGroup.OTHER) Box {
                        OutlinedButton(onClick = { shapeMenu = true }) { Text("Форма: " + currentShape.label) }
                        DropdownMenu(expanded = shapeMenu, onDismissRequest = { shapeMenu = false }) {
                            KeyboardAccentShape.entries.forEach { shape ->
                                DropdownMenuItem(
                                    leadingIcon = {
                                        AccentPreviewKey(palette, group, currentColor, shape,
                                            modifier = Modifier.width(46.dp).height(36.dp))
                                    },
                                    text = { Text(shape.label) },
                                    onClick = { selectedShape = shape.name; shapeMenu = false },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    save {
                        if (currentColor == KeyboardAccentColor.THEME) remove(group.colorKey)
                        else putString(group.colorKey, selectedColor)
                        if (group != KeyboardAccentGroup.OTHER) {
                            if (currentShape == KeyboardAccentShape.DEFAULT) remove(group.shapeKey)
                            else putString(group.shapeKey, selectedShape)
                        }
                    }
                    revision++
                    editing = null
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun KeyboardAccentPreview(
    theme: String,
    palette: Palette,
    group: KeyboardAccentGroup,
    color: KeyboardAccentColor,
    shape: KeyboardAccentShape,
    contours: Boolean,
    keyDepth: Boolean,
) {
    val frame = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(frame).background(themeBrush(theme, palette))
            .semantics { contentDescription = "Предпросмотр: ${group.label}, ${color.label}, ${shape.label}" }
            .padding(horizontal = 10.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val corner = ordinaryKeyShape()
        for (label in listOf("А", "Б")) {
            Box(
                Modifier.width(36.dp).height(43.dp)
                    .background(if (contours) Color(palette.key) else Color.Transparent, corner),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = Color(Appearance.mix(palette.text, palette.key, .05f)), fontSize = 21.sp) }
        }
        AccentPreviewKey(palette, group, color, shape,
            modifier = Modifier.width(54.dp).height(43.dp),
            shadow = contours && keyDepth, contours = contours)
    }
}

@Composable
private fun ordinaryKeyShape(): RoundedCornerShape {
    val corner = KeyboardGeometry.keyCornerRadius(LocalContext.current.resources)
    return RoundedCornerShape(with(LocalDensity.current) { corner.toDp() })
}

@Composable
private fun AccentPreviewKey(
    palette: Palette,
    group: KeyboardAccentGroup,
    color: KeyboardAccentColor,
    overrideShape: KeyboardAccentShape,
    modifier: Modifier,
    shadow: Boolean = false,
    contours: Boolean = true,
) {
    val resources = LocalContext.current.resources
    val isEnter = group == KeyboardAccentGroup.ENTER
    val round = when (overrideShape) {
        KeyboardAccentShape.DEFAULT -> isEnter ||
            (group == KeyboardAccentGroup.SYMBOLS && !KeyboardGeometry.tabletRows(resources))
        KeyboardAccentShape.ROUND -> true
        KeyboardAccentShape.MATCH_KEYS -> false
    }
    val shape = if (round) RoundedCornerShape(percent = 50) else ordinaryKeyShape()
    val fill = color.argb ?: if (isEnter) palette.accent else palette.special
    val ink = color.argb?.let { KeyboardAccentKeys.ink(fill, palette.text) }
        ?: if (isEnter) palette.onAccent
        else if (group == KeyboardAccentGroup.SYMBOLS) Appearance.mix(palette.text, palette.key, .05f)
        else palette.text
    val visible = contours || isEnter || group == KeyboardAccentGroup.SYMBOLS ||
        color.argb != null || overrideShape != KeyboardAccentShape.DEFAULT
    Box(modifier, contentAlignment = Alignment.Center) {
        if (shadow && visible) Box(Modifier.matchParentSize().offset(y = 1.5.dp).background(Color(0x48000000), shape))
        if (visible) Box(Modifier.matchParentSize().background(Color(fill), shape))
        val icon = when (group) {
            KeyboardAccentGroup.ENTER -> KeyboardIcons.resource("↵")
            KeyboardAccentGroup.OTHER -> KeyboardIcons.resource("⌫")
            KeyboardAccentGroup.SYMBOLS -> null
        }
        if (icon == null) Text("?123", color = Color(ink), fontSize = 15.sp)
        else Icon(painterResource(icon), null, Modifier.size(24.dp), tint = Color(ink))
    }
}
