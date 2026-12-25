// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.product.ui.ProductDivider
import com.product.ui.SettingsSwitchRow
import ru.govorun.keyboard.editor.SelectionWrapPolicy

@Composable
internal fun KeyboardWrapSettings(prefs: SharedPreferences) {
    var pairs by remember { mutableStateOf(KeyboardWrapPairs.read(prefs)) }
    var editor by remember { mutableStateOf<Int?>(null) }
    var remove by remember { mutableStateOf<Int?>(null) }
    fun save(updated: List<WrapPair>) { KeyboardWrapPairs.write(prefs, updated); pairs = updated }
    Text("При выделении текста в верхней панели появятся включённые пары в указанном порядке.",
        style = MaterialTheme.typography.bodySmall)
    pairs.forEachIndexed { index, pair ->
        key(index, pair.label, pair.prefix, pair.suffix) {
            Column(Modifier.fillMaxWidth()) {
                SettingsSwitchRow(title = pair.label, checked = pair.enabled,
                    onCheckedChange = { value -> save(pairs.toMutableList().apply { set(index, pair.copy(enabled = value)) }) })
                Text(pair.prefix.replace("\n", "↵") + " … " + pair.suffix.replace("\n", "↵"),
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = index > 0, onClick = {
                        save(pairs.toMutableList().apply { add(index - 1, removeAt(index)) })
                    }) { Text("↑") }
                    TextButton(enabled = index < pairs.lastIndex, onClick = {
                        save(pairs.toMutableList().apply { add(index + 1, removeAt(index)) })
                    }) { Text("↓") }
                    TextButton(onClick = { editor = index }) { Text("Править") }
                    TextButton(onClick = { remove = index }) { Text("Удалить") }
                }
            }
            ProductDivider()
        }
    }
    TextButton(enabled = pairs.size < SelectionWrapPolicy.MAX_PAIRS, onClick = { editor = -1 }) {
        Text("+ Своя пара")
    }
    editor?.let { index ->
        val old = pairs.getOrNull(index) ?: WrapPair("", "", "")
        var label by remember(index) { mutableStateOf(old.label) }
        var prefix by remember(index) { mutableStateOf(old.prefix) }
        var suffix by remember(index) { mutableStateOf(old.suffix) }
        val item = WrapPair(label.trim(), prefix, suffix, old.enabled)
        AlertDialog(onDismissRequest = { editor = null }, title = { Text("Пара обрамления") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(label, { if (it.length <= 32) label = it },
                    label = { Text("Название на панели") }, singleLine = true)
                OutlinedTextField(prefix, { if (it.length <= SelectionWrapPolicy.MAX_PART) prefix = it },
                    label = { Text("Перед текстом") }, maxLines = 3)
                OutlinedTextField(suffix, { if (it.length <= SelectionWrapPolicy.MAX_PART) suffix = it },
                    label = { Text("После текста") }, maxLines = 3)
                Text("Можно использовать перенос строки. Сам выбранный текст не меняется.",
                    style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { TextButton(enabled = item.valid, onClick = {
                save(pairs.toMutableList().apply { if (index < 0) add(item) else set(index, item) }); editor = null
            }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { editor = null }) { Text("Отмена") } })
    }
    remove?.let { index ->
        AlertDialog(onDismissRequest = { remove = null }, title = { Text("Удалить пару?") },
            text = { Text(pairs.getOrNull(index)?.label.orEmpty()) },
            confirmButton = { TextButton(onClick = {
                if (index in pairs.indices) save(pairs.toMutableList().apply { removeAt(index) })
                remove = null
            }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("Отмена") } })
    }
    var reset by remember { mutableStateOf(false) }
    TextButton(onClick = { reset = true }) { Text("Восстановить стандартные пары") }
    if (reset) AlertDialog(onDismissRequest = { reset = false }, title = { Text("Восстановить стандартные пары?") },
        text = { Text("Ваш список будет заменён стандартным.") },
        confirmButton = { TextButton(onClick = { save(KeyboardWrapPairs.defaults); reset = false }) { Text("Восстановить") } },
        dismissButton = { TextButton(onClick = { reset = false }) { Text("Отмена") } })
}
