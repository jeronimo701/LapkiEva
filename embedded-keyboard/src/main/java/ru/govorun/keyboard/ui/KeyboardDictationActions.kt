// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.RippleDrawable
import android.widget.ImageButton
import androidx.core.graphics.ColorUtils
import com.product.ui.ProductTextStyleItem
import ru.govorun.keyboard.*
import ru.govorun.keyboard.editor.canUseTextTools

object KeyboardDictationActions {
    const val IMPROVE = "fairy_dictation_quick_improve"
    const val TRANSLATE = "fairy_dictation_quick_translate"
    const val NOTE = "fairy_dictation_quick_note"

    internal fun owns(key: String?) = key == IMPROVE || key == TRANSLATE || key == NOTE
}

internal fun KeyboardService.recentDictationText(): String? =
    if (canUseTextTools() && textImprovement.isInitialized())
        textImprovement.value.rememberableText(allowSelection = false) else null

internal fun KeyboardService.canMarkNotebookRecording() =
    visible && surfaceInitialized && !surface.numeric && !surface.emoji && !privateMode && !password &&
        isKeyboardToolTextField(currentInputEditorInfo) && toolPane?.visibility != android.view.View.VISIBLE &&
        voice.canRememberRecording

internal fun KeyboardService.saveNotebookText(value: String) {
    if (!voice.remember(value) { saved ->
            header.showNotice(if (saved) "Сохранено в Память Евы" else "Не удалось сохранить заметку")
        }) header.showNotice("Память Евы сейчас недоступна")
}

internal fun KeyboardHeader.showDictationTranslation(anchor: ImageButton) {
    if (active || recordingBar.dropAnimating || tools.editState().pending || !tools.hasRecentDictation()) return
    val target = tools.contextualRange() ?: return
    val styles = host.keyboardEditStyles().filter { it.id == "RU_TO_EN" || it.id == "EN_TO_RU" }
    if (styles.isEmpty()) return showNotice("Перевод недоступен")
    val actions = styles.map { style ->
        ProductTextStyleItem(style.name, {
            if (tools.contextualRange() == target && tools.hasRecentDictation()) tools.applyEdit(style.id, target)
        })
    }
    panelMenu.showEdit(anchor, "", actions, floatingVertical && compactMode, title = "Перевод")
}

internal fun tintDictationAction(button: ImageButton, palette: Palette, selected: Boolean = false) {
    val ink = if (!selected) palette.text
        else if (ColorUtils.calculateContrast(palette.accent, palette.background) >= 3) palette.accent
        else palette.text
    button.imageTintList = ColorStateList.valueOf(ink)
    val style = Triple(palette.pressed, ink, selected)
    if (button.tag != style) {
        button.tag = style
        val content = if (selected) Appearance.background(ColorUtils.setAlphaComponent(ink, 42), 18f) else null
        button.background = RippleDrawable(ColorStateList.valueOf(palette.pressed), content,
            Appearance.background(Color.WHITE, 18f))
    }
}