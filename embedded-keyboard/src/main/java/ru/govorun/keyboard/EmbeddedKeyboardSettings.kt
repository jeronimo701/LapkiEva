// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.BookOpenText
import com.adamglin.phosphoricons.regular.HandSwipeLeft
import com.adamglin.phosphoricons.regular.Keyboard
import com.adamglin.phosphoricons.regular.Microphone
import com.adamglin.phosphoricons.regular.Palette
import com.adamglin.phosphoricons.regular.SpeakerHigh
import com.adamglin.phosphoricons.regular.SquaresFour
import com.adamglin.phosphoricons.regular.TextAa
import com.product.ui.FeedSectionHeader
import com.product.ui.ProductChoiceSheet
import com.product.ui.ProductDivider
import com.product.ui.ProductSettingsScaffold
import com.product.ui.ProductTokens
import com.product.ui.SettingsDestination
import com.product.ui.SettingsDestinationList
import com.product.ui.SettingsLinkRow
import com.product.ui.SettingsInfoRow
import com.product.ui.SettingsSection
import com.product.ui.SettingsSearchAnchor
import com.product.ui.SettingsSliderRow
import com.product.ui.SettingsSwitchRow
import com.product.ui.productSettingsPadding
import kotlin.math.roundToInt
import ru.govorun.keyboard.suggestions.KEY_AUTO_CORRECT
import ru.govorun.keyboard.suggestions.KEY_SPACE_COMPLETION
import ru.govorun.keyboard.suggestions.KEY_NEURAL_NEXT
import ru.govorun.keyboard.suggestions.KEY_NEURAL_IDLE
import ru.govorun.keyboard.suggestions.KEY_NEURAL_IDLE_SECONDS
import ru.govorun.keyboard.suggestions.NEURAL_IDLE_SECONDS
import ru.govorun.keyboard.suggestions.neuralIdleSeconds
import ru.govorun.keyboard.ui.*

class SetupActivity : ComponentActivity() {
    enum class Section(val title: String, val icon: ImageVector, val summary: String? = null) {
        APPEARANCE("Внешний вид", PhosphorIcons.Regular.Palette, "Тема, высота и шрифт"),
        THEME("Тема", PhosphorIcons.Regular.Palette),
        SOUND("Звук и вибрация", PhosphorIcons.Regular.SpeakerHigh),
        KEYS("Клавиши и эмодзи", PhosphorIcons.Regular.Keyboard),
        INPUT("Набор текста", PhosphorIcons.Regular.TextAa, "Автоисправление, подсказки и улучшение текста"),
        GESTURES("Жесты", PhosphorIcons.Regular.HandSwipeLeft, "Набор свайпом, курсор и голосовая панель"),
        TOOLBAR("Панели и кнопки", PhosphorIcons.Regular.SquaresFour, "Верхняя и нижняя панели, буфер, плавающий режим"),
        PERSONAL("Персонализация", PhosphorIcons.Regular.BookOpenText, "Личные подсказки клавиатуры и автозаполнение"),
        BLOCKED_WORDS("Скрытые подсказки", PhosphorIcons.Regular.BookOpenText),
    }

    private data class Options(val mode: String, val color: String, val numbers: Boolean, val borders: Boolean,
        val keyDepth: Boolean,
        val vibration: Boolean, val dictationVibration: Boolean, val vibrationBlock: KeyboardVibrationBlock?,
        val learning: Boolean, val wordSwipe: Boolean, val letterSwipeDelete: Boolean, val twoFingerScroll: Boolean, val trail: TrailStyle,
        val portraitHeight: Int, val landscapeHeight: Int, val automaticBottom: Boolean, val manualBottom: Int, val bottomCompression: Int, val font: Int, val weight: Int, val spaceGestures: Boolean, val gestureDelete: Boolean, val autoCaps: Boolean,
        val accidentalShift: Boolean, val doubleSpacePeriod: Boolean, val longPressDigits: Boolean, val symbolHints: Boolean,
        val keyPressPreview: Boolean, val sound: Boolean,
        val suggestions: Boolean, val typedSuggestions: Boolean, val autoCorrect: Boolean, val spaceCompletion: Boolean, val neuralNext: Boolean,
        val neuralIdle: Boolean, val neuralIdleSeconds: Int,
        val profanity: Boolean, val haze: RecordingHazeOptions,
        val panelGestures: Boolean, val floatingLandscape: Boolean, val emojiKey: Boolean, val inlineAutofill: Boolean,
        val swapCommaAndUtility: Boolean,
        val hideLetterComma: Boolean, val hideLetterLanguage: Boolean,
        val hardwareKeyboardMode: HardwareKeyboardMode, val compactInLandscape: Boolean, val deleteAcceleration: Boolean,
        val clipboard: KeyboardClipboardPreferences.Values, val autoCollapseFloating: Boolean, val symbolHoldMs: Int, val systemUserDictionary: Boolean)


    private lateinit var options: MutableState<Options>
    private val provider get() = applicationContext as EmbeddedVoiceProvider
    private val prefs get() = Appearance.prefs(this)
    private var initialSection by mutableStateOf<Section?>(null)
    private var navigationRequest by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (openGeneralSettings(intent)) return
        enableEdgeToEdge()
        initialSection = requestedSection(intent)
        options = mutableStateOf(readOptions())
        setContent {
            provider.KeyboardSettingsTheme {
                settings(options.value)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (openGeneralSettings(intent)) return
        navigationRequest++
        initialSection = requestedSection(intent)
        options.value = readOptions()
    }

    override fun onResume() {
        super.onResume()
        if (::options.isInitialized) options.value = readOptions()
    }

    private fun openGeneralSettings(intent: Intent): Boolean {
        if (intent.action != OPEN_SETTINGS || requestedSection(intent) != null) return false
        provider.openGovorun(this)
        finish()
        return true
    }

    private fun requestedSection(intent: Intent): Section? = when {
        intent.getBooleanExtra(EXTRA_TOOLBAR, false) -> Section.TOOLBAR
        intent.getBooleanExtra(EXTRA_PROOFREADING, false) -> Section.INPUT
        else -> intent.getStringExtra(EXTRA_SETTINGS_SECTION)?.let { requested ->
            Section.entries.firstOrNull { it.name == requested && it in rootSections }
        }
    }

    private fun readOptions() = Options(prefs.getString("mode", "system").orEmpty(), prefs.getString("color", "dynamic").orEmpty(),
        prefs.getBoolean("numbers", false), prefs.getBoolean("borders", true),
        prefs.getBoolean(KeyboardPreferences.KEY_DEPTH, false), prefs.keyboardVibrationEnabled(),
        prefs.keyboardDictationVibrationEnabled(), keyboardVibrationBlock(),
        prefs.getBoolean("learn_words", true),
        KeyboardPreferences.wordSwipe(prefs), KeyboardPreferences.letterSwipeDelete(prefs),
        KeyboardPreferences.twoFingerScroll(prefs),
        TrailStyle.from(prefs.getString(TrailStyle.PREF, null)),
        KeyboardPreferences.height(prefs, landscape = false), KeyboardPreferences.height(prefs, landscape = true),
        KeyboardPreferences.automaticBottom(prefs), KeyboardPreferences.manualBottom(prefs), KeyboardPreferences.bottomCompression(prefs), prefs.getInt(KeyboardPreferences.FONT, 0),
        KeyboardTypography.weight(this),
        KeyboardPreferences.spaceGesturesEnabled(prefs), prefs.getBoolean(KeyboardPreferences.GESTURE_DELETE, true),
        prefs.getBoolean(KeyboardPreferences.CAPITALS, true), prefs.getBoolean(KeyboardPreferences.ACCIDENTAL_SHIFT, false), KeyboardPreferences.doubleSpacePeriod(prefs),
        prefs.getBoolean(KeyboardPreferences.LONG_PRESS_DIGITS, true), KeyboardPreferences.symbolHints(prefs),
        KeyboardPreferences.keyPressPreviewEnabled(prefs),
        prefs.getBoolean(KeyboardPreferences.SOUND, false),
        prefs.getBoolean(KeyboardPreferences.SUGGESTIONS, true), prefs.getBoolean(KeyboardPreferences.TYPED_SUGGESTIONS, true),
        prefs.getBoolean(KEY_AUTO_CORRECT, true), prefs.getBoolean(KEY_SPACE_COMPLETION, false), prefs.getBoolean(KEY_NEURAL_NEXT, true),
        prefs.getBoolean(KEY_NEURAL_IDLE, false), neuralIdleSeconds(prefs.getInt(KEY_NEURAL_IDLE_SECONDS, 60)),
        prefs.getBoolean(KeyboardPreferences.PROFANITY, true),
        prefs.recordingHazeOptions(),
        prefs.keyboardPanelGesturesEnabled(),
        prefs.getBoolean(FLOATING_LANDSCAPE_DOCK, true),
        prefs.getBoolean(EMOJI_KEY_IN_LETTERS, false), prefs.getBoolean(INLINE_AUTOFILL, false),
        prefs.getBoolean(KeyboardPreferences.SWAP_COMMA_AND_UTILITY, false),
        prefs.getBoolean(KeyboardPreferences.HIDE_LETTER_COMMA, false),
        prefs.getBoolean(KeyboardPreferences.HIDE_LETTER_LANGUAGE, false),
        HardwareKeyboardMode.read(prefs), KeyboardPreferences.compactInLandscape(prefs),
        prefs.backspaceAccelerationEnabled(), KeyboardClipboardPreferences.read(prefs),
        prefs.getBoolean(FLOATING_AUTO_COLLAPSE, true), KeyboardPreferences.symbolHoldMs(prefs),
        KeyboardPreferences.systemUserDictionaryEnabled(prefs))
    private fun save(change: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(change).apply()
        options.value = readOptions()
    }
    @Composable
    private fun settings(values: Options) {
        var route by rememberSaveable(navigationRequest) { mutableStateOf(initialSection?.name) }
        val section = route?.let { name -> Section.entries.firstOrNull { it.name == name } }
        val goBack = {
            if (section == null || initialSection == section) finish()
            else route = when (section) {
                Section.PERSONAL -> Section.INPUT.name
                Section.THEME -> Section.APPEARANCE.name
                Section.BLOCKED_WORDS -> Section.PERSONAL.name
                else -> null
            }
        }
        var editedShortcut by remember { mutableStateOf<KeyboardStyleShortcut?>(null) }
        val sectionState = rememberSaveableStateHolder()
        var showingGestures by rememberSaveable(navigationRequest, route) { mutableStateOf(false) }
        if (showingGestures) {
            val close = { showingGestures = false }
            BackHandler(onBack = close)
            KeyboardGestureExamples(onBack = close)
            return
        }
        editedShortcut?.let { shortcut ->
            KeyboardShortcutEditorScreen(shortcut, Appearance.palette(this), onBack = { editedShortcut = null }) { next ->
                save { KeyboardEditingStyles.saveShortcut(this, next) }
                editedShortcut = null
            }
            return
        }
        sectionState.SaveableStateProvider("keyboard-settings") {
            BackHandler(onBack = goBack)
            val title = when (section) {
                Section.BLOCKED_WORDS -> stringResource(R.string.keyboard_hidden_words)
                else -> section?.title ?: "Настройки клавиатуры"
            }
            ProductSettingsScaffold(title = title, onBack = goBack) { insets ->
                val content = Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding()
                Column(content) {
                    key(section) {
                        val area = Modifier.weight(1f).fillMaxWidth()
                        if (section == Section.BLOCKED_WORDS) KeyboardBlockedWordsSettings(area)
                        else Column(area.verticalScroll(rememberScrollState()).padding(productSettingsPadding()),
                            verticalArrangement = Arrangement.spacedBy(ProductTokens.Settings.GroupGap)) {
                            when (section) {
                                null -> settingsHome { route = it.name }
                                Section.SOUND -> KeyboardSoundSettings(values.sound, values.vibration,
                                    values.dictationVibration, values.vibrationBlock, ::save)
                                Section.TOOLBAR -> toolbar(values) { editedShortcut = it }
                                Section.THEME -> KeyboardThemePicker(values.mode, values.color, values.borders,
                                    values.keyDepth, values.haze, provider.keyboardControlsOnLeft, ::save)
                                else -> input(values, section, { showingGestures = true }) { route = it.name }
                            }
                            section?.let { provider.KeyboardSettingsExtras(it.name) }
                        }
                    }
                    KeyboardTestButton { provider.openKeyboardSetupIfNeeded(this@SetupActivity) }
                }
            }
        }
    }

    @Composable
    private fun settingsHome(open: (Section) -> Unit) {
        SettingsDestinationList(rootSections.map { section ->
            SettingsDestination(section.title, section.icon, section.summary) { open(section) }
        })
    }

    @Composable
    private fun sectionRow(section: Section, open: (Section) -> Unit) {
        SettingsLinkRow(section.icon, section.title, summary = section.summary, onClick = { open(section) })
    }

    @Composable
    private fun toolbar(values: Options, onEditShortcut: (KeyboardStyleShortcut) -> Unit) {
        var floatingExpanded by rememberSaveable { mutableStateOf(false) }
        KeyboardToolbarSettings(prefs, provider, onEditShortcut)
        lowerToolbar()
        group("Голосовая панель") {
            SettingsSwitchRow(title = stringResource(R.string.keyboard_compact_in_landscape),
                summary = stringResource(R.string.keyboard_compact_in_landscape_summary),
                checked = values.compactInLandscape, onCheckedChange = { save { putBoolean(COMPACT_IN_LANDSCAPE, it) } })
            divider()
            FeedSectionHeader("Плавающая панель", expanded = floatingExpanded, onToggle = { floatingExpanded = !floatingExpanded })
            if (floatingExpanded) {
                divider()
                SettingsSwitchRow(title = "Плавающая панель в альбомном режиме",
                    summary = "Можно перемещать панель по экрану.",
                    checked = values.floatingLandscape, onCheckedChange = { enabled ->
                        save { putBoolean(FLOATING_LANDSCAPE_DOCK, enabled).remove(LANDSCAPE_DOCK_FLOATING) }
                    })
                divider()
                SettingsSwitchRow(title = "Сворачивать при бездействии",
                    summary = "Через 4 секунды вместо плавающей панели останется птичка.",
                    checked = values.autoCollapseFloating, onCheckedChange = { save { putBoolean(FLOATING_AUTO_COLLAPSE, it) } })
            }
            divider()
            row("Дополнительно о панели", "Вид клавиатуры в поиске и при диктовке кнопкой громкости") {
                provider.openKeyboardPanelSettings(this@SetupActivity)
            }
        }
        KeyboardClipboardSettings(this, values.clipboard, ::save)
    }

    @Composable
    private fun lowerToolbar() {
        var choosingLowerTools by rememberSaveable { mutableStateOf(false) }
        var lowerTools by remember { mutableStateOf(LowerTools.read(this)) }
        var lowerToolsVersion by remember { mutableIntStateOf(0) }
        var choosingLowerAlignment by rememberSaveable { mutableStateOf(false) }
        var lowerAlignment by remember { mutableStateOf(LowerToolsAlignment.read(this)) }
        group("Нижняя панель") {
            row("Нижняя панель", lowerTools.title) { choosingLowerTools = true }
            if (choosingLowerTools) AlertDialog(
                onDismissRequest = { choosingLowerTools = false },
                title = { Text("Нижняя панель") },
                text = {
                    Column {
                        Text("Стрелки, буфер обмена или свои кнопки под клавишами. Маленькая стрелка раскрывает панель.")
                        for (preset in LowerTools.entries) TextButton(onClick = {
                            save { putString(LowerTools.PREF, preset.name) }
                            lowerTools = preset
                            choosingLowerTools = false
                        }) { Text(if (preset == lowerTools) "✓ " + preset.title else preset.title) }
                    }
                },
                confirmButton = { TextButton(onClick = { choosingLowerTools = false }) { Text("Закрыть") } },
            )
            divider()
            val slots = remember(lowerTools, lowerToolsVersion) {
                LowerToolsLayout.read(lowerTools, prefs.getString(LowerToolsLayout.key(lowerTools), null))
            }
            LowerToolsEditor(lowerTools, slots) { next ->
                save { putString(LowerToolsLayout.key(lowerTools), LowerToolsLayout.write(next)) }
                lowerToolsVersion++
            }
            if (lowerTools != LowerTools.OFF) {
                divider()
                row("Положение нижней панели", lowerAlignment.title) { choosingLowerAlignment = true }
                if (choosingLowerAlignment) AlertDialog(
                    onDismissRequest = { choosingLowerAlignment = false },
                    title = { Text("Положение нижней панели") },
                    text = { Column {
                        for (alignment in LowerToolsAlignment.entries) TextButton(onClick = {
                            save { putString(LowerToolsAlignment.PREF, alignment.name) }
                            lowerAlignment = alignment
                            choosingLowerAlignment = false
                        }) { Text((if (alignment == lowerAlignment) "✓ " else "") + alignment.title) }
                    } },
                    confirmButton = { TextButton(onClick = { choosingLowerAlignment = false }) { Text("Закрыть") } },
                )
            }
        }
    }

    @Composable
    private fun emojiSettings() {
        row("Эмодзи клавиатуры", "Категории и свои наборы") {
            startActivity(Intent(this@SetupActivity, KeyboardEmojiSettingsActivity::class.java))
        }
    }

    @Composable
    private fun input(values: Options, section: Section, openGestures: () -> Unit, open: (Section) -> Unit) {
        var choosingProfile by rememberSaveable { mutableStateOf(false) }
        var chosenProfileName by rememberSaveable { mutableStateOf<String?>(null) }
        var profileRevision by remember { mutableIntStateOf(0) }
        var choosingTrail by remember { mutableStateOf(false) }
        var choosingWeight by remember { mutableStateOf(false) }
        var choosingHardwareKeyboard by remember { mutableStateOf(false) }
        var clearing by remember { mutableStateOf(false) }
        if (section == Section.APPEARANCE) {
            val currentProfile = KeyboardPreferences.profile(LocalConfiguration.current)
            val profile = KeyboardScreenProfile.values().firstOrNull { it.name == chosenProfileName } ?: currentProfile
            fun profileLabel(item: KeyboardScreenProfile): String = when (item) {
                KeyboardScreenProfile.EXTERNAL_PORTRAIT -> "Обычный экран · вертикально"
                KeyboardScreenProfile.EXTERNAL_LANDSCAPE -> "Обычный экран · горизонтально"
                KeyboardScreenProfile.WIDE_PORTRAIT -> "Широкий экран · вертикально"
                KeyboardScreenProfile.WIDE_LANDSCAPE -> "Широкий экран · горизонтально"
            }
            fun saveProfile(change: SharedPreferences.Editor.() -> Unit) {
                save(change)
                profileRevision++
            }
            val split = remember(profile, profileRevision) { KeyboardPreferences.split(prefs, profile) }
            val profileHeight = remember(profile, profileRevision) { KeyboardPreferences.profileHeight(prefs, profile) }
            val profileWidth = remember(profile, profileRevision) { KeyboardPreferences.profileWidth(prefs, profile) }
            val profileManual = remember(profile, profileRevision) { KeyboardPreferences.profileManualBottom(prefs, profile) }
            val profileCompression = remember(profile, profileRevision) { KeyboardPreferences.profileCompression(prefs, profile) }
            group("Профиль экрана") {
                row("Какой экран настроить", profileLabel(profile)) { choosingProfile = true }
                SettingsInfoRow(title = "Как различаются экраны", summary = "Обычный — внешний экран складного телефона или экран обычного телефона. Широкий — раскрытый телефон или планшет.")
                if (choosingProfile) AlertDialog(
                    onDismissRequest = { choosingProfile = false },
                    title = { Text("Какой экран настроить") },
                    text = { Column {
                        Text("Здесь выбираешь, для какого экрана менять настройки. На Honor Magic V2 обычный экран — внешний, широкий — внутренний. Вертикально — держишь телефон прямо, горизонтально — боком. Лапки сами переключают сохранённый профиль при смене размера или повороте.")
                        for (item in KeyboardScreenProfile.values()) TextButton(onClick = {
                            chosenProfileName = item.name; choosingProfile = false
                        }) { Text((if (item == profile) "✓ " else "") + profileLabel(item)) }
                    } },
                    confirmButton = { TextButton(onClick = { choosingProfile = false }) { Text("Закрыть") } },
                )
                divider()
                SettingsSwitchRow("Раздельная раскладка", summary = "Выключено: обычная раскладка. Включено: клавиши и два пробела по краям.",
                    checked = split, onCheckedChange = { enabled ->
                        saveProfile { putBoolean(profile.key(KeyboardScreenProfile.Preference.LAYOUT), enabled) }
                    })
                divider()
                val floatingKeysEnabled = prefs.getBoolean(profile.key(KeyboardScreenProfile.Preference.FLOATING), false)
                SettingsSwitchRow("Плавающая клавиатура", summary = "Перемещение и изменение размера всей клавиатуры. Настройки сохраняются отдельно для этого экрана.", checked = floatingKeysEnabled, onCheckedChange = { enabled -> saveProfile { putBoolean(profile.key(KeyboardScreenProfile.Preference.FLOATING), enabled) } })
                divider()
                val widths = KeyboardPreferences.profileWidthSteps
                SettingsSliderRow("Ширина клавиатуры", "$profileWidth%", widths.indexOf(profileWidth).toFloat(),
                    0f..widths.lastIndex.toFloat(), widths.size - 2,
                ) { index -> saveProfile { putInt(profile.key(KeyboardScreenProfile.Preference.WIDTH), widths[index.roundToInt()]) } }
                divider()
                var heightExpanded by rememberSaveable { mutableStateOf(false) }
                val landscape = profile == KeyboardScreenProfile.EXTERNAL_LANDSCAPE || profile == KeyboardScreenProfile.WIDE_LANDSCAPE
                val currentHeight = profileHeight
                FeedSectionHeader(
                    title = stringResource(R.string.keyboard_height_title),
                    trailingText = if (heightExpanded) null else "${currentHeight}%",
                    expanded = heightExpanded,
                    onToggle = { heightExpanded = !heightExpanded },
                )
                if (heightExpanded) {
                    KeyboardHeightSlider(landscape = landscape, percent = currentHeight) {
                        saveProfile { putInt(profile.key(KeyboardScreenProfile.Preference.HEIGHT), it) }
                    }
                }
                divider()
                toggle("Системные отступы", values.automaticBottom) { save { putBoolean(KeyboardPreferences.AUTO_BOTTOM, it) } }
                if (!values.automaticBottom) {
                    divider()
                    val steps = KeyboardPreferences.manualBottomSteps
                    SettingsSliderRow("Отступ снизу", "$profileManual dp", steps.indexOf(profileManual).toFloat(),
                        0f..steps.lastIndex.toFloat(), steps.size - 2,
                    ) { index -> saveProfile { putInt(profile.key(KeyboardScreenProfile.Preference.MANUAL_BOTTOM), steps[index.roundToInt()]) } }
                }
                divider()
                val compress = KeyboardPreferences.bottomCompressionSteps
                SettingsSliderRow("Сжать снизу", "$profileCompression%", compress.indexOf(profileCompression).toFloat(),
                    0f..compress.lastIndex.toFloat(), compress.size - 2,
                ) { index -> saveProfile { putInt(profile.key(KeyboardScreenProfile.Preference.BOTTOM_COMPRESSION), compress[index.roundToInt()]) } }
            }
            group("Оформление") {
                row("Тема", keyboardThemeName(values.color)) { open(Section.THEME) }
            }
            group("Шрифт клавиш") {
                val fonts = KeyboardPreferences.fontChoices
                val manualFont = values.font.takeIf { it > 0 }?.coerceIn(KeyboardPreferences.fontPercentages)
                val systemPercent = (LocalConfiguration.current.fontScale * 100f).roundToInt()
                toggle("Системный размер шрифта", manualFont == null) { automatic ->
                    save {
                        if (automatic) {
                            putInt(KeyboardPreferences.LAST_MANUAL_FONT, values.font)
                            remove(KeyboardPreferences.FONT)
                        } else {
                            val last = prefs.getInt(KeyboardPreferences.LAST_MANUAL_FONT, systemPercent)
                            putInt(KeyboardPreferences.FONT, last.coerceIn(KeyboardPreferences.fontPercentages))
                        }
                    }
                }
                if (manualFont != null) {
                    divider()
                    SettingsSliderRow("Размер шрифта клавиш", "$manualFont%",
                        fonts.indices.minBy { kotlin.math.abs(fonts[it] - manualFont) }.toFloat(),
                        0f..fonts.lastIndex.toFloat(), fonts.size - 2,
                    ) { index -> save { putInt(KeyboardPreferences.FONT, fonts[index.roundToInt()]) } }
                }
                divider()
                row("Толщина шрифта", KeyboardTypography.weightLabel(values.weight)) { choosingWeight = true }
            }
            group("Дымка при записи") {
                RecordingHazeSettings(values.mode, values.color, values.borders,
                    provider.keyboardControlsOnLeft, values.haze, ::save)
            }
            KeyboardAppearanceReset { saveProfile { KeyboardPreferences.resetAppearance(this) } }
        }
        if (section == Section.KEYS) {
            group("Раскладка") {
                KeyboardUtilityKeySettings(values.emojiKey, values.swapCommaAndUtility, values.hideLetterComma, values.hideLetterLanguage, ::save)
                divider()
                KeyboardDigitSettings(values.numbers, values.longPressDigits, ::save)
                divider()
                SymbolDeckSettings(prefs, ::save)
                divider()
                toggle("Подсказки спецсимволов", values.symbolHints,
                    summary = "Подписи на буквенной клавиатуре и обеих страницах цифр и знаков") {
                    save { putBoolean(KeyboardPreferences.SYMBOL_HINTS, it) }
                }
                divider()
                emojiSettings()
            }
            group("Поведение клавиш") {
                toggle("Буква над клавишей при нажатии", values.keyPressPreview) {
                    save { putBoolean(KeyboardPreferences.KEY_PRESS_PREVIEW, it) }
                }
                divider()
                KeyboardHoldSetting(values.symbolHoldMs) { value ->
                    save {
                        // Preserve the effective preview setting when changing a legacy hold duration.
                        putBoolean(KeyboardPreferences.KEY_PRESS_PREVIEW, values.keyPressPreview)
                        putInt(KeyboardPreferences.SYMBOL_HOLD_MS, value)
                    }
                }
                divider()
                row(stringResource(R.string.hardware_keyboard_setting), stringResource(values.hardwareKeyboardMode.label)) {
                    choosingHardwareKeyboard = true
                }
            }
        }
        if (section == Section.GESTURES) {
            group("Набор слов") {
                SettingsSwitchRow(title = "Набор свайпом",
                    summary = "Ведите по буквам слова, не отрывая палец.",
                    checked = values.wordSwipe, onCheckedChange = { enabled ->
                        save { KeyboardPreferences.setWordSwipe(this, enabled) }
                    })
                divider()
                SettingsSwitchRow(title = "Свайп по клавиатуре для удаления слова",
                    summary = "Проведи влево по буквам. Включение отключает набор свайпом, чтобы жесты не путались.",
                    checked = values.letterSwipeDelete, onCheckedChange = { enabled ->
                        save { KeyboardPreferences.setLetterSwipeDelete(this, enabled) }
                    })
                divider()
                row("След свайпа", values.trail.label) { choosingTrail = true }
            }
            group("Редактирование") {
                SettingsSwitchRow(title = "Прокрутка двумя пальцами",
                    summary = "Веди двумя пальцами вверх или вниз по клавиатуре. Не зависит от набора и удаления свайпом.",
                    checked = values.twoFingerScroll, onCheckedChange = { enabled ->
                        save { KeyboardPreferences.setTwoFingerScroll(this, enabled) }
                    })
                divider()
                toggle("Жесты по пробелу", values.spaceGestures,
                    "Свайп переключает язык. Удержите пробел и ведите палец, чтобы двигать курсор.") {
                    save { putBoolean(KeyboardPreferences.CURSOR, it) }
                }
                divider()
                if (values.spaceGestures) {
                    CursorZoneSettings()
                    divider()
                }
                toggle("Удаление слов жестом влево", values.gestureDelete, "Проведите влево от клавиши удаления.") {
                    save { putBoolean(KeyboardPreferences.GESTURE_DELETE, it) }
                }
                divider()
                SettingsSwitchRow(title = stringResource(R.string.keyboard_delete_acceleration),
                    summary = stringResource(R.string.keyboard_delete_acceleration_summary),
                    checked = values.deleteAcceleration, onCheckedChange = { save { putBoolean(DELETE_ACCELERATION, it) } })
            }
            group("Голосовая панель") {
                toggle("Жесты панели", values.panelGestures,
                    "Сверните клавиатуру свайпом вниз. Чтобы убрать последнюю вставку, проведите от птички к центру.") { enabled ->
                    save { putBoolean(KEYBOARD_PANEL_SWIPE, enabled).putBoolean(DELETE_DICTATION_GESTURE, enabled) }
                    KeyboardService.instance?.refreshKeyboardSettings()
                }
            }
            group("Обучение") {
                GestureExamplesLink(openGestures)
            }
        }
        if (section == Section.INPUT) {
            group("Автокоррекция") {
                toggle("Заглавная буква автоматически", values.autoCaps) { save { putBoolean(KeyboardPreferences.CAPITALS, it) } }
                divider()
                toggle("Исправлять опечатки", values.autoCorrect) { save { putBoolean(KEY_AUTO_CORRECT, it) } }
                toggle("Дополнять слово пробелом", values.spaceCompletion) { save { putBoolean(KEY_SPACE_COMPLETION, it) } }
                divider()
                toggle("Исправлять случайный Shift", values.accidentalShift, summary = "Ввод русских слов: одиночная случайная заглавная внутри слова перед проверкой орфографии. Имена, акронимы и сохранённые написания не меняются.") { save { putBoolean(KeyboardPreferences.ACCIDENTAL_SHIFT, it) } }
                divider()
                toggle("Точка по двойному пробелу", values.doubleSpacePeriod) { save { putBoolean(KeyboardPreferences.PERIOD, it) } }
            }
            group("Подсказки") {
                toggle("Показывать подсказки слов", values.suggestions) { save { putBoolean(KeyboardPreferences.SUGGESTIONS, it) } }
                divider()
                toggle("Подсказывать при наборе", values.typedSuggestions) { save { putBoolean(KeyboardPreferences.TYPED_SUGGESTIONS, it) } }
                divider()
                toggle("Нейросеть: следующее слово", values.neuralNext, summary = "Локальная русская модель. Работает после пробела, не отправляет текст в сеть. Отключение освобождает модель.") { save { putBoolean(KEY_NEURAL_NEXT, it) } }
                if (values.neuralNext) {
                    divider()
                    toggle("Выгружать нейросеть при простое", values.neuralIdle, summary = "Освобождает модель, даже если клавиатура открыта; следующее слово может появиться медленнее после паузы.") { save { putBoolean(KEY_NEURAL_IDLE, it) } }
                    if (values.neuralIdle) {
                        var showIdleChoice by remember { mutableStateOf(false) }
                        val labels = listOf("15 секунд", "30 секунд", "60 секунд", "2 минуты", "5 минут")
                        val index = NEURAL_IDLE_SECONDS.indexOf(values.neuralIdleSeconds).coerceAtLeast(0)
                        divider()
                        row("Выгружать через: ${labels[index]}") { showIdleChoice = true }
                        if (showIdleChoice) choices("Время простоя", labels, index, { showIdleChoice = false }) { chosen ->
                            save { putInt(KEY_NEURAL_IDLE_SECONDS, NEURAL_IDLE_SECONDS[chosen]) }
                        }
                    }
                }
            }
            group("Обрамление выделенного текста") {
                var wrapExpanded by rememberSaveable { mutableStateOf(false) }
                FeedSectionHeader("Настроить пары", expanded = wrapExpanded, onToggle = { wrapExpanded = !wrapExpanded })
                if (wrapExpanded) { divider(); KeyboardWrapSettings(prefs) }
            }
            group("Дополнительно") { sectionRow(Section.PERSONAL, open) }
        }
        if (section == Section.PERSONAL) {
            group("Личный словарь Android") {
                toggle("Использовать в клавиатуре", values.systemUserDictionary,
                    summary = "Слова и сокращения из системного словаря в подсказках клавиатуры") {
                    save { putBoolean(KeyboardPreferences.SYSTEM_USER_DICTIONARY, it) }
                }
                divider()
                row("Открыть личный словарь Android") {
                    try {
                        startActivity(Intent(android.provider.Settings.ACTION_USER_DICTIONARY_SETTINGS))
                    } catch (_: android.content.ActivityNotFoundException) {
                        Toast.makeText(this, "Личный словарь недоступен на этом устройстве", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            group("Личные подсказки клавиатуры") {
                toggle("Фильтр нецензурных слов", values.profanity) { save { putBoolean(KeyboardPreferences.PROFANITY, it) } }
                divider()
                SettingsSwitchRow(
                    title = "Запоминать исправления и продолжения",
                    summary = "Выученные слова и продолжения зашифрованы и хранятся только на этом телефоне. Серверы Говоруна их не получают.",
                    checked = values.learning,
                    onCheckedChange = { save { putBoolean("learn_words", it) } },
                )
                divider()
                row("Очистить личные подсказки") { clearing = true }
                divider()
                row(stringResource(R.string.keyboard_hidden_words)) { open(Section.BLOCKED_WORDS) }
            }
            group("Автозаполнение") {
                SettingsSwitchRow(title = "Подсказки над клавишами",
                    summary = "Показывать варианты от службы автозаполнения Android на клавиатуре.",
                    checked = values.inlineAutofill, onCheckedChange = { save { putBoolean(INLINE_AUTOFILL, it) } })
            }
        }
        if (choosingTrail) choices("След свайпа", TrailStyle.entries.map { it.label }, values.trail.ordinal,
            onDismiss = { choosingTrail = false }) { save { putString(TrailStyle.PREF, TrailStyle.entries[it].name) } }
        if (choosingHardwareKeyboard) choices(
            stringResource(R.string.hardware_keyboard_setting),
            HardwareKeyboardMode.entries.map { stringResource(it.label) },
            values.hardwareKeyboardMode.ordinal,
            onDismiss = { choosingHardwareKeyboard = false },
        ) { save { putString(HardwareKeyboardMode.PREF, HardwareKeyboardMode.entries[it].name) } }
        if (choosingWeight) choices("Толщина шрифта", KeyboardTypography.weights.map(KeyboardTypography::weightLabel),
            KeyboardTypography.weights.indexOf(values.weight), onDismiss = { choosingWeight = false }) {
            save { putInt(KeyboardTypography.WEIGHT, KeyboardTypography.weights[it]) }
        }
        if (clearing) AlertDialog(onDismissRequest = { clearing = false }, title = { Text("Очистить личные подсказки?") },
            text = { Text("Клавиатура забудет запомненные слова и продолжения.") },
            confirmButton = { TextButton(onClick = {
                clearing = false
                PersonalDictionary.clear(this) { success ->
                    Toast.makeText(this, if (success) "Личные подсказки очищены" else "Не удалось очистить личные подсказки", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Очистить") } }, dismissButton = { TextButton(onClick = { clearing = false }) { Text("Отмена") } })
    }
    @Composable
    private fun group(title: String, content: @Composable () -> Unit) {
        SettingsSearchAnchor(intent.getStringExtra(EXTRA_SETTINGS_ANCHOR) == title) { SettingsSection(title, content) }
    }

    @Composable
    private fun divider() = ProductDivider()

    @Composable
    private fun row(title: String, summary: String? = null, action: () -> Unit) {
        SettingsLinkRow(title = title, summary = summary, onClick = action)
    }

    @Composable
    private fun toggle(title: String, checked: Boolean, summary: String? = null, change: (Boolean) -> Unit) {
        SettingsSwitchRow(title = title, summary = summary, checked = checked, onCheckedChange = change)
    }
    @Composable
    private fun choices(title: String, items: List<String>, selected: Int, onDismiss: () -> Unit, choose: (Int) -> Unit) {
        ProductChoiceSheet(
            title = title,
            selected = selected,
            options = items.indices.toList(),
            optionLabel = items::get,
            onSelected = choose,
            onDismissRequest = onDismiss,
        )
    }

    companion object {
        private const val EXTRA_SETTINGS_SECTION = "ru.govorun.keyboard.SETTINGS_SECTION"
        val rootSections = listOf(Section.APPEARANCE, Section.KEYS, Section.INPUT, Section.GESTURES, Section.TOOLBAR, Section.SOUND)
        const val EXTRA_SETTINGS_ANCHOR = "ru.govorun.keyboard.SETTINGS_ANCHOR"
        fun sectionIntent(context: android.content.Context, section: Section, anchor: String = "") =
            Intent(context, SetupActivity::class.java).putExtra(EXTRA_SETTINGS_SECTION, section.name)
                .putExtra(EXTRA_SETTINGS_ANCHOR, anchor)
        internal const val OPEN_SETTINGS = "ru.govorun.keyboard.action.OPEN_SETTINGS"
        internal const val EXTRA_TOOLBAR = "keyboard_toolbar"
        internal const val EXTRA_PROOFREADING = "keyboard_proofreading"
    }
}
