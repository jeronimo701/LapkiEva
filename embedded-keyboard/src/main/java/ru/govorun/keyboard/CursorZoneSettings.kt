// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ru.govorun.keyboard.editor.CursorZones
import kotlin.math.roundToInt

@Composable
internal fun CursorZoneSettings() {
    val context = LocalContext.current
    val prefs = remember(context) { Appearance.prefs(context) }
    var edge by remember(prefs) { mutableIntStateOf(prefs.getInt(CursorZones.EDGE, 15).coerceIn(8, 28)) }
    var seam by remember(prefs) { mutableIntStateOf(prefs.getInt(CursorZones.SEAM, 30).coerceIn(10, 65)) }
    var gap by remember(prefs) { mutableIntStateOf(prefs.getInt(CursorZones.GAP, 5).coerceIn(0, 16)) }
    val zones = CursorZones(edge, seam, gap)
    val yellow = Color(0xFFEAC044)
    val red = Color(0xFFD76767)
    val blue = Color(0xFF66A9DF)
    val green = Color(0xFF6FB888)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text("Зоны курсора", style = MaterialTheme.typography.titleSmall)
        Text("Удерживай пробел и веди палец, не отрывая его. В боковых зонах достаточно держать палец.",
            style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Canvas(Modifier.fillMaxWidth().height(78.dp)) {
            val rowScale = size.height / 2f
            val seamY = size.height - (1f + zones.seamFraction) * rowScale
            val gapX = zones.halfGap * size.width
            val gapY = zones.halfGap * rowScale
            val left = zones.edgeFraction * size.width
            val right = size.width - left
            drawRect(red, Offset(left + gapX, 0f), Size(right - left - 2 * gapX, seamY - gapY))
            drawRect(yellow, Offset(left + gapX, seamY + gapY),
                Size(right - left - 2 * gapX, size.height - seamY - gapY))
            for (x in listOf(0f, right + gapX)) {
                drawRect(green, Offset(x, 0f), Size(left - gapX, seamY - gapY))
                drawRect(blue, Offset(x, seamY + gapY), Size(left - gapX, size.height - seamY - gapY))
            }
        }
        Text("Жёлтый: курсор · Красный: выделение · Синий: автопрокрутка курсора · Зелёный: автопрокрутка с выделением",
            style = MaterialTheme.typography.bodySmall)
        ZoneSlider("Ширина боковых зон", edge, 8..28, { edge = it }) {
            prefs.edit().putInt(CursorZones.EDGE, edge).apply()
        }
        ZoneSlider("Граница выделения над пробелом", seam, 10..65, { seam = it }) {
            prefs.edit().putInt(CursorZones.SEAM, seam).apply()
        }
        ZoneSlider("Зазор между зонами", gap, 0..16, { gap = it }) {
            prefs.edit().putInt(CursorZones.GAP, gap).apply()
        }
        TextButton(onClick = {
            edge = 15; seam = 30; gap = 5
            prefs.edit().putInt(CursorZones.EDGE, edge).putInt(CursorZones.SEAM, seam)
                .putInt(CursorZones.GAP, gap).apply()
        }) { Text("Сбросить зоны") }
    }
}

@Composable
private fun ZoneSlider(label: String, value: Int, limits: IntRange, update: (Int) -> Unit, save: () -> Unit) {
    Text("$label: $value%", style = MaterialTheme.typography.bodyMedium)
    Slider(value = value.toFloat(), onValueChange = { update(it.roundToInt()) },
        valueRange = limits.first.toFloat()..limits.last.toFloat(), onValueChangeFinished = save)
}
