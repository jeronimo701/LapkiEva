// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.product.ui.SettingsLinkRow
import com.product.ui.SettingsOperationButton
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import ru.govorun.keyboard.TextImprovementResult
import ru.govorun.keyboard.TextImprovementStatus

/** Explicit local synthetic diagnostic. No editor data, no package downloads and no change to user preferences. */
internal object MlKitBenchmarkSamples {
    const val SHORT = "Добрый день, коллеги! Я проверил устройство. Оно работает нормально, но иногда теряет соединение."
    val LONG = """
        В небольшой мастерской инженер Анна и её коллега Максим проверяли устройство для удалённого наблюдения. Она заметила, что индикатор перестаёт мигать, хотя сервер продолжает отвечать на запросы. Он сначала решил, что дело в самом индикаторе, но потом увидел, что после перезапуска соединение восстанавливается. Они записали наблюдения и договорились не менять несколько параметров одновременно, чтобы понять, какая именно настройка влияет на результат.

        На следующий день Анна повторила проверку на другом компьютере. Она отключила автоматическое обновление только в тестовом профиле, запустила приложение и дождалась появления обычного рабочего окна. В этот момент Максим проверял сеть. Он увидел, что сообщения приходят в правильном порядке, даже когда окно приложения свёрнуто. Если пользователь выбирает другую папку, предыдущая операция должна завершиться корректно, а не повторяться с начала. Это особенно важно для больших файлов: повторная загрузка занимает время и расходует трафик.

        Затем коллеги сравнили два способа обработки текста. Первый способ последовательно переводит небольшие фрагменты, второй передаёт длинный текст целиком. Для короткой фразы разница может оказаться почти незаметной. Однако в длинном рассказе местоимение может относиться к человеку, о котором говорится в предыдущем абзаце. Если переводчик не видит этого абзаца, выражение становится двусмысленным. Анна попросила не удалять разделители абзацев и не менять имена людей, а Максим добавил, что в технической документации нужно особенно внимательно проверять отрицания и последовательность действий.

        Они подготовили один и тот же текст и решили выполнить испытание без подключения к облачному переводчику. Сначала необходимо убедиться, что нужный языковой пакет уже установлен. Затем следует записать время от запуска перевода до готового результата. После этого нужно прочитать полученный текст и проверить, сохранились ли смысл, абзацы и связь между предложениями. Если перевод не удался, исходный текст должен оставаться доступным. Никто не должен автоматически выбирать другой движок или повторно отправлять документ через сеть.

        В конце работы Анна прочитала обе версии. Она предпочла ту, где яснее указано, кто именно заметил ошибку и почему коллеги приняли решение. Максим предложил сохранить обе версии для сравнения. Вместе они составили отчёт, который можно передать другому инженеру, не раскрывая содержимое личных сообщений или рабочих документов. Такой подход позволяет оценить не только скорость, но и пригодность перевода для повседневного общения.
    """.trimIndent()
}

private data class MlKitBenchCase(val title: String, val input: String, val split: Boolean)
private data class MlKitBenchResult(val title: String, val input: String, val split: Boolean,
    val elapsed: Long, val calls: Int, val status: String, val output: String?, val timings:List<EvaTranslatorBridge.Timing>) {
    fun summary():String=buildString {
        append("$title: $status, ${elapsed} мс, вызовов IPC: $calls, ${input.length} симв.")
        if(timings.isNotEmpty()){
            append(" · IPC roundtrip ${timings.sumOf{it.ipcMs}} мс")
            if(timings.all{it.serviceMs!=null})append(" · service ${timings.sumOf{it.serviceMs!!}} мс · IPC overhead ${timings.sumOf{TranslatorBridgePolicy.overhead(it.ipcMs,it.serviceMs!!)}} мс")
            else append(" · service/overhead не сообщены")
            if(timings.all{it.inferenceMs!=null})append(" · inference ${timings.sumOf{it.inferenceMs!!}} мс")
            else append(" · inference не сообщён")
            val cold=timings.mapNotNull{it.cold}
            if(cold.size==timings.size)append(" · cold calls ${cold.count{it}}") else append(" · cold не подтверждён")
        }
    }
}

private suspend fun runMlKitBenchmarkCase(context: Context, sample: MlKitBenchCase): MlKitBenchResult {
    var calls = 0
    val timings=mutableListOf<EvaTranslatorBridge.Timing>()
    val start = SystemClock.elapsedRealtime()
    val result = withTimeoutOrNull(120_000L) {
        suspendCancellableCoroutine<TextImprovementResult> { continuation ->
            val stop = LapkiTranslation.translate(context, sample.input, "RU_TO_EN",
                progress = { index, _ -> calls = index }, splitOverride = sample.split, timing={timings.add(it)}) { translated ->
                if (continuation.isActive) continuation.resume(translated)
            }
            continuation.invokeOnCancellation { stop() }
        }
    }
    val label = when (result?.status) {
        TextImprovementStatus.OK -> "Готово"
        TextImprovementStatus.UNCHANGED -> "Без изменений"
        TextImprovementStatus.UNAVAILABLE -> "Нет пакета"
        TextImprovementStatus.TOO_LONG -> "Слишком длинный текст"
        null -> "Тайм-аут"
        else -> "Не прошёл проверку/ошибка компонента"
    }
    return MlKitBenchResult(sample.title, sample.input, sample.split, SystemClock.elapsedRealtime() - start,
        calls, label, result?.text, timings.toList())
}

@Composable internal fun MlKitBenchmarkSettings(context: Context, ready: Boolean, provider:TranslatorBridgePolicy.Provider) {
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    var phase by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MlKitBenchResult>>(emptyList()) }
    var reportOpen by remember { mutableStateOf(false) }
    val running = job != null
    val report = remember(results,provider) {
        buildString {
            appendLine("Лапки Евы 1.1.23 — ${provider.label}, RU→EN")
            appendLine("Устройство: ${Build.MANUFACTURER} ${Build.MODEL}; Android ${Build.VERSION.RELEASE}")
            appendLine("Общее время включает проверку пакета, IPC и обработку. Те же 5 испытаний: первый запрос (cold только если подтверждён компонентом), затем 4 повторных. Service/inference/overhead указаны только когда компонент сообщил измерение. Качество оцените по тексту.")
            appendLine("Powered by Google Translate")
            for (item in results) {
                appendLine(); appendLine(item.summary()); appendLine(item.output ?: "Результат не получен; исходный текст не изменён.")
            }
            appendLine(); appendLine("Короткий исходник:");appendLine(MlKitBenchmarkSamples.SHORT)
            appendLine(); appendLine("Длинный исходник:");appendLine(MlKitBenchmarkSamples.LONG)
        }
    }
    SettingsOperationButton(title = if (running) "Отменить тест Переводчика" else "Проверка переводчика (1.1.23)",
        summary = if (running) phase else "Короткий и длинный текст, с разбивкой и целиком. Отдельный локальный тест на готовом языковом пакете, без изменения настроек.",
        enabled = running || ready, onClick = {
            if (running) { job?.cancel(); phase = "Отменено" }
            else {
                results = emptyList()
                job = scope.launch(start = CoroutineStart.LAZY) {
                    try {
                        val cases = listOf(
                            MlKitBenchCase("Прогрев (короткий)", MlKitBenchmarkSamples.SHORT, true),
                            MlKitBenchCase("Короткий, с разбивкой", MlKitBenchmarkSamples.SHORT, true),
                            MlKitBenchCase("Короткий, целиком", MlKitBenchmarkSamples.SHORT, false),
                            MlKitBenchCase("Длинный, целиком", MlKitBenchmarkSamples.LONG, false),
                            MlKitBenchCase("Длинный, с разбивкой", MlKitBenchmarkSamples.LONG, true),
                        )
                        for ((index, sample) in cases.withIndex()) {
                            if(LapkiTranslation.provider(context)!=provider)break
                            phase = "${index + 1}/${cases.size} · ${sample.title}"
                            results = results + runMlKitBenchmarkCase(context, sample)
                        }
                        phase = "Проверка завершена"
                    } finally { job = null }
                
                }
                job?.start()
            }
        })
    if (results.isNotEmpty()) {
        SettingsOperationButton(title = "Отчёт проверки", outlined=true, summary = results.last().summary(), onClick = { reportOpen = true })
    }
    if (reportOpen) AlertDialog(onDismissRequest = { reportOpen = false },
        title = { Text("Локальная проверка Переводчика") },
        text = { Column { Image(painterResource(ru.govorun.keyboard.R.drawable.google_translate_attribution), contentDescription = "Powered by Google Translate", modifier = Modifier.height(20.dp)); SelectionContainer { Text(report, modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) } } },
        confirmButton = { TextButton(onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Переводчик 1.1.23", report)); reportOpen = false
        }) { Text("Копировать отчёт") } },
        dismissButton = { TextButton(onClick = { reportOpen = false }) { Text("Закрыть") } })
}