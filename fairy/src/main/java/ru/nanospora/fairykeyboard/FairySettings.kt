// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.*
import com.product.ui.*
import ru.govorun.keyboard.Appearance
import ru.govorun.keyboard.KeyboardService
import ru.govorun.keyboard.SetupActivity

class FairySettings : ComponentActivity() {
    private enum class Menu(val title: String) {
        Home("Лапки Евы"), Typing("Ввод текста"), Gestures("Жесты"), Voice("Модели и диктовка"), Dictionary("Словарь диктовки"), PersonalRules("Свои правила")
    }
    companion object { internal const val EXTRA_SECTION = "ru.nanospora.fairykeyboard.SECTION" }
    private val inputManager get() = getSystemService(InputMethodManager::class.java)
    private val keyboardId by lazy { ComponentName(this, KeyboardService::class.java).flattenToShortString() }
    private var keyboardEnabled by mutableStateOf(false)
    private var keyboardSelected by mutableStateOf(false)
    private var micAllowed by mutableStateOf(false)
    private var bagModels by mutableStateOf<List<SharedGiga.Speech>>(emptyList())
    private var bagStatus by mutableStateOf("Проверяю скачанные модели…")
    private var selectedSpeech by mutableStateOf("")
    private var scanGeneration = 0
    private var modelStatus by mutableStateOf("")
    private val modelLink by lazy { FairyModelLink(this) }

    private fun refreshSystemState() {
        keyboardEnabled = inputManager?.enabledInputMethodList.orEmpty().any { it.id == keyboardId }
        keyboardSelected = keyboardEnabled &&
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) == keyboardId
        micAllowed = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    private fun openKeyboardSettings() {
        for (action in listOf(Settings.ACTION_INPUT_METHOD_SETTINGS, Settings.ACTION_SETTINGS)) {
            try {
                startActivity(Intent(action))
                return
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        Toast.makeText(this, R.string.fairy_ime_open_manually, Toast.LENGTH_LONG).show()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshSystemState()
    }

    override fun onResume() {
        super.onResume()
        refreshSystemState()
        refreshModels()
        refreshBagModels()
    }

    private fun refreshBagModels() {
        val scan = ++scanGeneration
        val context = applicationContext
        selectedSpeech = SharedGiga.selected(context)
        Thread({
            val installed = SharedGiga.providerInstalled(context)
            val ready = SharedGiga.ready(context)
            runOnUiThread {
                if (scan != scanGeneration || isFinishing || isDestroyed) return@runOnUiThread
                bagModels = ready
                bagStatus = when {
                    ready.isNotEmpty() -> "Диктовка работает офлайн, без Тени Евы."
                    installed -> "Нет готовых моделей речи. Скачай модель в Мешочке Евы."
                    else -> "Мешочек Евы не установлен."
                }
            }
        }, "LapkiModelList").start()
    }

    private fun refreshModels() {
        modelLink.cancel()
        if (!FairyModelLink.available(this)) {
            modelStatus = "Тень Евы не подключена. Модели речи из Мешочка работают без неё; стили и перевод пока требуют Тень."
            return
        }
        modelStatus = "Проверяю модели в Тени Евы…"
        val started = modelLink.start(FairyModelLink.STATUS, null, null, null,
            models = { asr, llm ->
                modelStatus = "Диктовка: " + (if (asr) "готова" else "нужно скачать GigaAM") +
                    "\nСтили и перевод: " + (if (llm) "готовы" else "нужно скачать офлайн-модель")
            }) { status, _ ->
            if (status != "ok") modelStatus = "Тень установлена, но статус моделей недоступен."
        }
        if (started == null) modelStatus = "Не удалось проверить модели в Тени Евы."
    }

    override fun onPause() {
        scanGeneration++
        modelLink.cancel()
        super.onPause()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code == 42) refreshSystemState()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContent { ProductTheme { MenuContent() } }
    }

    @Composable private fun MenuContent() {
        val entry = intent.getStringExtra(EXTRA_SECTION).takeIf { it == Menu.Typing.name || it == Menu.Gestures.name }
        var page by rememberSaveable { mutableStateOf(entry ?: Menu.Home.name) }
        val menu = Menu.valueOf(page)
        val home: () -> Unit = { if (entry != null) finish() else page = if (menu == Menu.Dictionary || menu == Menu.PersonalRules) Menu.Voice.name else Menu.Home.name }
        BackHandler(menu != Menu.Home, home)
        ProductScaffold(title = menu.title, onBack = if (menu == Menu.Home) null else home) { inner ->
            key(menu) {
                Column(
                    Modifier.fillMaxSize().padding(inner).imePadding().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        Modifier.widthIn(max = 630.dp).fillMaxWidth().padding(productSettingsPadding()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        when (menu) {
                            Menu.Home -> HomeMenu { page = it.name }
                            Menu.Typing -> TypingMenu()
                            Menu.Gestures -> GestureMenu()
                            Menu.Voice -> VoiceMenu({ page = Menu.Dictionary.name }, { page = Menu.PersonalRules.name })
                            Menu.Dictionary -> DictationDictionaryMenu()
                            Menu.PersonalRules -> PersonalRulesMenu()
                        }
                    }
                }
            }
        }
    }

    @Composable private fun HomeMenu(open: (Menu) -> Unit) {
        val status = getString(when {
            keyboardSelected -> R.string.fairy_ime_selected
            keyboardEnabled -> R.string.fairy_ime_enabled
            else -> R.string.fairy_ime_disabled
        })
        var trial by remember { mutableStateOf("") }
        SettingsSection(title = "Подключение") {
            SettingsInfoRow(icon = PhosphorIcons.Regular.Keyboard, title = status, summary = when {
                !keyboardEnabled -> "В системном списке включи переключатель «Лапки Евы» и вернись сюда."
                !keyboardSelected -> "Осталось выбрать Лапки в списке клавиатур Android."
                else -> "Можно открыть любое поле ввода и печатать."
            })
            SettingsLinkRow(title = if (keyboardEnabled) "Клавиатуры Android" else "1. Включить Лапки Евы в Android",
                onClick = ::openKeyboardSettings)
            SettingsLinkRow(title = if (keyboardSelected) "Сменить клавиатуру" else "2. Выбрать Лапки Евы",
                enabled = keyboardEnabled, onClick = { inputManager?.showInputMethodPicker() })
            if (keyboardSelected) {
                OutlinedTextField(value = trial, onValueChange = { trial = it.take(256) },
                    label = { Text(getString(R.string.fairy_ime_try)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
            }
        }
        SettingsDestinationList(SetupActivity.rootSections.map { section ->
            SettingsDestination(section.title, section.icon, section.summary) {
                startActivity(SetupActivity.sectionIntent(this, section))
            }
        } + SettingsDestination("Модели и диктовка", PhosphorIcons.Regular.SpeakerHigh, "Микрофон и скачанные модели Мешочка") { open(Menu.Voice) })
        val settingsColors = MaterialTheme.colorScheme
        SettingsSection(title = "") {
            SettingsLinkRow(title = "О приложении", onClick = {
                LapkiAbout.show(this@FairySettings, settingsColors.surfaceContainerLow.toArgb(),
                    settingsColors.onSurface.toArgb(), settingsColors.onSurfaceVariant.toArgb(),
                    settingsColors.primary.toArgb(), settingsColors.surfaceContainerHigh.toArgb(),
                    ProductTokens.Settings.SheetRadius.value.toInt())
            })
        }
    }

    @Composable private fun TypingMenu() {
        val prefs = remember { Appearance.prefs(this) }
        var symbols by rememberSaveable { mutableStateOf(prefs.getString("fairy_period_symbols", "").orEmpty()) }
        var shortcuts by rememberSaveable(stateSaver = TextFieldValue.Saver) {
            val saved = prefs.getString("fairy_shortcuts", "").orEmpty()
            mutableStateOf(TextFieldValue(saved, TextRange(saved.length)))
        }
        val shortcutFocus = remember { FocusRequester() }
        var shortcutCaseSensitive by rememberSaveable {
            mutableStateOf(prefs.getBoolean("fairy_shortcuts_case_sensitive", false))
        }
        fun toggleShortcutCaseForLine() {
            val text = shortcuts.text
            val caret = shortcuts.selection.end
            val start = if (caret == 0) 0 else text.lastIndexOf('\n', caret - 1) + 1
            val end = text.indexOf('\n', caret).let { if (it < 0) text.length else it }
            val row = text.substring(start, end).trimEnd()
            if ('→' !in row || row.substringAfter('→').isBlank()) return
            val marker = " [Aa]"
            val next = if (row.endsWith(marker)) row.removeSuffix(marker) else row + marker
            if (text.length - (end - start) + next.length <= 16000) {
                val changed = text.replaceRange(start, end, next)
                shortcuts = TextFieldValue(changed, TextRange(minOf(caret, start + next.length)))
                shortcutFocus.requestFocus()
            }
        }
        var periodTrailingSpace by remember { mutableStateOf(prefs.getBoolean("fairy_period_trailing_space", false)) }
        var periodSwipe by remember { mutableStateOf(prefs.getBoolean("fairy_period_swipe", true)) }
        var columns by rememberSaveable { mutableIntStateOf(prefs.getInt("fairy_period_columns", 0)) }
        var chooseColumns by rememberSaveable { mutableStateOf(false) }
        fun columnsLabel(value: Int) = when (value) {
            0 -> "Авто"
            1 -> "Один ряд"
            else -> value.toString()
        }
        SettingsSection(title = "Символы на точке") {
            SettingsSwitchRow(title = "Пробел после знаков",
                summary = "На буквенной раскладке: после точки и запятой, знаков из удержания буквы и меню точки. Цифры, панель символов и диктовка не меняются.",
                checked = periodTrailingSpace, onCheckedChange = {
                    periodTrailingSpace = it
                    prefs.edit().putBoolean("fairy_period_trailing_space", it).apply()
                })
            SettingsInfoRow(title = "Долгое нажатие", summary = "До восьми символов через пробел. Пустое поле вернёт стандартный набор.")
            OutlinedTextField(value = symbols, onValueChange = { symbols = it.take(120) },
                label = { Text("Символы") }, placeholder = { Text("! ? : ; …") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
        }
        SettingsSection(title = "Раскладка символов") {
            SettingsSwitchRow(title = "Свайп от точки",
                summary = "Проведи пальцем от точки, чтобы выбрать символ без ожидания. Тап и удержание не меняются.",
                checked = periodSwipe, onCheckedChange = {
                    periodSwipe = it
                    prefs.edit().putBoolean("fairy_period_swipe", it).apply()
                })
            SettingsLinkRow(title = "Символов в ряду", summary = columnsLabel(columns), onClick = { chooseColumns = true })
        }
        if (chooseColumns) AlertDialog(
            onDismissRequest = { chooseColumns = false },
            title = { Text("Символов в ряду") },
            text = {
                Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState())) {
                    (0..7).forEach { option ->
                        TextButton(onClick = {
                            columns = option
                            prefs.edit().putInt("fairy_period_columns", option).apply()
                            chooseColumns = false
                        }, modifier = Modifier.fillMaxWidth()) { Text(columnsLabel(option) + if (option == columns) "  ✓" else "") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { chooseColumns = false }) { Text("Закрыть") } },
        )
        SettingsSection(title = "Автозамены") {
            SettingsSwitchRow(title = "Учитывать регистр по умолчанию",
                summary = "Пометка [Aa] в конце строки меняет это правило на противоположное только для неё.",
                checked = shortcutCaseSensitive, onCheckedChange = {
                    shortcutCaseSensitive = it
                    prefs.edit().putBoolean("fairy_shortcuts_case_sensitive", it).apply()
                })
            SettingsInfoRow(title = "По одной замене на строку",
                summary = "Например, хх → =). Пробелы вокруг стрелки необязательны. Нажми пробел при наборе или выбери подсказку.")
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    val text = shortcuts.text
                    val start = shortcuts.selection.min
                    val end = shortcuts.selection.max
                    if (text.length - (end - start) < 16000) {
                        shortcuts = TextFieldValue(text.replaceRange(start, end, "→"), TextRange(start + 1))
                        shortcutFocus.requestFocus()
                    }
                }, modifier = Modifier.padding(start = 8.dp)) { Text("Вставить →") }
                TextButton(onClick = ::toggleShortcutCaseForLine) { Text("[Aa]") }
                TextButton(onClick = {
                    prefs.edit().putString("fairy_period_symbols", symbols).putString("fairy_shortcuts", shortcuts.text).apply()
                    Toast.makeText(this@FairySettings, "Настройки сохранены", Toast.LENGTH_SHORT).show()
                }) { Text("Сохранить") }
            }
            OutlinedTextField(value = shortcuts, onValueChange = { if (it.text.length <= 16000) shortcuts = it },
                label = { Text("Мои автозамены") }, minLines = 3,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp).focusRequester(shortcutFocus))
        }
    }

    @Composable private fun GestureMenu() {
        SettingsSection {
            SettingsLinkRow(title = "Жесты клавиатуры",
                summary = "Набор и удаление свайпом, прокрутка двумя пальцами.",
                onClick = {
                    startActivity(SetupActivity.sectionIntent(this, SetupActivity.Section.GESTURES))
                    finish()
                })
        }
    }

    @Composable private fun VoiceMenu(openDictionary: () -> Unit, openPersonalRules: () -> Unit) {
        var showPicker by rememberSaveable { mutableStateOf(false) }
        val active = bagModels.firstOrNull { it.id == selectedSpeech } ?: bagModels.firstOrNull()
        SettingsSection(title = "Модели из Мешочка Евы") {
            SettingsInfoRow(title = "Диктовка", summary = bagStatus)
            if (active != null) {
                val summary = if (selectedSpeech.isNotEmpty() && active.id != selectedSpeech)
                    "${active.label} · выбранная модель сейчас недоступна" else active.label
                if (bagModels.size > 1)
                    SettingsLinkRow(title = "Модель диктовки: $summary", onClick = { showPicker = true })
                else SettingsInfoRow(title = "Модель диктовки", summary = summary)
            }
            SettingsLinkRow(title = "Открыть Мешочек Евы", onClick = {
                val launch = packageManager.getLaunchIntentForPackage("ru.nanospora.evabag")
                if (launch != null && runCatching { startActivity(launch) }.isSuccess) Unit
                else Toast.makeText(this, "Мешочек Евы не установлен", Toast.LENGTH_SHORT).show()
            })
        }
        if (showPicker && bagModels.size > 1) AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Модель диктовки") },
            text = {
                Column {
                    TextButton(onClick = {
                        SharedGiga.select(this@FairySettings, "")
                        selectedSpeech = ""
                        showPicker = false
                    }) { Text((if (selectedSpeech.isEmpty()) "✓ " else "") + "Автоматически") }
                    for (speech in bagModels) TextButton(onClick = {
                        SharedGiga.select(this@FairySettings, speech.id)
                        selectedSpeech = speech.id
                        showPicker = false
                    }) { Text((if (selectedSpeech == speech.id) "✓ " else "") + speech.label) }
                }
            },
            confirmButton = { TextButton(onClick = { showPicker = false }) { Text("Готово") } }
        )
        SettingsSection(title = "Тень Евы · запасной путь") {
            SettingsInfoRow(title = "Состояние моделей", summary = modelStatus)
            SettingsLinkRow(title = "Открыть модели в Тени Евы", onClick = {
                if (!FairyModelLink.openModelSettings(this))
                    Toast.makeText(this, "Нужна совместимая Тень Евы", Toast.LENGTH_LONG).show()
            })
        }
        DictationRuleSettings(openDictionary, openPersonalRules)
        SettingsSection(title = "Разрешения") {
            SettingsInfoRow(title = "Микрофон", summary = if (micAllowed) "Разрешён" else "Нужен только для диктовки")
            if (!micAllowed) SettingsLinkRow(title = "Разрешить микрофон для диктовки",
                onClick = { requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 42) })
        }
        Text("Powered by FUTO Swipe technology", style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp))
    }
    @Composable private fun DictationRuleSettings(openDictionary: () -> Unit, openPersonalRules: () -> Unit) {
        var smart by remember { mutableStateOf(LapkiDictationSettings.smart(this)) }
        var period by remember { mutableStateOf(LapkiDictationSettings.period(this)) }
        var mask by remember { mutableStateOf(LapkiDictationSettings.mask(this)) }
        var dictionary by remember { mutableStateOf(LapkiDictationSettings.dictionaryEnabled(this)) }
        SettingsSection(title = "Правила диктовки") {
            SettingsSwitchRow(title = "Автопробел на границе вставки",
                summary = "Разделяет слова рядом с курсором, не меняет пробелы в самом тексте.",
                checked = smart, onCheckedChange = { smart = it; LapkiDictationSettings.setSmart(this, it) })
            SettingsSwitchRow(title = "Добавлять точку в конце",
                summary = "Для готового текста в конце поля. Не добавляет точку к ссылкам и адресам.",
                checked = period, onCheckedChange = { period = it; LapkiDictationSettings.setPeriod(this, it) })
            SettingsSwitchRow(title = "Скрывать мат",
                summary = "Заменяет одну букву решёткой. На ручной набор не влияет.",
                checked = mask, onCheckedChange = { mask = it; LapkiDictationSettings.setMask(this, it) })
            SettingsSwitchRow(title = "Применять словарь диктовки",
                summary = "Выключает замены в диктовке, но не удаляет сохранённые термины.",
                checked = dictionary, onCheckedChange = { dictionary = it; LapkiDictationSettings.setDictionaryEnabled(this, it) })
            SettingsLinkRow(title = "Словарь диктовки", onClick = openDictionary)
            SettingsLinkRow(title = "Свои правила", onClick = openPersonalRules)
        }
    }

    @Composable private fun PersonalRulesMenu() {
        var draft by rememberSaveable { mutableStateOf(LapkiDictationSettings.personalRules(this)) }
        var notice by rememberSaveable { mutableStateOf("") }
        SettingsSection(title = "Команды для стиля «Свои правила»") {
            SettingsInfoRow(title = "Работает без модели и без Тени Евы",
                summary = "Применяется вручную через «Свои правила» после диктовки. До шести команд: замени «пос центр» на «POSCenter» или убери «ну». Разделяй команды переводом строки, точкой или точкой с запятой.")
            OutlinedTextField(value = draft, onValueChange = { value ->
                if (value.length <= PersonalDictationCommands.MAX_LENGTH) { draft = value; notice = "" }
                else notice = "Не больше 280 символов."
            }, modifier = Modifier.fillMaxWidth().padding(12.dp), minLines = 3, maxLines = 6,
                label = { Text("Команды") })
            if (notice.isNotEmpty()) SettingsInfoRow(title = "Свои правила", summary = notice)
            SettingsLinkRow(title = "Сохранить", onClick = {
                try {
                    LapkiDictationSettings.setPersonalRules(this, draft)
                    draft = LapkiDictationSettings.personalRules(this)
                    notice = if (draft.isBlank()) "Правила очищены." else "Сохранено."
                } catch (_: IllegalArgumentException) {
                    notice = "Проверь формат команд. Прежние правила остались без изменений."
                }
            })
        }
    }

    @Composable private fun DictationDictionaryMenu() {
        var baseline by remember { mutableStateOf(LapkiDictationSettings.rules(this)) }
        var draft by remember { mutableStateOf(baseline) }
        var message by remember { mutableStateOf("") }
        val clipboard = remember { getSystemService(ClipboardManager::class.java) }
        SettingsSection(title = "Мои термины и замены") {
            SettingsInfoRow(title = "Одна замена на строку",
                summary = "Например: лапки евы, лапки → Лапки Евы. Для термина без замены: ККТ = ККТ. Подходит формат словаря Феечки.")
            OutlinedTextField(value = draft, onValueChange = { value ->
                if (value.length <= DictationDictionary.MAX_BYTES) { draft = value; message = "" }
                else message = "Словарь больше 64 КБ."
            }, modifier = Modifier.fillMaxWidth().padding(12.dp), minLines = 5, maxLines = 10,
                label = { Text("Правила словаря") }, isError = message.startsWith("Строка"))
            if (message.isNotEmpty()) SettingsInfoRow(title = "Словарь", summary = message)
            SettingsLinkRow(title = "Скопировать текст", onClick = {
                if (clipboard != null) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("Словарь диктовки", draft))
                    message = "Скопировано."
                }
            })
            SettingsLinkRow(title = "Вставить текст", onClick = {
                val value = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                if (value == null) message = "В буфере обмена нет обычного текста."
                else if (value.length > DictationDictionary.MAX_BYTES) message = "Словарь больше 64 КБ."
                else { draft = value; message = "Текст вставлен. Нажми «Сохранить», чтобы применить." }
            })
            SettingsLinkRow(title = "Сохранить", onClick = {
                try {
                    val parsed = DictationDictionary.parse(draft)
                    if (LapkiDictationSettings.saveRules(this, baseline, parsed)) {
                        baseline = parsed.text()
                        draft = baseline
                        message = "Сохранено. Правил: ${parsed.count()}."
                    } else message = "Словарь изменился в другом окне. Скопируй черновик, открой словарь заново и добавь правки."
                } catch (e: IllegalArgumentException) {
                    message = e.message ?: "Не удалось прочитать правила."
                }
            })
        }
    }

}
