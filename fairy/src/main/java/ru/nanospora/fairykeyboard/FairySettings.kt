// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.ui.platform.LocalFocusManager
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
        Home("Лапки Евы"), Typing("Ввод текста"), Gestures("Жесты"), Voice("Модели и диктовка"), Dictionary("Словарь диктовки"), PersonalRules("Свои правила"), QwenStyles("Стили Qwen")
    }
    companion object { internal const val EXTRA_SECTION = "ru.nanospora.fairykeyboard.SECTION" }
    private val inputManager get() = getSystemService(InputMethodManager::class.java)
    private val keyboardId by lazy { ComponentName(this, KeyboardService::class.java).flattenToShortString() }
    private var keyboardEnabled by mutableStateOf(false)
    private var keyboardSelected by mutableStateOf(false)
    private var micAllowed by mutableStateOf(false)
    private var bagModels by mutableStateOf<List<SharedGiga.Speech>>(emptyList())
    private var directTextStatus by mutableStateOf("")
    private var bagAvailability by mutableStateOf<Boolean?>(null)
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
            val directSupported = SharedTextEdits.supported()
            val directReady = directSupported && runCatching { SharedTextEdits.directReady(context) }.getOrDefault(false)
            runOnUiThread {
                if (scan != scanGeneration || isFinishing || isDestroyed) return@runOnUiThread
                bagAvailability = installed
                bagModels = ready
                directTextStatus = when {
                    !directSupported -> ""
                    directReady -> "Qwen3.5 2B доступна напрямую: стили и перевод работают без Тени Евы."
                    installed -> "Скачай Qwen3.5 2B в Мешочке. Без неё можно использовать подключённую Тень Евы."
                    else -> "Нужен Мешочек Евы с Qwen3.5 2B. Подключённая Тень Евы остаётся запасным вариантом."
                }
                bagStatus = when {
                    ready.isNotEmpty() -> "Диктовка работает офлайн, без Тени Евы."
                    installed -> "Нет готовых моделей речи. Скачай модель в Мешочке Евы."
                    else -> "Мешочек Евы не установлен."
                }
            }
        }, "LapkiModelList").start()
    }

    private fun downloadBag() {
        val download = Uri.parse("https://github.com/jeronimo701/EvaBag/releases/download/v0.1.0/EvaBag-0.1.0.apk")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, download).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Нет приложения для открытия ссылки", Toast.LENGTH_LONG).show()
        } catch (_: SecurityException) {
            Toast.makeText(this, "Не удалось открыть ссылку на Мешочек", Toast.LENGTH_LONG).show()
        }
    }

    private fun refreshModels() {
        modelLink.cancel()
        if (!FairyModelLink.available(this)) {
            modelStatus = "Тень Евы не подключена. Запасной путь недоступен."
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
        var query by rememberSaveable { mutableStateOf("") }
        var anchor by rememberSaveable { mutableStateOf("") }
        var fromSearch by rememberSaveable { mutableStateOf(false) }
        val menu = Menu.valueOf(page)
        val focus = LocalFocusManager.current
        fun open(target: Menu, section: String = "", search: Boolean = false) {
            focus.clearFocus()
            anchor = section
            fromSearch = search
            page = target.name
        }
        fun selectHit(hit: SettingHit) {
            val local = Menu.entries.firstOrNull { it.name == hit.route }
            if (local != null) open(local, hit.anchor, search = true)
            else SetupActivity.rootSections.firstOrNull { it.name == hit.route }?.let {
                focus.clearFocus()
                startActivity(SetupActivity.sectionIntent(this, it, hit.anchor))
            }
        }
        val home: () -> Unit = {
            if (entry != null) finish()
            else if (fromSearch) open(Menu.Home)
            else open(if (menu == Menu.Dictionary || menu == Menu.PersonalRules) Menu.Voice else Menu.Home)
        }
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
                            Menu.Home -> {
                                SearchSettings(query, { query = it }, ::selectHit)
                                if (query.isBlank()) HomeMenu { open(it) }
                            }
                            Menu.Typing -> TypingMenu(anchor)
                            Menu.Gestures -> GestureMenu()
                            Menu.Voice -> VoiceMenu(anchor, { open(Menu.Dictionary) }, { open(Menu.PersonalRules) })
                            Menu.Dictionary -> DictationDictionaryMenu()
                            Menu.PersonalRules -> PersonalRulesMenu()
                            Menu.QwenStyles -> QwenStylesMenu()
                        }
                    }
                }
            }
        }
    }

    @Composable private fun SearchSettings(query: String, setQuery: (String) -> Unit, onHit: (SettingHit) -> Unit) {
        OutlinedTextField(value = query, onValueChange = { setQuery(it.take(96)) },
            label = { Text("Поиск по настройкам") }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            trailingIcon = {
                if (query.isNotEmpty()) TextButton(onClick = { setQuery("") }) { Text("Очистить") }
            },
            modifier = Modifier.fillMaxWidth())
        if (query.isNotBlank()) {
            val hits = remember(query) { SettingsSearch.find(query) }
            SettingsSection(title = "Найденные настройки") {
                if (hits.isEmpty()) SettingsInfoRow(title = "Ничего не найдено", summary = "Попробуй другое слово.")
                hits.forEach { hit -> SettingsLinkRow(title = hit.title, summary = hit.summary, onClick = { onHit(hit) }) }
            }
        }
    }

    @Composable private fun indexedSection(title: String, anchor: String, id: String, content: @Composable () -> Unit) {
        SettingsSearchAnchor(anchor == id) { SettingsSection(title = title, content = content) }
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
            SettingsLinkRow(title = if (keyboardSelected) "Сменить клавиатуру" else "Выбрать Лапки Евы",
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
        } + SettingsDestination("Модели и диктовка", PhosphorIcons.Regular.SpeakerHigh, "Микрофон, локальные и общие модели") { open(Menu.Voice) })
        SettingsSection(title = "Qwen") {
            SettingsLinkRow(title = "Пользовательские стили", summary = "Название и промпт трёх стилей", onClick = { open(Menu.QwenStyles) })
        }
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

    @Composable private fun TypingMenu(anchor: String) {
        val prefs = remember { Appearance.prefs(this) }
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
        indexedSection("Автозамены", anchor, "replacements") {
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
                    prefs.edit().putString("fairy_shortcuts", shortcuts.text).apply()
                    Toast.makeText(this@FairySettings, "Настройки сохранены", Toast.LENGTH_SHORT).show()
                }) { Text("Сохранить") }
            }
            OutlinedTextField(value = shortcuts, onValueChange = { if (it.text.length <= 16000) shortcuts = it },
                label = { Text("Мои автозамены") }, minLines = 3,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp).focusRequester(shortcutFocus))
        }
    }

    @Composable private fun QwenStylesMenu() {
        SettingsSection(title = "Пользовательские стили Qwen") {
            SettingsInfoRow(title = "Три редактируемых стиля",
                summary = "Измени название и промпт, затем нажми «Сохранить». Название появится в меню Qwen. Изменённые промпты работают напрямую с Qwen3.5 2B из Мешочка Евы, без Тени. Обычные стили не меняются.")
        }
        for (id in QwenCustomStyles.ids) key(id) {
            var name by rememberSaveable { mutableStateOf(QwenCustomStyles.name(this@FairySettings, id)) }
            var prompt by rememberSaveable { mutableStateOf(QwenCustomStyles.prompt(this@FairySettings, id)) }
            val validName = QwenCustomStyles.validName(name)
            val validPrompt = QwenCustomStyles.validPrompt(prompt)
            SettingsSection(title = QwenCustomStyles.defaultName(id)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= QwenCustomStyles.MAX_NAME) name = it },
                    label = { Text("Название") },
                    singleLine = true,
                    isError = !validName,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { if (it.length <= QwenCustomStyles.MAX_PROMPT) prompt = it },
                    label = { Text("Промпт") },
                    supportingText = { Text("${prompt.length}/${QwenCustomStyles.MAX_PROMPT}") },
                    isError = !validPrompt,
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
                if (!validName || !validPrompt) {
                    SettingsInfoRow(title = "Проверь текст",
                        summary = "Не оставляй поля пустыми и не используй служебные разделители Qwen (<|…|>).")
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        QwenCustomStyles.reset(this@FairySettings, id)
                        name = QwenCustomStyles.defaultName(id)
                        prompt = QwenCustomStyles.defaultPrompt(id)
                    }) { Text("Сбросить") }
                    TextButton(enabled = validName && validPrompt, onClick = {
                        if (QwenCustomStyles.save(this@FairySettings, id, name, prompt)) {
                            name = QwenCustomStyles.name(this@FairySettings, id)
                            prompt = QwenCustomStyles.prompt(this@FairySettings, id)
                            Toast.makeText(this@FairySettings, "Стиль сохранён", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("Сохранить") }
                }
            }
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

    @Composable private fun VoiceMenu(anchor: String, openDictionary: () -> Unit, openPersonalRules: () -> Unit) {
        SettingsSearchAnchor(anchor == "bag") {
            LapkiSpeechModelsSettings(this@FairySettings, bagAvailability, directTextStatus, ::downloadBag)
        }
        SettingsSection(title = "Тень Евы · запасной путь") {
            SettingsInfoRow(title = "Состояние моделей", summary = modelStatus)
            SettingsLinkRow(title = "Открыть модели в Тени Евы", onClick = {
                if (!FairyModelLink.openModelSettings(this))
                    Toast.makeText(this, "Нужна совместимая Тень Евы", Toast.LENGTH_LONG).show()
            })
        }
        DictationRuleSettings(anchor, openDictionary, openPersonalRules)
        indexedSection("Разрешения", anchor, "mic") {
            SettingsInfoRow(title = "Микрофон", summary = if (micAllowed) "Разрешён" else "Нужен только для диктовки")
            if (!micAllowed) SettingsLinkRow(title = "Разрешить микрофон для диктовки",
                onClick = { requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 42) })
        }
        Text("Powered by FUTO Swipe technology", style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp))
    }
    @Composable private fun DictationRuleSettings(anchor: String, openDictionary: () -> Unit, openPersonalRules: () -> Unit) {
        var smart by remember { mutableStateOf(LapkiDictationSettings.smart(this)) }
        var period by remember { mutableStateOf(LapkiDictationSettings.period(this)) }
        var mask by remember { mutableStateOf(LapkiDictationSettings.mask(this)) }
        var pauseMusic by remember { mutableStateOf(LapkiDictationSettings.pauseMusic(this)) }
        var duration by remember { mutableStateOf(LapkiDictationSettings.durationMinutes(this)) }
        var chunkSeconds by remember { mutableStateOf(LapkiDictationSettings.debugChunkSeconds(this)) }
        var microphoneMode by remember { mutableStateOf(LapkiMicMode.stored(LapkiDictationSettings.microphoneMode(this))) }
        var chooseMicrophone by remember { mutableStateOf(false) }
        var dictionary by remember { mutableStateOf(LapkiDictationSettings.dictionaryEnabled(this)) }
        val prefs = Appearance.prefs(this)
        var translate by remember { mutableStateOf(prefs.getBoolean(ru.govorun.keyboard.ui.KeyboardDictationActions.TRANSLATE, true)) }
        var save by remember { mutableStateOf(prefs.getBoolean(ru.govorun.keyboard.ui.KeyboardDictationActions.NOTE, true)) }
        indexedSection("Кнопки после диктовки", anchor, "dictation-actions") {
            SettingsSwitchRow(title = "Перевести", summary = "Показывать кнопку выбора направления перевода рядом со стилями.",
                checked = translate, onCheckedChange = { translate = it; prefs.edit().putBoolean(ru.govorun.keyboard.ui.KeyboardDictationActions.TRANSLATE, it).apply() })
            SettingsSwitchRow(title = "Запомнить текст", summary = "Показывать кнопку отправки текста в Память Евы. Аудио сохраняется только по отдельному нажатию во время записи.",
                checked = save, onCheckedChange = { save = it; prefs.edit().putBoolean(ru.govorun.keyboard.ui.KeyboardDictationActions.NOTE, it).apply() })
        }
        indexedSection("Правила диктовки", anchor, "dictation-options") {
            SettingsLinkRow(title = "Микрофон: ${microphoneMode.title}", summary = microphoneMode.description,
                onClick = { chooseMicrophone = true })
            if (chooseMicrophone) ProductChoiceSheet(title = "Микрофон диктовки", selected = microphoneMode,
                options = LapkiMicMode.entries, optionLabel = { it.title }, optionDescription = { it.description },
                onSelected = { microphoneMode = it; LapkiDictationSettings.setMicrophoneMode(this, it.name) },
                onDismissRequest = { chooseMicrophone = false })
            SettingsSliderRow(title = "Максимальная длительность диктовки", valueText = "$duration мин",
                value = duration.toFloat(), range = 1f..15f, steps = 13) {
                duration = kotlin.math.round(it).toInt().coerceIn(1, 15)
                LapkiDictationSettings.setDurationMinutes(this, duration)
            }
            SettingsSliderRow(title = "Размер части распознавания (тест)", valueText = "$chunkSeconds сек",
                value = chunkSeconds.toFloat(), range = 30f..120f, steps = 2) {
                chunkSeconds = (kotlin.math.round(it / 30f).toInt() * 30).coerceIn(30,120)
                LapkiDictationSettings.setDebugChunkSeconds(this,chunkSeconds)
            }
            SettingsSwitchRow(title = getString(R.string.lapki_pause_music),
                summary = getString(R.string.lapki_pause_music_summary),
                checked = pauseMusic, onCheckedChange = { pauseMusic = it; LapkiDictationSettings.setPauseMusic(this, it) })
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

@Composable internal fun PeriodKeySettings(context: android.content.Context, anchor: String) {
    val prefs = remember(context) { Appearance.prefs(context) }
    var symbols by rememberSaveable { mutableStateOf(prefs.getString("fairy_period_symbols", "").orEmpty()) }
    var periodTrailingSpace by remember { mutableStateOf(prefs.getBoolean("fairy_period_trailing_space", false)) }
    var smartSpace by remember { mutableStateOf(prefs.getBoolean("fairy_smart_punctuation_space", false)) }
    var periodSwipe by remember { mutableStateOf(prefs.getBoolean("fairy_period_swipe", true)) }
    var columns by rememberSaveable { mutableIntStateOf(prefs.getInt("fairy_period_columns", 0)) }
    var chooseColumns by rememberSaveable { mutableStateOf(false) }
    fun columnsLabel(value: Int) = when (value) {
        0 -> "Авто"
        1 -> "Один ряд"
        else -> value.toString()
    }
    SettingsSearchAnchor(anchor == "period") { SettingsSection(title = "Символы на точке") {
        SettingsSwitchRow(title = "Пробел после знаков",
            summary = "Без умного режима пробел появляется сразу после знака на буквенной раскладке. Диктовка не меняется.",
            checked = periodTrailingSpace, onCheckedChange = {
                periodTrailingSpace = it
                prefs.edit().putBoolean("fairy_period_trailing_space", it).apply()
            })
        if (periodTrailingSpace) {
            SettingsSwitchRow(title = "Умный пробел после знаков",
                summary = "Экспериментально. Знаки подряд остаются слитно, пробел появляется перед следующей буквой. Работает и со знаками на ?123.",
                checked = smartSpace, onCheckedChange = {
                    smartSpace = it
                    prefs.edit().putBoolean("fairy_smart_punctuation_space", it).apply()
                })
        }
        SettingsInfoRow(title = "Долгое нажатие", summary = "До восьми символов через пробел. Пустое поле вернёт стандартный набор.")
        OutlinedTextField(value = symbols, onValueChange = { symbols = it.take(120) },
            label = { Text("Символы") }, placeholder = { Text("! ? : ; …") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
        SettingsLinkRow(title = "Сохранить символы", onClick = {
            prefs.edit().putString("fairy_period_symbols", symbols).apply()
            Toast.makeText(context, "Символы сохранены", Toast.LENGTH_SHORT).show()
        })
    } }
    SettingsSearchAnchor(anchor == "symbol-deck") { SettingsSection(title = "Раскладка символов") {
        SettingsSwitchRow(title = "Свайп от точки",
            summary = "Проведи пальцем от точки, чтобы выбрать символ без ожидания. Тап и удержание не меняются.",
            checked = periodSwipe, onCheckedChange = {
                periodSwipe = it
                prefs.edit().putBoolean("fairy_period_swipe", it).apply()
            })
        SettingsLinkRow(title = "Символов в ряду", summary = columnsLabel(columns), onClick = { chooseColumns = true })
    } }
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
}
