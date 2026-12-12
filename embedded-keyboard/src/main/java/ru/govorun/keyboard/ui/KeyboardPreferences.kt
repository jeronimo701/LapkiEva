// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.ui

import android.content.SharedPreferences
import android.content.res.Configuration
import ru.govorun.keyboard.KeyboardHeight
import ru.govorun.keyboard.KeyboardTypography

internal object KeyboardPreferences {
    const val HEIGHT = "height"
    const val PORTRAIT_HEIGHT = "height_portrait"
    const val LANDSCAPE_HEIGHT = "height_landscape"
    const val AUTO_BOTTOM = "keyboard_automatic_bottom"
    const val MANUAL_BOTTOM = "keyboard_manual_bottom_dp"
    const val BOTTOM_COMPRESSION = "keyboard_bottom_compression"
    val bottomCompressionSteps = (0..20 step 5).toList()
    fun bottomCompression(prefs: SharedPreferences) =
        bottomCompressionSteps.minBy { kotlin.math.abs(it - prefs.getInt(BOTTOM_COMPRESSION, 0).coerceIn(0, 20)) }
    val manualBottomSteps = (0..80 step 4).toList()
    private const val OLD_POSITION = "bottom_position"
    private const val LEGACY_BOTTOM_OFFSET = "bottom_offset_dp"
    val bottomPositionKeys = setOf(AUTO_BOTTOM, MANUAL_BOTTOM, OLD_POSITION, LEGACY_BOTTOM_OFFSET)
    const val FONT = "keyboard_font_size"
    const val KEY_DEPTH = "keyboard_key_depth"
    const val LAST_MANUAL_FONT = "keyboard_last_manual_font_size"
    const val WORD_SWIPE = "word_swipe"
    private const val LEGACY_BLACKBERRY = "fairy_bb_gestures"
    private const val LETTER_SWIPE_DELETE = "fairy_letter_swipe_delete"
    private const val PAIR_SCROLL = "fairy_two_finger_scroll"

    fun letterSwipeDelete(prefs: SharedPreferences) =
        prefs.getBoolean(LETTER_SWIPE_DELETE, prefs.getBoolean(LEGACY_BLACKBERRY, false))

    fun twoFingerScroll(prefs: SharedPreferences) =
        prefs.getBoolean(PAIR_SCROLL, prefs.getBoolean(LEGACY_BLACKBERRY, false))

    enum class SwipeMode { OFF, TYPE, DELETE }

    fun swipeMode(prefs: SharedPreferences): SwipeMode = when {
        letterSwipeDelete(prefs) -> SwipeMode.DELETE
        prefs.getBoolean(WORD_SWIPE, true) -> SwipeMode.TYPE
        else -> SwipeMode.OFF
    }

    fun wordSwipe(prefs: SharedPreferences) = swipeMode(prefs) == SwipeMode.TYPE
    fun isSwipeModePreference(key: String?) =
        key == WORD_SWIPE || key == LETTER_SWIPE_DELETE || key == LEGACY_BLACKBERRY

    // A single edit changes both flags; two-finger scroll is not a member of this mode.
    fun toggleSwipeMode(prefs: SharedPreferences) {
        val edit = prefs.edit()
        if (swipeMode(prefs) == SwipeMode.TYPE) setLetterSwipeDelete(edit, true)
        else setWordSwipe(edit, true)
        edit.apply()
    }

    fun setWordSwipe(editor: SharedPreferences.Editor, enabled: Boolean) {
        editor.putBoolean(WORD_SWIPE, enabled)
        if (enabled) editor.putBoolean(LETTER_SWIPE_DELETE, false)
    }

    fun setLetterSwipeDelete(editor: SharedPreferences.Editor, enabled: Boolean) {
        editor.putBoolean(LETTER_SWIPE_DELETE, enabled)
        if (enabled) editor.putBoolean(WORD_SWIPE, false)
    }

    fun setTwoFingerScroll(editor: SharedPreferences.Editor, enabled: Boolean) {
        editor.putBoolean(PAIR_SCROLL, enabled)
    }
    const val CURSOR = "space_cursor"
    const val SWAP_COMMA_AND_UTILITY = "swap_comma_and_utility"
    const val HIDE_LETTER_COMMA = "hide_letter_comma"
    const val HIDE_LETTER_LANGUAGE = "hide_letter_language"
    const val SYMBOLS_PREFER_NUMBERS = "keyboard_symbols_prefer_numbers"
    const val GESTURE_DELETE = "gesture_delete"
    const val CAPITALS = "auto_capitals"
    const val PERIOD = "double_space_period"
    const val KEY_PRESS_PREVIEW = "key_press_preview"
    const val SYMBOL_HOLD_MS = "symbol_hold_ms"
    const val DEFAULT_SYMBOL_HOLD_MS = 300
    const val MAX_SYMBOL_HOLD_MS = 500

    fun doubleSpacePeriod(prefs: SharedPreferences) = prefs.getBoolean(PERIOD, true)

    fun spaceGesturesEnabled(prefs: SharedPreferences) = prefs.getBoolean(CURSOR, true)

    fun compactInLandscape(prefs: SharedPreferences) = prefs.getBoolean(COMPACT_IN_LANDSCAPE, false)

    fun keyPressPreviewEnabled(prefs: SharedPreferences) =
        prefs.getBoolean(KEY_PRESS_PREVIEW, symbolHoldMs(prefs) > 0)

    fun symbolHoldMs(prefs: SharedPreferences) =
        prefs.getInt(SYMBOL_HOLD_MS, DEFAULT_SYMBOL_HOLD_MS).coerceIn(0, MAX_SYMBOL_HOLD_MS)

    const val LONG_PRESS_DIGITS = "long_press_digits"
    const val SYMBOL_HINTS = "letter_symbol_hints"
    fun symbolHints(prefs: SharedPreferences) = prefs.getBoolean(SYMBOL_HINTS, false)
    const val SOUND = "key_sound"
    const val SUGGESTIONS = "show_word_suggestions"
    const val TYPED_SUGGESTIONS = "typed_suggestions"
    const val SYSTEM_USER_DICTIONARY = "system_user_dictionary"
    const val PROFANITY = "filter_profanity"

    fun systemUserDictionaryEnabled(prefs: SharedPreferences) = prefs.getBoolean(SYSTEM_USER_DICTIONARY, false)

    fun heightKey(landscape: Boolean) = if (landscape) LANDSCAPE_HEIGHT else PORTRAIT_HEIGHT

    fun profile(c: Configuration): KeyboardScreenProfile = KeyboardScreenProfile.fromMetrics(
        c.orientation == Configuration.ORIENTATION_LANDSCAPE,
        c.smallestScreenWidthDp, c.screenWidthDp, c.screenHeightDp,
    )

    fun profileHeight(prefs: SharedPreferences, profile: KeyboardScreenProfile): Int {
        val landscape = profile == KeyboardScreenProfile.EXTERNAL_LANDSCAPE || profile == KeyboardScreenProfile.WIDE_LANDSCAPE
        return KeyboardHeight.nearestSelection(prefs.getInt(profile.key(KeyboardScreenProfile.Preference.HEIGHT), height(prefs, landscape)))
    }

    val profileWidthSteps = (65..100 step 5).toList()

    fun profileWidth(prefs: SharedPreferences, profile: KeyboardScreenProfile): Int =
        profileWidthSteps.minBy { kotlin.math.abs(it - prefs.getInt(profile.key(KeyboardScreenProfile.Preference.WIDTH), 100).coerceIn(65, 100)) }

    fun profileManualBottom(prefs: SharedPreferences, profile: KeyboardScreenProfile): Int =
        manualBottomSteps.minBy { kotlin.math.abs(it - prefs.getInt(profile.key(KeyboardScreenProfile.Preference.MANUAL_BOTTOM), manualBottom(prefs)).coerceIn(0, 80)) }

    fun profileCompression(prefs: SharedPreferences, profile: KeyboardScreenProfile): Int =
        bottomCompressionSteps.minBy { kotlin.math.abs(it - prefs.getInt(profile.key(KeyboardScreenProfile.Preference.BOTTOM_COMPRESSION), bottomCompression(prefs)).coerceIn(0, 20)) }

    fun split(prefs: SharedPreferences, profile: KeyboardScreenProfile): Boolean =
        prefs.getBoolean(profile.key(KeyboardScreenProfile.Preference.LAYOUT), false)

    fun resetAppearance(editor: SharedPreferences.Editor) {
        listOf("mode", "color", "borders", KEY_DEPTH, KEY_RECORDING_EFFECT, KEY_HAZE_ENABLED, KEY_HAZE_COLOR, KEY_HAZE_BRIGHTNESS,
            HEIGHT, PORTRAIT_HEIGHT, LANDSCAPE_HEIGHT, FONT, LAST_MANUAL_FONT, KeyboardTypography.WEIGHT,
        ).forEach(editor::remove)
        (bottomPositionKeys + BOTTOM_COMPRESSION).forEach(editor::remove)
        KeyboardAccentKeys.preferenceKeys.forEach(editor::remove)
        for (profile in KeyboardScreenProfile.values()) {
            for (field in KeyboardScreenProfile.Preference.values()) editor.remove(profile.key(field))
        }
    }

    fun height(prefs: SharedPreferences, landscape: Boolean): Int {
        // Published versions saved one scale. Each orientation inherits it until edited.
        val inherited = prefs.getInt(HEIGHT, KeyboardHeight.DEFAULT)
        return KeyboardHeight.nearestSelection(prefs.getInt(heightKey(landscape), inherited))
    }

    fun automaticBottom(prefs: SharedPreferences) = prefs.getBoolean(
        AUTO_BOTTOM, false,
    )

    fun manualBottom(prefs: SharedPreferences): Int {
        val saved = when {
            prefs.contains(MANUAL_BOTTOM) -> prefs.getInt(MANUAL_BOTTOM, 0)
            prefs.contains(OLD_POSITION) -> when (prefs.getString(OLD_POSITION, null)) {
                "LOW" -> 0
                "HIGH" -> 16
                else -> 8
            }
            // The compact base moved down by roughly 2 dp after the original offset slider.
            prefs.contains(LEGACY_BOTTOM_OFFSET) -> prefs.getInt(LEGACY_BOTTOM_OFFSET, 0).coerceIn(0, 16) + 2
            else -> 12
        }
        return manualBottomSteps.minBy { kotlin.math.abs(it - saved) }
    }

    fun extraBottomDp(prefs: SharedPreferences) = if (automaticBottom(prefs)) 0 else manualBottom(prefs)

    val fontPercentages = 70..200
    val fontChoices = listOf(85, 100, 115, 130, 150, 180, 200)
}
