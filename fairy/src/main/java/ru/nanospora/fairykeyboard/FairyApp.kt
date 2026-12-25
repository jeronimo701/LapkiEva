// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import com.product.ui.ProductTheme
import com.product.ui.SettingsLinkRow
import androidx.compose.runtime.Composable
import ru.govorun.keyboard.*

class FairyApp : Application(), EmbeddedVoiceProvider {
    override fun createVoice(service: InputMethodService, editor: KeyboardVoiceEditor,
        render: (String, Boolean) -> Unit, insert: (Long, String, DictationInsertionKind) -> Boolean
    ): EmbeddedVoice = FairyVoice(service, editor, render, insert)
    override fun addDictationTerm(term: String): DictationTermResult =
        LapkiDictationSettings.addTerm(this, term)

    override fun formatFinalDictation(context: Context, text: String, before: String, after: String): String =
        LapkiDictationSettings.insertion(context, text, before, after)

    override fun createBird(context: Context): EmbeddedBird = object : EmbeddedBird {
        private val icon = FairyIdleMarkView(context)
        override val view: View get() = icon
        override val onLeft get() = keyboardControlsOnLeft
        override var displayedInk = 0
            private set
        override fun render(phase: VoicePhase, foreground: Int, background: Int,
            themedRecordingInk: Int?, automatic: Boolean) {
            displayedInk = themedRecordingInk ?: foreground
            val skin = VoiceMark.load(context)
            val recording = phase == VoicePhase.LISTENING
            val dark = ColorUtils.calculateLuminance(background or (0xff shl 24)) < 0.4
            val res = if (recording) R.drawable.fairy_voice_wave else skin.drawable(dark)
            val idle = if (phase == VoicePhase.READY) skin.idleFrame(dark) else 0
            icon.show(res, idle, skin.gentleBlink)
            val tint = when {
                recording -> displayedInk
                skin.gentleBlink -> if (dark) 0xffe6ccff.toInt() else 0xff4b2a70.toInt()
                else -> foreground
            }
            icon.imageTintList = if (!recording && skin.colored) null
                else android.content.res.ColorStateList.valueOf(tint)
        }
    }
    override fun createKeyboardLayout(): EmbeddedKeyboardLayout = object : EmbeddedKeyboardLayout {
        override fun onEditorStart(info: EditorInfo?, restarting: Boolean, compact: Boolean,
            hardwareMode: HardwareKeyboardMode, landscapeOpensCompact: Boolean?) =
            if (restarting) compact else landscapeOpensCompact == true
        override fun onManualChange(info: EditorInfo?, compact: Boolean) {}
        override fun onPreferencesChanged(info: EditorInfo?, compact: Boolean,
            hardwareMode: HardwareKeyboardMode, landscapeOpensCompact: Boolean?) = compact
    }
    private fun open(context: Context, target: Class<*>) {
        context.startActivity(Intent(context, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    override fun openKeyboardSetupIfNeeded(context: Context) = false
    override fun openKeyboardPanelSettings(context: Context) = open(context, SetupActivity::class.java)
    override fun openDictationControls(context: Context) = open(context, FairySettings::class.java)
    override fun openGovorun(context: Context) = open(context, FairySettings::class.java)
    override fun openKeyboardEditAccess(context: Context, subscription: Boolean) = openGovorun(context)
    override val keyboardControlsOnLeft get() = Appearance.prefs(this).getBoolean("fairy_tools_left", false)
    override fun compactKeyboardOnVolumeHold() = false
    override val keyboardEditMinimumCharacters get() = 1
    override val keyboardEditMaximumCharacters get() = 540
    private fun hasPersonalRules() = LapkiDictationSettings.personalRules(this).isNotBlank()
    override val keyboardSmartEditsAvailable get() = hasPersonalRules() || SharedTextEdits.supported() || FairyModelLink.available(this)
    override fun keyboardEditStyleAvailable(style: String?): Boolean =
        if (style == "CUSTOM") hasPersonalRules() else SharedTextEdits.supported() || FairyModelLink.available(this)
    override fun keyboardEditStyles() = listOf(
        KeyboardEditStyle(KeyboardEditStyle.MINIMAL, "Исправить"),
        KeyboardEditStyle("BUSINESS", "Деловой"),
        KeyboardEditStyle("SHORT", "Коротко"),
        KeyboardEditStyle("FRIENDLY", "Дружелюбно"),
        KeyboardEditStyle("CLEAN", "Без слов-паразитов"),
        KeyboardEditStyle("CUSTOM", "Свои правила"),
        KeyboardEditStyle("BIBLICAL", "Библейский"),
        KeyboardEditStyle("YODA", "Йода"),
        KeyboardEditStyle("STONE", "Каменный век"),
        KeyboardEditStyle("RU_TO_EN", "Перевести на английский"),
        KeyboardEditStyle("EN_TO_RU", "Перевести на русский"),
    )
    override suspend fun setKeyboardControlsOnLeft(onLeft: Boolean): Boolean {
        Appearance.prefs(this).edit().putBoolean("fairy_tools_left", onLeft).apply()
        return true
    }
    override fun keyboardStatusTypeface(context: Context): Typeface? = null
    @Composable override fun KeyboardSettingsTheme(content: @Composable () -> Unit) = ProductTheme(content = content)

    @Composable override fun KeyboardSettingsExtras(section: String) {
        if (section == "APPEARANCE") {
            val activity = LocalContext.current as? android.app.Activity
            com.product.ui.SettingsSearchAnchor(activity?.intent?.getStringExtra(SetupActivity.EXTRA_SETTINGS_ANCHOR) == "voice-mark") {
                VoiceMarkSettings()
            }
        }
        val screen = LocalContext.current
        if (section == "KEYS") {
            val anchor = (screen as? android.app.Activity)?.intent?.getStringExtra(SetupActivity.EXTRA_SETTINGS_ANCHOR).orEmpty()
            PeriodKeySettings(screen, anchor)
        }
        if (section != "INPUT") return
        val target = "Typing"
        val context = LocalContext.current
        val title = "Свои автозамены"
        SettingsLinkRow(title = title, onClick = {
            context.startActivity(Intent(context, FairySettings::class.java).putExtra(FairySettings.EXTRA_SECTION, target))
        })
    }
}
