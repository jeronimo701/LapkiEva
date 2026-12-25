// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.UUID

@Composable
internal fun LowerToolsEditor(preset: LowerTools, slots: List<LowerSlot>, save: (List<LowerSlot>) -> Unit) {
    var editingId by rememberSaveable(preset) { mutableStateOf<String?>(null) }
    var adding by rememberSaveable(preset) { mutableStateOf(false) }
    var text by rememberSaveable(preset) { mutableStateOf("") }
    if (preset == LowerTools.OFF) return
    if (slots.isNotEmpty()) KeyboardReorderRows(
        slots, title = "Порядок кнопок", label = { it.label },
        move = { from, to -> save(LowerToolsLayout.move(slots, from, to)) },
    ) { slot, modifier, handle ->
        Row(modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
                Text(slot.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(slot.description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (preset == LowerTools.CUSTOM) TextButton(onClick = { text = slot.text; editingId = slot.id }) {
                Text("Изменить")
            }
            TextButton(onClick = { save(slots.filterNot { it.id == slot.id }) }) { Text("Убрать") }
            handle()
        }
    }
    if (preset == LowerTools.CUSTOM && LowerAction.entries.any { LowerToolsLayout.canAdd(slots, it) }) {
        TextButton(onClick = { text = ""; adding = true }) { Text("Добавить команду, текст или промежуток") }
    }
    val defaults = LowerToolsLayout.defaults(preset)
    if (defaults.isNotEmpty() && defaults != slots) {
        val missing = defaults.filter { slot -> slots.none { it.id == slot.id } }
        for (slot in missing) {
            TextButton(onClick = { save(slots + slot) }) { Text("Вернуть: " + slot.label) }
        }
        TextButton(onClick = { save(defaults) }) { Text("Сбросить порядок пресета") }
    }
    if (adding || editingId != null) {
        val edit = slots.firstOrNull { it.id == editingId }
        var action by rememberSaveable(preset, adding, editingId) {
            mutableStateOf(edit?.action?.name ?: LowerAction.TEXT.name)
        }
        var choose by rememberSaveable(preset, adding, editingId) { mutableStateOf(false) }
        var chooseWidth by rememberSaveable(preset, adding, editingId) { mutableStateOf(false) }
        var gap by rememberSaveable(preset, adding, editingId) { mutableIntStateOf(edit?.gapUnits ?: 2) }
        val selected = LowerAction.valueOf(action)
        val others = slots.filterNot { it.id == editingId }
        val dismiss = { adding = false; editingId = null }
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(if (adding) "Новая кнопка" else "Настроить кнопку") },
            text = {
                Column {
                    Box {
                        TextButton(onClick = { choose = true }) { Text(selected.nameInSettings + " ▾") }
                        DropdownMenu(expanded = choose, onDismissRequest = { choose = false }) {
                            for (item in LowerAction.entries) DropdownMenuItem(
                                text = { Text(item.nameInSettings) },
                                enabled = LowerToolsLayout.canAdd(others, item),
                                onClick = { action = item.name; choose = false },
                            )
                        }
                    }
                    if (selected == LowerAction.SPACER) Box {
                        TextButton(onClick = { chooseWidth = true }) {
                            Text("Ширина: " + LowerToolsLayout.gapLabels.getValue(gap))
                        }
                        DropdownMenu(expanded = chooseWidth, onDismissRequest = { chooseWidth = false }) {
                            for ((size, label) in LowerToolsLayout.gapLabels) DropdownMenuItem(
                                text = { Text(label.replaceFirstChar { it.uppercase() }) },
                                onClick = { gap = size; chooseWidth = false },
                            )
                        }
                    }
                    if (selected == LowerAction.TEXT) OutlinedTextField(
                        value = text, onValueChange = { if (it.length <= 32) text = it },
                        label = { Text("Символ или текст") }, placeholder = { Text("... или =)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                val available = (adding || edit != null) && LowerToolsLayout.canAdd(others, selected)
                TextButton(enabled = available && (selected != LowerAction.TEXT || LowerToolsLayout.validText(text)),
                    onClick = {
                        val next = LowerSlot(edit?.id ?: UUID.randomUUID().toString(), selected,
                            if (selected == LowerAction.TEXT) text else "", gap)
                        save(if (edit == null) slots + next else slots.map { if (it.id == edit.id) next else it })
                        dismiss()
                    }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text("Отмена") } },
        )
    }
}
