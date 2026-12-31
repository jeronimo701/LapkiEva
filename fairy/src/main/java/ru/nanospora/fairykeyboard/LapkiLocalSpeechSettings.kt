// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.product.ui.SettingsCells
import com.product.ui.SettingsInfoRow
import com.product.ui.SettingsLinkRow
import com.product.ui.SettingsOperationButton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun LapkiLocalSpeechSettings(context: Context, commonReady: Boolean, onSourceChanged: () -> Unit) {
    val app = context.applicationContext
    val model = LapkiSpeechDownload.MODEL
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf(LapkiLocalSpeechStore.ready(app, model)) }
    var local by remember(commonReady) { mutableStateOf(!commonReady || SharedGiga.useLocalSpeech(app)) }
    var download by remember { mutableLongStateOf(LapkiSpeechDownload.active(app)) }
    var percent by remember { mutableIntStateOf(0) }
    var importing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    fun selectLocal() {
        SharedGiga.useLocalSpeech(app, true)
        local = true
        onSourceChanged()
    }

    suspend fun install(file: Uri, id: Long = -1) {
        importing = true
        val installContext = currentCoroutineContext()
        try {
            withContext(Dispatchers.IO) {
                LapkiLocalSpeechStore.install(app, model, file, { !installContext.isActive }, {})
            }
            ready = true
            if (!commonReady) local = true
            onSourceChanged()
            if (id >= 0) {
                withContext(Dispatchers.IO) { LapkiSpeechDownload.clear(app, id) }
                download = -1
            }
            message = "GigaAM v4 готова к диктовке без интернета."
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            message = "Не удалось установить модель. Проверь свободное место и попробуй официальный архив ещё раз."
            if (id >= 0) {
                withContext(Dispatchers.IO) { LapkiSpeechDownload.clear(app, id) }
                download = -1
            }
        } finally {
            importing = false
        }
    }

    val selectFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !importing && download < 0) scope.launch { install(uri) }
    }
    LaunchedEffect(download) {
        if (download < 0) return@LaunchedEffect
        val id = download
        if (ready) {
            withContext(Dispatchers.IO) { LapkiSpeechDownload.clear(app, id) }
            download = -1
            return@LaunchedEffect
        }
        while (download == id && isActive) {
            val state = withContext(Dispatchers.IO) { LapkiSpeechDownload.progress(app, id) }
            percent = state.percent()
            when (state.status()) {
                LapkiSpeechDownload.READY -> {
                    val file = withContext(Dispatchers.IO) { LapkiSpeechDownload.file(app, id) }
                    if (file != null) install(file, id)
                    else {
                        withContext(Dispatchers.IO) { LapkiSpeechDownload.clear(app, id) }
                        download = -1
                        message = "Скачанный архив недоступен. Попробуй ещё раз."
                    }
                    break
                }
                LapkiSpeechDownload.FAILED -> {
                    withContext(Dispatchers.IO) { LapkiSpeechDownload.clear(app, id) }
                    download = -1
                    message = "Загрузка не завершилась. Можно повторить или выбрать архив из файлов."
                    break
                }
                else -> delay(700)
            }
        }
    }

    val showSourceChoice = ready && commonReady
    val rows = 1 + (if (!ready && download < 0 && !importing) 2 else 0) +
        (if (download >= 0 && !importing) 1 else 0) + (if (showSourceChoice) 1 else 0) +
        (if (message.isNotBlank()) 1 else 0)
    SettingsCells(rows, title = "Модель диктовки в Лапках") { index ->
        var row = index
        when {
            row-- == 0 -> SettingsInfoRow(
                title = "GigaAM v4 · русский и английский",
                summary = when {
                    importing -> "Проверяю архив и устанавливаю модель…"
                    download >= 0 -> "Загружаю модель: $percent%. Приложение можно свернуть."
                    ready && local -> "Установлена в Лапках и используется офлайн."
                    ready -> "Установлена в Лапках. Сейчас выбран общий источник."
                    else -> "Офлайн-диктовка без других приложений. Загрузка 160 МБ."
                },
            )
            !ready && download < 0 && !importing && row-- == 0 ->
                SettingsOperationButton(title = "Скачать модель сюда", onClick = {
                    scope.launch {
                        message = ""
                        try { download = withContext(Dispatchers.IO) { LapkiSpeechDownload.start(app) } }
                        catch (_: Exception) { message = "Не удалось начать загрузку. Проверь свободное место или установи архив из файла." }
                    }
                })
            !ready && download < 0 && !importing && row-- == 0 ->
                SettingsOperationButton(title = "Установить из файла", onClick = {
                    message = ""
                    runCatching { selectFile.launch(arrayOf("*/*")) }
                        .onFailure { message = "Нет приложения для выбора файла." }
                })
            download >= 0 && !importing && row-- == 0 ->
                SettingsOperationButton(title = "Отменить загрузку",outlined=true, onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { LapkiSpeechDownload.clear(app, download) }
                        download = -1
                        message = ""
                    }
                })
            showSourceChoice && row-- == 0 -> SettingsLinkRow(
                title = if (local) "Использовать общую модель" else "Использовать модель из Лапок",
                summary = "Скачанные модели останутся на месте.",
                onClick = {
                    if (local) {
                        SharedGiga.useLocalSpeech(app, false)
                        local = false
                        onSourceChanged()
                    } else selectLocal()
                },
            )
            message.isNotBlank() && row == 0 -> SettingsInfoRow(title = message)
        }
    }
    if (download >= 0 && !importing) {
        LinearProgressIndicator(progress = { (percent / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
    }
}
