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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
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
    private var notificationsAllowed by mutableStateOf(false)
    private var bagModels by mutableStateOf<List<SharedGiga.Speech>>(emptyList())
    private var directTextStatus by mutableStateOf("")
    private var bagAvailability by mutableStateOf<Boolean?>(null)
    private var bagStatus by mutableStateOf("Проверяю скачанные модели…")
    private var selectedSpeech by mutableStateOf("")
    private var scanGeneration = 0
    private var modelStatus by mutableStateOf("")
    private val modelLink by lazy { FairyModelLink(this) }
    private val wizard by lazy { LapkiSetupProgress(this) }
    private var bagResolving by mutableStateOf(false)


    private fun refreshSystemState() {
        keyboardEnabled = inputManager?.enabledInputMethodList.orEmpty().any { it.id == keyboardId }
        keyboardSelected = keyboardEnabled &&
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD) == keyboardId
        micAllowed = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        LapkiMicPermissionActivity.clearIfGranted(this)
        val nm = getSystemService(android.app.NotificationManager::class.java)
        notificationsAllowed = nm?.areNotificationsEnabled() == true &&
            nm.getNotificationChannel("lapki_speech_downloads")?.importance != android.app.NotificationManager.IMPORTANCE_NONE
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
        ComponentInstallActivity.open(this,ComponentReleasePolicy.Component.BAG)
    }


    private fun requestWizardNotifications() {
        if(android.os.Build.VERSION.SDK_INT<33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) {
            runCatching{startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))}
            return
        }
        val p=getSharedPreferences("lapki_speech_download_ui",0)
        if(p.getBoolean("asked",false) && !shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)) {
            runCatching{startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))}
        } else requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),43)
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
        if(code==43 && permissions.contains(android.Manifest.permission.POST_NOTIFICATIONS) && results.isNotEmpty()) {
            getSharedPreferences("lapki_speech_download_ui",0).edit().putBoolean("asked",true).apply()
            refreshSystemState()
        }
        if (code == 42) {
            LapkiMicPermissionActivity.observeResult(this, permissions, results)
            refreshSystemState()
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContent { ProductTheme { MenuContent() } }
    }

    @Composable private fun MenuContent() {
        val entry = intent.getStringExtra(EXTRA_SECTION).takeIf { it == Menu.Typing.name || it == Menu.Gestures.name || it == Menu.Voice.name }
        var page by rememberSaveable { mutableStateOf(entry ?: Menu.Home.name) }
        var wizardOpen by rememberSaveable { mutableStateOf(wizard.shouldOpen(entry!=null)) }
        var wizardStep by rememberSaveable { mutableIntStateOf(wizard.step()) }
        fun showWizard() { wizardStep=wizard.step();wizard.open();wizardOpen=true }
        fun closeWizard(done:Boolean) { wizard.close(done);wizardOpen=false }
        fun moveWizard(step:Int) { wizardStep=LapkiSetupPolicy.normalize(step);wizard.move(wizardStep) }
        fun wizardBack() { if(wizardStep==0)closeWizard(false) else moveWizard(LapkiSetupPolicy.back(wizardStep)) }
        fun wizardNext() { if(wizardStep==LapkiSetupPolicy.LAST)closeWizard(true) else moveWizard(LapkiSetupPolicy.next(wizardStep)) }
        if(wizardOpen) {
            LaunchedEffect(Unit){wizard.open()}
            BackHandler { wizardBack() }
            LapkiSetupWizard(this, wizardStep, keyboardEnabled, keyboardSelected, micAllowed,
                notificationsAllowed, bagAvailability, directTextStatus, bagResolving, ::openKeyboardSettings,
                {inputManager?.showInputMethodPicker()}, {LapkiMicPermissionActivity.open(this)}, ::requestWizardNotifications,
                ::downloadBag, ::wizardBack, ::wizardNext, ::wizardNext, {closeWizard(false)})
            return
        }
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
                                if (query.isBlank()) HomeMenu({ open(it) }, ::showWizard)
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

    @Composable private fun HomeMenu(open: (Menu) -> Unit, showWizard: () -> Unit) {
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
            SettingsOperationButton(title = if (keyboardEnabled) "Клавиатуры Android" else "1. Включить Лапки Евы в Android",
                onClick = ::openKeyboardSettings)
            SettingsOperationButton(title = if (keyboardSelected) "Сменить клавиатуру" else "Выбрать Лапки Евы",
                enabled = keyboardEnabled, onClick = { inputManager?.showInputMethodPicker() })
            if (keyboardSelected) {
                OutlinedTextField(value = trial, onValueChange = { trial = it.take(256) },
                    label = { Text(getString(R.string.fairy_ime_try)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
            }
        }
        SettingsSection(title="Первичная настройка") {
            SettingsLinkRow(title="Мастер настройки",summary="Шесть шагов: разрешения, модели, переводчик и внешний вид. Можно вернуться к любому шагу.",onClick=showWizard)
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
            val saved = prefs.getString("fairy_shortcuts", null) ?: EditorExamples.TYPING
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
            EditorHelpEntry(0)
            SettingsInfoRow(title = "Как работают автозамены", summary = "Введите слово и результат через →. Замена срабатывает при наборе, не при диктовке. Строки с # — отключённые примеры; уберите # и пробел и нажмите «Сохранить», чтобы включить нужную.")
            SettingsSwitchRow(title = "Учитывать регистр по умолчанию",
                summary = "Пометка [Aa] в конце строки меняет это правило на противоположное только для неё.",
                checked = shortcutCaseSensitive, onCheckedChange = {
                    shortcutCaseSensitive = it
                    prefs.edit().putBoolean("fairy_shortcuts_case_sensitive", it).apply()
                })
            SettingsInfoRow(title = "По одной замене на строку",
                summary = "Например, хх → =). Пробелы вокруг стрелки необязательны. Нажми пробел при наборе или выбери подсказку.")
            EditorToolbar {
                EditorChip("→ Замена") {
                    val text = shortcuts.text
                    val start = shortcuts.selection.min
                    val end = shortcuts.selection.max
                    if (text.length - (end - start) < 16000) {
                        shortcuts = TextFieldValue(text.replaceRange(start, end, "→"), TextRange(start + 1))
                        shortcutFocus.requestFocus()
                    }
                }
                EditorChip("[Aa] Регистр", ::toggleShortcutCaseForLine)
                EditorChip("Сохранить") {
                    prefs.edit().putString("fairy_shortcuts", shortcuts.text).apply()
                    Toast.makeText(this@FairySettings, "Настройки сохранены", Toast.LENGTH_SHORT).show()
                }
            }
            OutlinedTextField(value = shortcuts, onValueChange = { if (it.text.length <= 16000) shortcuts = it },
                label = { Text("Мои автозамены") }, minLines = 3,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp).focusRequester(shortcutFocus))
            if (shortcuts.text.isBlank()) SettingsOperationButton(title="Вставить примеры",outlined=true,onClick={ shortcuts=TextFieldValue(EditorExamples.TYPING,TextRange(EditorExamples.TYPING.length)) })
        }
    }

    @Composable private fun QwenStylesMenu() {
        SettingsSection { EditorHelpEntry(3) }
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
        SettingsSearchAnchor(anchor == "translation") {
            LapkiTranslationSettings(this@FairySettings)
        }
        SettingsSection(title = "Тень Евы · запасной путь") {
            SettingsInfoRow(title = "Состояние моделей", summary = modelStatus)
            SettingsOperationButton(title = "Открыть модели в Тени Евы", onClick = {
                if (!FairyModelLink.openModelSettings(this))
                    Toast.makeText(this, "Нужна совместимая Тень Евы", Toast.LENGTH_LONG).show()
            })
        }
        DictationRuleSettings(anchor, openDictionary, openPersonalRules)
        indexedSection("Разрешения", anchor, "mic") {
            SettingsInfoRow(title = "Микрофон", summary = if (micAllowed) "Разрешён" else "Нужен только для диктовки")
            SettingsInfoRow(title = "Уведомления", summary = if (notificationsAllowed) "Разрешены" else "Необязательно: прогресс загрузки моделей в шторке")
            if (!micAllowed || !notificationsAllowed) SettingsOperationButton(title = "Разрешить недостающие", summary = "Android покажет системные запросы разрешений.", onClick = {
                val missing = mutableListOf<String>()
                if (!micAllowed) missing += android.Manifest.permission.RECORD_AUDIO
                if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    missing += android.Manifest.permission.POST_NOTIFICATIONS
                if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 42)
                else runCatching { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) }
            })
            SettingsOperationButton(title = "Системные разрешения приложения", summary = "Открыть настройки Android; можно изменить разрешения вручную.", onClick = {
                runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
            })
        }
        Text("Powered by FUTO Swipe technology", style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp))
    }
    @Composable private fun DictationRuleSettings(anchor: String, openDictionary: () -> Unit, openPersonalRules: () -> Unit) {
        var smart by remember { mutableStateOf(LapkiDictationSettings.smart(this)) }
        var period by remember { mutableStateOf(LapkiDictationSettings.period(this)) }
        var cleanup by remember { mutableStateOf(LapkiDictationSettings.cleanup(this)) }
        var maskMode by remember { mutableStateOf(LapkiDictationSettings.maskMode(this)) }
        var chooseMask by remember { mutableStateOf(false) }
        var replacement by rememberSaveable { mutableStateOf(LapkiDictationSettings.maskText(this)) }
        var pauseMusic by remember { mutableStateOf(LapkiDictationSettings.pauseMusic(this)) }
        var duration by remember { mutableStateOf(LapkiDictationSettings.durationMinutes(this)) }
        var chunkSeconds by remember { mutableStateOf(LapkiDictationSettings.debugChunkSeconds(this)) }
        var microphoneMode by remember { mutableStateOf(LapkiMicMode.stored(LapkiDictationSettings.microphoneMode(this))) }
        var chooseMicrophone by remember { mutableStateOf(false) }
        var dictionary by remember { mutableStateOf(LapkiDictationSettings.dictionaryEnabled(this)) }
        val prefs = Appearance.prefs(this)
        var improve by remember { mutableStateOf(prefs.getBoolean(ru.govorun.keyboard.ui.KeyboardDictationActions.IMPROVE, true)) }
        var translate by remember { mutableStateOf(prefs.getBoolean(ru.govorun.keyboard.ui.KeyboardDictationActions.TRANSLATE, true)) }
        var save by remember { mutableStateOf(prefs.getBoolean(ru.govorun.keyboard.ui.KeyboardDictationActions.NOTE, true)) }
        indexedSection("Кнопки после диктовки", anchor, "dictation-actions") {
            SettingsSwitchRow(title = "Улучшить текст", summary = "Показывать A со звёздочкой после диктовки. Обычный набор, выделение и отмена правки не меняются.",
                checked = improve, onCheckedChange = { improve = it; prefs.edit().putBoolean(ru.govorun.keyboard.ui.KeyboardDictationActions.IMPROVE, it).apply() })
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
            SettingsSwitchRow(title = "Аккуратная коррекция пунктуации",
                summary = "Только в конце полной диктовки: очевидные кавычки, скобки и пробелы. Не меняет код и ссылки.",
                checked = cleanup, onCheckedChange = { cleanup = it; LapkiDictationSettings.setCleanup(this, it) })
            fun modeLabel(mode: DictationProfanity.Mode) = when (mode) {
                DictationProfanity.Mode.OFF -> "Выключен"
                DictationProfanity.Mode.PARTIAL -> "Одна буква (#)"
                DictationProfanity.Mode.FULL_STARS -> "Всё слово (*)"
                DictationProfanity.Mode.FULL_HASH -> "Всё слово (#)"
                DictationProfanity.Mode.REPLACE -> "Свой текст"
            }
            SettingsLinkRow(title = "Фильтр мата: ${modeLabel(maskMode)}",
                summary = "Только распознанный текст. Ручной ввод не изменяется.",
                onClick = { chooseMask = true })
            if (chooseMask) ProductChoiceSheet(title = "Фильтр мата", selected = maskMode,
                options = DictationProfanity.Mode.values().toList(), optionLabel = { modeLabel(it) },
                optionDescription = { mode ->
                    when (mode) {
                        DictationProfanity.Mode.OFF -> "Не заменять слова."
                        DictationProfanity.Mode.PARTIAL -> "Прежний режим: скрывается одна буква."
                        DictationProfanity.Mode.FULL_STARS -> "По звёздочке на каждую букву."
                        DictationProfanity.Mode.FULL_HASH -> "По решётке на каждую букву."
                        DictationProfanity.Mode.REPLACE -> "Целиком заменить найденное слово своим текстом."
                    }
                },
                onSelected = { maskMode = it; LapkiDictationSettings.setMaskMode(this, it) },
                onDismissRequest = { chooseMask = false })
            if (maskMode == DictationProfanity.Mode.REPLACE) {
                OutlinedTextField(value = replacement,
                    onValueChange = { if (it.length <= DictationProfanity.MAX_REPLACEMENT && it.none { ch -> ch.isISOControl() }) replacement = it },
                    label = { Text("Текст замены") }, modifier = Modifier.fillMaxWidth().padding(12.dp),
                    singleLine = true, supportingText = { Text("До 128 символов. Сохраните непустой текст.") })
                SettingsOperationButton(title = "Сохранить текст замены", onClick = {
                    if (replacement.isNotBlank()) {
                        LapkiDictationSettings.setMaskText(this, replacement)
                        replacement = LapkiDictationSettings.maskText(this)
                    } else Toast.makeText(this, "Введите текст замены", Toast.LENGTH_SHORT).show()
                })
            }
            SettingsSwitchRow(title = "Применять словарь диктовки",
                summary = "Выключает замены в диктовке, но не удаляет сохранённые термины.",
                checked = dictionary, onCheckedChange = { dictionary = it; LapkiDictationSettings.setDictionaryEnabled(this, it) })
            SettingsLinkRow(title = "Словарь диктовки", onClick = openDictionary)
            SettingsLinkRow(title = "Свои правила", onClick = openPersonalRules)
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable private fun EditorToolbar(content: @Composable () -> Unit) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) { content() }
    }

    @Composable private fun EditorChip(label: String, action: () -> Unit) {
        OutlinedButton(
            onClick = action,
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp)
        ) { Text(label, softWrap = true) }
    }

    @Composable private fun EditorHelpEntry(section: Int) {
        var opened by rememberSaveable { mutableStateOf(false) }
        SettingsLinkRow(title = "Справка и примеры", summary = "Синтаксис, правила и копируемые шаблоны", onClick = { opened = true })
        if (opened) EditorHelpDialog(section) { opened = false }
    }

    @Composable private fun EditorHelpDialog(section: Int, close: () -> Unit) {
        val blocks = remember {
            runCatching {
                assets.open("DEFAULT-RULES-1.1.22.md").bufferedReader(Charsets.UTF_8).use {
                    EditorHelpDocument.parse(it.readText())
                }
            }.getOrDefault(emptyList())
        }
        val state = rememberLazyListState(initialFirstVisibleItemIndex = EditorHelpDocument.sectionIndex(blocks, section))
        val clipboard = remember { getSystemService(ClipboardManager::class.java) }
        Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.92f),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(Modifier.fillMaxSize().padding(12.dp)) {
                    Text("Справка по правилам", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }.padding(bottom = 8.dp))
                    if(blocks.isEmpty()) {
                        Text("Не удалось открыть встроенную справку.", modifier = Modifier.weight(1f))
                    } else {
                        LazyColumn(state = state, modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(blocks) { block ->
                                when(block.kind()) {
                                    EditorHelpDocument.Kind.TITLE, EditorHelpDocument.Kind.SECTION ->
                                        Text(block.text(), style=MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier=Modifier.semantics { heading() })
                                    EditorHelpDocument.Kind.SUBHEADING ->
                                        Text(block.text(), style=MaterialTheme.typography.titleSmall,
                                            modifier=Modifier.semantics { heading() })
                                    EditorHelpDocument.Kind.PARAGRAPH ->
                                        Text(block.text().replace("**",""),style=MaterialTheme.typography.bodyMedium)
                                    EditorHelpDocument.Kind.EXAMPLE ->
                                        Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceVariant) {
                                            Column(Modifier.fillMaxWidth().padding(10.dp)) {
                                                Text(block.text(),style=MaterialTheme.typography.bodyMedium,
                                                    fontFamily=FontFamily.Monospace,softWrap=true)
                                                TextButton(enabled=clipboard!=null,onClick={
                                                    clipboard?.setPrimaryClip(ClipData.newPlainText("Пример правил",block.text()))
                                                    Toast.makeText(this@FairySettings,"Пример скопирован",Toast.LENGTH_SHORT).show()
                                                }) { Text("Копировать пример") }
                                            }
                                        }
                                }
                            }
                        }
                    }
                    TextButton(onClick=close,modifier=Modifier.align(Alignment.End)) { Text("Закрыть") }
                }
            }
        }
    }

    @Composable private fun PersonalRulesMenu() {
        var draft by rememberSaveable(stateSaver = TextFieldValue.Saver) {
            val saved = if (LapkiDictationSettings.hasPersonalRules(this)) LapkiDictationSettings.personalRules(this) else EditorExamples.PERSONAL
            mutableStateOf(TextFieldValue(saved, TextRange(saved.length)))
        }
        var notice by rememberSaveable { mutableStateOf("") }
        val focus = remember { FocusRequester() }
        fun insertTemplate(template: String) {
            val start = draft.selection.min
            val end = draft.selection.max
            val prefix = if (start > 0 && draft.text[start-1] != '\n') "\n" else ""
            val suffix = if (end < draft.text.length && draft.text[end] != '\n') "\n" else ""
            val inserted = prefix + template + suffix
            if (draft.text.length - (end-start) + inserted.length > PersonalDictationCommands.MAX_LENGTH) {
                notice = "Не более 280 символов."; return
            }
            val from = start + prefix.length + template.indexOf('«') + 1
            val to = start + prefix.length + template.indexOf('»')
            draft = TextFieldValue(draft.text.replaceRange(start,end,inserted),TextRange(from,to))
            focus.requestFocus(); notice = ""
        }
        SettingsSection(title = "Команды для стиля «Свои правила»") {
            EditorHelpEntry(2)
            SettingsInfoRow(title = "Работает без Qwen, локально",
                summary = "Применяется только при выборе «Свои правила» после диктовки. Строки с # — неактивные примеры: уберите # и пробел, затем сохраните. Команды разделяются новой строкой, точкой или точкой с запятой.")
            EditorToolbar {
                EditorChip("Замени…") { insertTemplate("замени «слово» на «текст»") }
                EditorChip("Убери…") { insertTemplate("убери «слово»") }
            }
            OutlinedTextField(value = draft, onValueChange = { value ->
                if (value.text.length <= PersonalDictationCommands.MAX_LENGTH) { draft = value; notice = "" }
                else notice = "Не более 280 символов."
            }, modifier = Modifier.fillMaxWidth().padding(12.dp).focusRequester(focus), minLines = 3, maxLines = 6,
                label = { Text("Команды") })
            if (draft.text.isBlank()) SettingsOperationButton(title="Вставить примеры",outlined=true,onClick={
                draft=TextFieldValue(EditorExamples.PERSONAL,TextRange(EditorExamples.PERSONAL.length));notice=""
            })
            if (notice.isNotEmpty()) SettingsInfoRow(title = "Свои правила", summary = notice)
            SettingsOperationButton(title = "Сохранить", onClick = {
                try {
                    LapkiDictationSettings.setPersonalRules(this, draft.text)
                    val saved = LapkiDictationSettings.personalRules(this)
                    draft = TextFieldValue(saved,TextRange(saved.length))
                    notice = if (saved.isBlank()) "Правила очищены." else "Сохранено."
                } catch (_: IllegalArgumentException) {
                    notice = "Проверьте формат команд. Прежние правила остались без изменений."
                }
            })
        }
    }

    @Composable private fun DictationDictionaryMenu() {
        var baseline by rememberSaveable { mutableStateOf(LapkiDictationSettings.rules(this)) }
        var draft by rememberSaveable(stateSaver=TextFieldValue.Saver) {
            val saved = if (!LapkiDictationSettings.hasRules(this)) EditorExamples.DICTIONARY
                else runCatching { DictationDictionary.editorText(baseline) }.getOrDefault(baseline)
            mutableStateOf(TextFieldValue(saved,TextRange(saved.length)))
        }
        var message by rememberSaveable { mutableStateOf("") }
        val focus = remember { FocusRequester() }
        val clipboard = remember { getSystemService(ClipboardManager::class.java) }
        fun insert(value: String) {
            val edit=EditorInsertion.insert(draft.text,draft.selection.min,draft.selection.max,value,DictationDictionary.MAX_BYTES) ?: return
            draft=TextFieldValue(edit.text(),TextRange(edit.caret()))
            focus.requestFocus();message=""
        }
        fun toggleCase() {
            val text=draft.text
            if(text.lineSequence().firstOrNull()?.trim()!=DictationDictionary.HEADER) {
                message="Первая строка # lapki-dictation-v2 — служебный заголовок. Не удаляйте её и не убирайте #. Восстановите заголовок или вставьте текст через импорт.";return
            }
            val caret=draft.selection.end
            val start=if(caret==0)0 else text.lastIndexOf('\n',caret-1)+1
            val end=text.indexOf('\n',caret).let{if(it<0)text.length else it}
            val row=text.substring(start,end).trimEnd()
            if(row.trimStart().startsWith("#")||(" = " !in row && '=' !in row && " → " !in row)) {
                message="Поставьте курсор на активную строку правила.";return
            }
            val marker=" [Aa]"
            val next=if(row.endsWith(marker))row.removeSuffix(marker) else row+marker
            if(text.length-(end-start)+next.length<=DictationDictionary.MAX_BYTES){
                draft=TextFieldValue(text.replaceRange(start,end,next),TextRange(minOf(caret,start+next.length)))
                focus.requestFocus();message=""
            }
        }
        SettingsSection(title = "Свои слова и замены") {
            EditorHelpEntry(1)
            SettingsInfoRow(title = "Одно правило на строку",
                summary = "Словарь применяется к итоговой диктовке автоматически, если включён. Алиасы через запятую; разделитель = или →. [Aa] в конце учитывает регистр строки. # у примеров делает их неактивными. Убирайте # и пробел только у нужных примеров, затем сохраните.")
            SettingsInfoRow(title = "Служебный заголовок — не удалять!", summary = "# lapki-dictation-v2 должен оставаться первой строкой целиком, вместе с #. Он включает новый формат и регистр [Aa], сохраняя старые правила. Буквальный [Aa] пишите как \\[Aa]. Строка, абзац и табуляция вставляют \\n, \\n\\n и \\t. Можно сочетать их, если правая часть состоит только из них.")
            EditorToolbar {
                EditorChip("→ Замена") { insert(EditorInsertion.ARROW) }
                EditorChip("= Замена") { insert(EditorInsertion.EQUALS) }
                EditorChip("[Aa] Регистр", ::toggleCase)
                EditorChip("↵ Строка") { insert(EditorInsertion.NEWLINE) }
                EditorChip("¶ Абзац") { insert(EditorInsertion.PARAGRAPH) }
                EditorChip("⇥ Табуляция") { insert(EditorInsertion.TAB) }
            }
            OutlinedTextField(value = draft, onValueChange = { value ->
                if (value.text.length <= DictationDictionary.MAX_BYTES) { draft = value; message = "" }
                else message = "Словарь больше 64 КБ."
            }, modifier = Modifier.fillMaxWidth().padding(12.dp).focusRequester(focus), minLines = 5, maxLines = 10,
                label = { Text("Правила словаря") }, isError = message.startsWith("Строка"))
            if (draft.text.isBlank() || draft.text.trim()==DictationDictionary.HEADER) SettingsOperationButton(title="Вставить примеры",outlined=true,onClick={
                draft=TextFieldValue(EditorExamples.DICTIONARY,TextRange(EditorExamples.DICTIONARY.length));message=""
            })
            if (message.isNotEmpty()) SettingsInfoRow(title = "Словарь", summary = message)
            SettingsOperationButton(title = "Копировать текст",outlined=true, onClick = {
                if (clipboard != null) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("Словарь диктовки", draft.text))
                    message = "Скопировано."
                }
            })
            SettingsOperationButton(title = "Вставить текст",outlined=true, onClick = {
                val value = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                if (value == null) message = "В буфере обмена нет обычного текста."
                else if (value.length > DictationDictionary.MAX_BYTES) message = "Словарь больше 64 КБ."
                else {
                    val converted=runCatching{DictationDictionary.editorText(value)}.getOrDefault(value)
                    draft=TextFieldValue(converted,TextRange(converted.length))
                    message = "Текст вставлен. Нажмите «Сохранить», чтобы применить."
                }
            })
            SettingsOperationButton(title = "Сохранить", onClick = {
                try {
                    val parsed = DictationDictionary.parse(draft.text)
                    if (LapkiDictationSettings.saveRules(this, baseline, parsed)) {
                        baseline = parsed.text()
                        draft = TextFieldValue(baseline,TextRange(baseline.length))
                        message = "Сохранено. Правил: "+parsed.count()+"."
                    } else message = "Словарь изменился в другом окне. Скопируйте черновик и откройте словарь заново."
                } catch (e: IllegalArgumentException) {
                    message = e.message ?: "Не удалось сохранить правила."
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
        SettingsOperationButton(title = "Сохранить символы", onClick = {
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
