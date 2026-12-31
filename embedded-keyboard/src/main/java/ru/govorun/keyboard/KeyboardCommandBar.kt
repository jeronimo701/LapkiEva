// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard

import android.animation.ValueAnimator
import android.content.Context
import android.content.SharedPreferences
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import com.product.ui.ProductTokens
import kotlin.math.roundToInt
import ru.govorun.keyboard.editor.KeyboardEditIcon
import ru.govorun.keyboard.editor.keyboardTextEditIcon
import ru.govorun.keyboard.ui.KeyboardPreferences
import ru.govorun.keyboard.ui.KeyboardStyleShortcut
import ru.govorun.keyboard.ui.KeyboardToolbarItem

enum class KeyboardEditState {
    UNAVAILABLE, READY, CHECKING, WORKING, UNDO, REDO;
    internal val pending get() = this == CHECKING || this == WORKING
}

class KeyboardToolActions internal constructor(
    internal val editState: () -> KeyboardEditState = { KeyboardEditState.UNAVAILABLE },
    internal val clipboardAvailable: () -> Boolean = { false },
    internal val clipboard: () -> Unit = {},
    internal val canSelectAll: () -> Boolean = { false },
    internal val selectAll: () -> Unit = {},
    internal val canCopySelection: () -> Boolean = { false },
    internal val copySelection: () -> Unit = {},
    internal val canAddDictationTerm: () -> Boolean = { false },
    internal val addDictationTerm: () -> Unit = {},
    internal val defaultEditAvailable: () -> Boolean = { false },
    internal val selfHostedEdits: () -> Boolean = { false },
    internal val shortcuts: () -> List<KeyboardStyleShortcut> = { emptyList() },
    internal val selection: () -> Pair<Int, Int>? = { null },
    internal val contextualRange: () -> Pair<Int, Int>? = { null },
    internal val shortEditMinimum: () -> Int? = { null },
    internal val editorRange: () -> Pair<Int, Int>? = { null },
    internal val applyEdit: (String, Pair<Int, Int>?) -> Unit = { _, _ -> },
    internal val toggleEdit: () -> Unit = {},
    internal val canRemember: () -> Boolean = { false },
    internal val remember: () -> Unit = {},
    internal val hasRecentDictation: () -> Boolean = { false },
    internal val rememberDictation: () -> Unit = {},
    internal val canMarkRecording: () -> Boolean = { false },
    internal val recordingMarked: () -> Boolean = { false },
    internal val markRecording: () -> Unit = {},
    internal val itDictationState: () -> Int? = { null },
    internal val toggleItDictation: () -> Boolean = { false },
    internal val dictationStyling: () -> Boolean? = { null },
    internal val displayedDictationStyling: () -> Boolean? = dictationStyling,
    internal val dictationStyleBlock: () -> String? = { null },
    internal val toggleDictationStyling: () -> Boolean = { false },
    internal val dictationStyleName: () -> String? = { null },
)

internal enum class KeyboardCommand(val label: Int, val icon: Int) {
    IMPROVE(R.string.keyboard_improve, com.product.ui.R.drawable.ic_keyboard_text_official),
    CLIPBOARD(R.string.keyboard_clipboard, R.drawable.ic_keyboard_clipboard),
    COMPACT(R.string.keyboard_compact_panel, R.drawable.ic_keyboard),
    SETTINGS(R.string.keyboard_command_settings, R.drawable.ic_keyboard_settings),
    DICTATION_DICTIONARY(R.string.keyboard_add_dictation_term, com.product.ui.R.drawable.ic_dict_tile),
    SELECT_ALL(R.string.keyboard_select_all, R.drawable.ic_keyboard_select_all),
    COPY(R.string.keyboard_copy_selection, R.drawable.ic_keyboard_copy),
    SWIPE_MODE(R.string.keyboard_command_swipe_mode, R.drawable.ic_keyboard_swipe_mode),
    IT_DICTATION(R.string.keyboard_it_dictation, com.product.ui.R.drawable.ic_it_code),
    FLOATING_KEYS(R.string.keyboard_command_floating_keys, R.drawable.ic_keyboard_float);

    companion object {
        const val ORDER = "keyboard_command_order"

    }
}

internal enum class KeyboardCommandPosition(val label: Int, val gravity: Int) {
    START(R.string.keyboard_command_align_start, Gravity.START),
    CENTER(R.string.keyboard_command_align_center, Gravity.CENTER_HORIZONTAL),
    END(R.string.keyboard_command_align_end, Gravity.END),
}

internal data class KeyboardCommandLayout(
    val order: List<String>,
    val hidden: Set<String>,
    val position: KeyboardCommandPosition,
) {
    val commands get() = order.mapNotNull { key -> KeyboardCommand.entries.firstOrNull { it.name == key } }
    val visible get() = commands.filterNot { it.name in hidden }

    fun show(command: KeyboardCommand) =
        copy(order = (order - command.name) + command.name, hidden = hidden - command.name)
    fun hide(command: KeyboardCommand) = copy(hidden = hidden + command.name)

    fun items(shortcuts: List<KeyboardStyleShortcut>, includeImprove: Boolean = true,
              selfHosted: Boolean = false): List<KeyboardToolbarItem> {
        val active = visible.filter { it != KeyboardCommand.IMPROVE || includeImprove }
            .map { KeyboardToolbarItem.Command(it, selfHosted) } + shortcuts.map { KeyboardToolbarItem.Style(it) }
        val byKey = active.associateBy(KeyboardToolbarItem::key)
        return (order.mapNotNull(byKey::get) + active).distinctBy(KeyboardToolbarItem::key)
    }

    fun move(active: List<KeyboardToolbarItem>, from: Int, to: Int): KeyboardCommandLayout {
        if (from !in active.indices || to !in active.indices || from == to) return this
        val reordered = active.map(KeyboardToolbarItem::key).toMutableList()
        reordered.add(to, reordered.removeAt(from))
        return copy(order = reordered + order.filterNot(reordered::contains))
    }

    fun add(shortcut: KeyboardStyleShortcut) = copy(order = (order - shortcut.key) + shortcut.key)
    fun remove(shortcut: KeyboardStyleShortcut) = copy(order = order - shortcut.key)

    fun write(editor: SharedPreferences.Editor, selfHosted: Boolean) =
        editor.putString(scoped(KeyboardCommand.ORDER, selfHosted), order.joinToString(","))
            .putStringSet(scoped(HIDDEN, selfHosted), hidden).putString(scoped(POSITION, selfHosted), position.name)

    companion object {
        private const val HIDDEN = "keyboard_commands_hidden"
        private const val POSITION = "keyboard_commands_position"
        private const val OWN_SUFFIX = "_self_hosted"
        private val keys = listOf(KeyboardCommand.ORDER, HIDDEN, POSITION)
        private val hiddenByDefault = setOf(KeyboardCommand.DICTATION_DICTIONARY.name,
            KeyboardCommand.SELECT_ALL.name, KeyboardCommand.COPY.name, KeyboardCommand.SWIPE_MODE.name,
            KeyboardCommand.FLOATING_KEYS.name)
        private fun scoped(key: String, selfHosted: Boolean) = if (selfHosted) key + OWN_SUFFIX else key
        fun isPreference(key: String?) = key in keys || key?.removeSuffix(OWN_SUFFIX) in keys
        fun defaults() = KeyboardCommandLayout(KeyboardCommand.entries.map(KeyboardCommand::name),
            hiddenByDefault, KeyboardCommandPosition.CENTER)

        // The previous version saved both layouts together. Snapshot that layout
        // before either panel can be edited, keeping the original Govorun keys.
        @Synchronized
        fun splitLegacyLayout(prefs: SharedPreferences) {
            if (prefs.contains(scoped(KeyboardCommand.ORDER, true))) return
            val layout = read(prefs, selfHosted = true, sourceSelfHosted = false)
            val editor = prefs.edit()
            layout.write(editor, selfHosted = true).apply()
        }

        fun reset(editor: SharedPreferences.Editor, selfHosted: Boolean) {
            keys.forEach { editor.remove(scoped(it, selfHosted)) }
            if (selfHosted) editor.putString(scoped(KeyboardCommand.ORDER, true), "")
        }

        fun hasCommands(prefs: SharedPreferences, selfHosted: Boolean, hasEdits: () -> Boolean): Boolean {
            val hidden = readHidden(prefs, selfHosted, prefs.getString(scoped(KeyboardCommand.ORDER, selfHosted), null))
            return KeyboardCommand.entries.any { it != KeyboardCommand.IMPROVE && it.name !in hidden } ||
                KeyboardCommand.IMPROVE.name !in hidden && hasEdits()
        }

        fun read(prefs: SharedPreferences, selfHosted: Boolean, sourceSelfHosted: Boolean = selfHosted): KeyboardCommandLayout {
            val saved = prefs.getString(scoped(KeyboardCommand.ORDER, sourceSelfHosted), null)
            val position = prefs.getString(scoped(POSITION, sourceSelfHosted), null)
            val keys = saved?.split(',').orEmpty().filter(String::isNotEmpty)
            val order = keys.mapNotNull { key ->
                when (key) {
                    "EDIT" -> KeyboardCommand.IMPROVE.name.takeUnless(keys::contains)
                    else -> key
                }
            }
            return KeyboardCommandLayout(
                (order.filterNot { it.startsWith("style:") && it.startsWith("style:own:") != selfHosted } +
                    defaults().order).distinct(),
                readHidden(prefs, sourceSelfHosted, saved),
                KeyboardCommandPosition.entries.firstOrNull { it.name == position } ?: KeyboardCommandPosition.CENTER,
            )
        }

        private fun readHidden(prefs: SharedPreferences, selfHosted: Boolean, savedOrder: String?): Set<String> {
            val savedKeys = savedOrder?.split(',').orEmpty()
            val storedHidden = prefs.getStringSet(scoped(HIDDEN, selfHosted), null).orEmpty()
            val hidden = storedHidden + (hiddenByDefault - savedKeys.toSet())
            // When the two old buttons were configured separately, preserve either visible action.
            return if ("EDIT" !in hidden && "EDIT" in savedKeys) {
                hidden - KeyboardCommand.IMPROVE.name
            } else hidden - "EDIT"
        }
    }
}

internal class KeyboardCommandBar(
    context: Context,
    private val actions: KeyboardToolActions,
    settings: () -> Unit,
    toggleMode: () -> Unit,
    openModes: (View) -> Boolean,
    openEditStyles: (View) -> Unit,
    private val onModeChanged: () -> Unit,
    private val toggleFloatingKeys: () -> Unit,
    private val floatingKeysActive: () -> Boolean,
) : FrameLayout(context) {
    private var manuallyOpen = false
    val open get() = manuallyOpen
    private var palette = Appearance.palette(context)
    private val dp = resources.displayMetrics.density

    private val commandRow = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    private val commandStrip = HorizontalScrollView(context).apply {
        isFillViewport = true
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        addView(commandRow, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
    }
    private val improve = KeyboardEditIcon(context) {}
    private val improveButton = improve.view.apply { setOnClickListener { pulseCommand(it); openEditStyles(it) } }
    private val clipboardButton = KeyboardIcons.headerButton(context, KeyboardCommand.CLIPBOARD.icon,
        context.getString(R.string.keyboard_clipboard), actions.clipboard).withCommandPulse(actions.clipboard)
    private val selectAllButton = KeyboardIcons.headerButton(context, KeyboardCommand.SELECT_ALL.icon,
        context.getString(R.string.keyboard_select_all), actions.selectAll).withCommandPulse(actions.selectAll).apply { tooltipText = contentDescription }
    private val copyButton = KeyboardIcons.headerButton(context, KeyboardCommand.COPY.icon,
        context.getString(R.string.keyboard_copy_selection), actions.copySelection).withCommandPulse(actions.copySelection).apply { tooltipText = contentDescription }
    private val collapseButton = KeyboardIcons.headerButton(context, KeyboardCommand.COMPACT.icon,
        context.getString(R.string.keyboard_fold_action)) {}.apply {
        setOnClickListener { pulseCommand(it); toggleMode() }
        setOnLongClickListener(openModes)
    }
    private val settingsButton = KeyboardIcons.headerButton(context, KeyboardCommand.SETTINGS.icon,
        context.getString(R.string.keyboard_command_settings), settings).withCommandPulse(settings)
    private val dictionaryButton = KeyboardIcons.headerButton(context, KeyboardCommand.DICTATION_DICTIONARY.icon,
        context.getString(R.string.keyboard_add_dictation_term), actions.addDictationTerm).withCommandPulse(actions.addDictationTerm).apply { tooltipText = contentDescription }
    private val swipeButton = KeyboardIcons.headerButton(context, KeyboardCommand.SWIPE_MODE.icon,
        context.getString(R.string.keyboard_command_swipe_mode), ::switchSwipeMode).withCommandPulse(::switchSwipeMode)
    private val itButton = KeyboardIcons.headerButton(context, KeyboardCommand.IT_DICTATION.icon,
        context.getString(R.string.keyboard_it_dictation), { actions.toggleItDictation(); updateItButton(true) })
    private fun updateItButton(available: Boolean) {
        val mode = actions.itDictationState()
        itButton.contentDescription = context.getString(when(mode) {
            3 -> R.string.keyboard_it_on
            2 -> R.string.keyboard_it_off
            else -> R.string.keyboard_it_missing
        })
        itButton.tooltipText = itButton.contentDescription
        itButton.isEnabled = available && mode != null && mode != 0
        itButton.alpha = if(mode == 3) 1f else .42f
        KeyboardIcons.tintHeaderButton(itButton, if(mode == 3) palette.accent else palette.muted)
    }
    private val floatingKeysButton = KeyboardIcons.headerButton(context, KeyboardCommand.FLOATING_KEYS.icon,
        context.getString(R.string.keyboard_command_floating_keys), ::switchFloatingKeys).withCommandPulse(::switchFloatingKeys)
    private fun switchFloatingKeys() {
        toggleFloatingKeys()
        updateFloatingKeysButton(floatingKeysButton.isEnabled)
        floatingKeysButton.announceForAccessibility(floatingKeysButton.contentDescription)
    }

    private fun updateFloatingKeysButton(available: Boolean) {
        val active = floatingKeysActive()
        floatingKeysButton.isSelected = active
        floatingKeysButton.setImageResource(if (active) R.drawable.ic_keyboard_dock else R.drawable.ic_keyboard_float)
        floatingKeysButton.contentDescription = context.getString(if (active) R.string.keyboard_command_dock_keys else R.string.keyboard_command_floating_keys)
        floatingKeysButton.tooltipText = floatingKeysButton.contentDescription
        floatingKeysButton.isEnabled = available
        floatingKeysButton.alpha = if (available) 1f else .38f
        KeyboardIcons.tintHeaderButton(floatingKeysButton, if (active) palette.accent else palette.muted)
    }

    private val buttons = mapOf(
        KeyboardCommand.IMPROVE to improveButton,
        KeyboardCommand.CLIPBOARD to clipboardButton,
        KeyboardCommand.SELECT_ALL to selectAllButton,
        KeyboardCommand.COPY to copyButton,
        KeyboardCommand.COMPACT to collapseButton,
        KeyboardCommand.SETTINGS to settingsButton,
        KeyboardCommand.DICTATION_DICTIONARY to dictionaryButton,
        KeyboardCommand.SWIPE_MODE to swipeButton,
        KeyboardCommand.IT_DICTATION to itButton,
        KeyboardCommand.FLOATING_KEYS to floatingKeysButton,
    )
    private var commandLayout: KeyboardCommandLayout? = null
    private val prefs = Appearance.prefs(context)
    private var renderedEditAvailable = false
    private var renderedShortcuts = emptyList<KeyboardStyleShortcut>()
    private var shortcutButtons = emptyMap<String, KeyboardEditIcon>()
    val hasCommands get() = KeyboardCommandLayout.hasCommands(prefs, actions.selfHostedEdits()) { actions.editState() != KeyboardEditState.UNAVAILABLE } || actions.shortcuts().isNotEmpty()
    private var tinted = false
    private var runningItem: String? = null
    private var editProgressLabel: String? = null
    fun setProgressLabel(label: String?) {
        editProgressLabel = label
        improve.setProgressLabel(label)
        shortcutButtons.values.forEach { it.setProgressLabel(label) }
    }
    val showsProgress get() = open && actions.editState() == KeyboardEditState.WORKING &&
        (runningItem in shortcutButtons || runningItem == KeyboardCommand.IMPROVE.name && improveButton.parent == commandRow)

    init {
        KeyboardCommandLayout.splitLegacyLayout(prefs)
        addView(commandStrip, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        buttons.values.forEach { it.background = null }
        refreshOrder()
        visibility = GONE
    }

    /** The history action occupies one side. Balance the other side while all commands still fit. */
    fun viewportWidth(availableDp: Float, actionDp: Float): Float {
        if (commandLayout?.position != KeyboardCommandPosition.CENTER) return availableDp
        val freeDp = (availableDp - commandRow.minimumWidth / dp).coerceAtLeast(0f)
        return availableDp - minOf(actionDp, freeDp)
    }

    /** Repeated header updates do not restart the reveal. Closing removes touch targets immediately. */
    fun setToolsVisible(show: Boolean) {
        val target = if (show) VISIBLE else GONE
        if (visibility == target) return
        commandStrip.animate().cancel()
        if (!show) {
            visibility = GONE
            commandStrip.alpha = 1f
            for (index in 0 until commandRow.childCount) resetCommandPulse(commandRow.getChildAt(index))
            return
        }
        val animate = isAttachedToWindow && ValueAnimator.areAnimatorsEnabled()
        commandStrip.alpha = if (animate) 0f else 1f
        visibility = VISIBLE
        if (animate) commandStrip.animate().alpha(1f).setDuration(150L).start()
    }

    override fun onDetachedFromWindow() {
        commandStrip.animate().cancel()
        commandStrip.alpha = 1f
        for (index in 0 until commandRow.childCount) resetCommandPulse(commandRow.getChildAt(index))
        super.onDetachedFromWindow()
    }

    fun toggle() {
        if (open) {
            reset()
        } else {
            manuallyOpen = true
            onModeChanged()
        }
    }

    fun reset() {
        val wasOpen = open
        manuallyOpen = false
        if (wasOpen) onModeChanged()
    }

    fun close() = reset()

    private var renderedSwipeMode: KeyboardPreferences.SwipeMode? = null

    private fun switchSwipeMode() {
        KeyboardPreferences.toggleSwipeMode(prefs)
        updateSwipeButton(swipeButton.isEnabled)
        swipeButton.announceForAccessibility(swipeButton.contentDescription)
    }

    private fun updateSwipeButton(available: Boolean) {
        val mode = KeyboardPreferences.swipeMode(prefs)
        if (renderedSwipeMode != mode) {
            renderedSwipeMode = mode
            val icon = when (mode) {
                KeyboardPreferences.SwipeMode.DELETE -> R.drawable.ic_backspace
                else -> R.drawable.ic_keyboard_swipe_mode
            }
            val label = when (mode) {
                KeyboardPreferences.SwipeMode.TYPE -> R.string.keyboard_swipe_mode_type
                KeyboardPreferences.SwipeMode.DELETE -> R.string.keyboard_swipe_mode_delete
                KeyboardPreferences.SwipeMode.OFF -> R.string.keyboard_swipe_mode_off
            }
            swipeButton.setImageResource(icon)
            KeyboardIcons.tintHeaderButton(swipeButton, palette.muted)
            swipeButton.contentDescription = context.getString(label)
            swipeButton.tooltipText = swipeButton.contentDescription
        }
        swipeButton.isEnabled = available
        swipeButton.alpha = if (!available || mode == KeyboardPreferences.SwipeMode.OFF) .42f else 1f
    }

    fun update(available: Boolean, p: Palette) {
        val clipboardAllowed = available && actions.clipboardAvailable()
        if (!open) return
        val retint = !tinted || p != palette
        if (retint) {
            palette = p
            tinted = true
            buttons.values.forEach { KeyboardIcons.tintHeaderButton(it, p.muted) }
        }
        refreshOrder(retint)
        updateSwipeButton(available)
        updateItButton(available)
        updateFloatingKeysButton(available)
        clipboardButton.isEnabled = clipboardAllowed
        clipboardButton.alpha = if (clipboardAllowed) 1f else .38f
        selectAllButton.isEnabled = available && actions.canSelectAll()
        selectAllButton.alpha = if (selectAllButton.isEnabled) 1f else .38f
        copyButton.isEnabled = available && actions.canCopySelection()
        copyButton.alpha = if (copyButton.isEnabled) 1f else .38f
        val dictionaryAllowed = actions.canAddDictationTerm()
        dictionaryButton.isEnabled = dictionaryAllowed
        dictionaryButton.alpha = if (dictionaryAllowed) 1f else .38f
        val state = if (available) actions.editState() else KeyboardEditState.UNAVAILABLE
        val busy = state == KeyboardEditState.WORKING
        if (!state.pending) runningItem = null
        val canEdit = available && !state.pending && state != KeyboardEditState.UNAVAILABLE
        val canChooseStyle = canEdit && actions.defaultEditAvailable()
        val provider = context.applicationContext as? EmbeddedVoiceProvider
        val modelReady = provider?.keyboardNeuralEditsAvailable ?: canChooseStyle
        KeyboardIcons.tintHeaderButton(improve.view, p.muted)
        val improveBusy = busy && runningItem == KeyboardCommand.IMPROVE.name
        improve.setProgressLabel(editProgressLabel)
        improve.render(enabled = available && !state.pending, muted = (!canChooseStyle || !modelReady) && !improveBusy, busy = improveBusy,
            labelOverride = if (!modelReady) provider?.keyboardEditUnavailableHint else null,
            readyIcon = keyboardTextEditIcon(actions.selfHostedEdits()))
        shortcutButtons.forEach { (key, button) ->
            button.setProgressLabel(editProgressLabel)
            button.render(enabled = canEdit, busy = busy && runningItem == key)
        }
    }

    private fun hasEdits() = actions.defaultEditAvailable()

    fun offersEdits() = hasEdits() && showsImprove()

    fun showsImprove() = KeyboardCommand.IMPROVE in KeyboardCommandLayout.read(prefs, actions.selfHostedEdits()).visible

    fun applyMenuStyle(style: KeyboardEditStyle, range: Pair<Int, Int>?, inTools: Boolean) =
        applyEdit(style.id, range, KeyboardCommand.IMPROVE.name.takeIf { inTools })

    fun activateStyle(shortcut: KeyboardStyleShortcut): Boolean =
        applyEdit(shortcut.style.id, actions.selection(), shortcut.key)

    private fun applyEdit(style: String, selection: Pair<Int, Int>?, item: String?): Boolean {
        val state = actions.editState()
        if (state.pending || state == KeyboardEditState.UNAVAILABLE) return false
        runningItem = item
        actions.applyEdit(style, selection)
        if (!actions.editState().pending) runningItem = null
        return true
    }

    private fun refreshOrder(retint: Boolean = false) {
        val layout = KeyboardCommandLayout.read(prefs, actions.selfHostedEdits())
        val shortcuts = actions.shortcuts()
        val includeEdit = manuallyOpen || actions.defaultEditAvailable()
        if (layout == commandLayout && shortcuts == renderedShortcuts && includeEdit == renderedEditAvailable && !retint) return
        commandLayout = layout
        renderedEditAvailable = includeEdit
        renderedShortcuts = shortcuts
        val active = layout.items(shortcuts, includeEdit)
        val slot = (ProductTokens.Size.TouchTarget.value * dp).roundToInt()
        commandRow.minimumWidth = slot * active.size
        commandRow.gravity = Gravity.CENTER_VERTICAL or layout.position.gravity
        for (index in 0 until commandRow.childCount) resetCommandPulse(commandRow.getChildAt(index))
        commandRow.removeAllViews()
        shortcutButtons = buildMap {
            for (item in active) {
                val button = when (item) {
                    is KeyboardToolbarItem.Command -> buttons.getValue(item.command)
                    is KeyboardToolbarItem.Style -> {
                        val shortcut = KeyboardEditIcon(context, item.name(context), item.icon) {}
                        shortcut.view.withCommandPulse { activateStyle(item.shortcut) }
                        put(item.key, shortcut)
                        shortcut.view.apply { KeyboardIcons.tintHeaderButton(this, item.ink(palette)) }
                    }
                }
                commandRow.addView(button, LinearLayout.LayoutParams(slot, LayoutParams.MATCH_PARENT))
            }
        }
        commandStrip.scrollTo(0, 0)
    }

    fun signalEditFailure() = improve.signalFailure()

}
