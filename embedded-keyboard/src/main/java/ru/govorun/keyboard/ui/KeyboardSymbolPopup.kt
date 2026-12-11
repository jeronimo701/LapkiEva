package ru.govorun.keyboard.ui

import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import kotlin.math.roundToInt
import ru.govorun.keyboard.Appearance
import ru.govorun.keyboard.KeyArea
import ru.govorun.keyboard.KeyboardSurface
import ru.govorun.keyboard.KeyboardTypography
import ru.govorun.keyboard.SymbolVariants

/** A non-focusable IME subwindow: the editor keeps focus while the held finger selects a symbol. */
internal class KeyboardSymbolPopup(private val source: KeyboardSurface, private val commit: (String, Boolean) -> Unit) {
    private var window: PopupWindow? = null
    private val buttons = mutableListOf<TextView>()
    private val rowButtons = mutableListOf<List<TextView>>()
    private var stableRows = false
    private var fromLetterPunctuation = false
    private var selected: TextView? = null
    private var defaultButton: TextView? = null
    private val anchor = RectF()
    private var originX = 0f
    private val location = IntArray(2)
    val isShowing get() = window?.isShowing == true

    fun show(key: KeyArea, variants: SymbolVariants, upper: Boolean): Boolean {
        dismiss()
        if (!source.isAttachedToWindow) return false
        val density = source.resources.displayMetrics.density
        val multipleRows = variants.rows.size > 1
        stableRows = variants.stableRows
        val letterPunctuation = source.letterPunctuationLayout && (key.value == "." || source.isLetter(key))
        fromLetterPunctuation = letterPunctuation
        val padding = ((if (multipleRows) 11 else 13) * density).roundToInt()
        val margin = (4 * density).roundToInt()
        val cellDp = if (multipleRows) 40 else 44
        val columns = variants.rows.maxOf { it.size }
        val cell = minOf((cellDp * density).roundToInt(), (source.width - 2 * (margin + padding)) / columns)
        if (cell <= 0) return false
        val palette = Appearance.palette(source.context)
        val body = LinearLayout(source.context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(padding, padding, padding, padding)
            accessibilityPaneTitle = "Дополнительные символы"
        }
        variants.rows.forEach { values ->
            val row = LinearLayout(source.context)
            values.forEach { value ->
                val button = TextView(source.context).apply {
                    tag = value
                    text = if (upper) value.uppercase() else value
                    contentDescription = value
                    typeface = KeyboardTypography.typeface(context)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    includeFontPadding = false
                    setTextColor(palette.text)
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, minOf(28 * density, cell * .68f))
                    setOnClickListener { dismiss(); commit(value, letterPunctuation) }
                }
                buttons.add(button)
                row.addView(button, LinearLayout.LayoutParams(cell, cell))
            }
            rowButtons.add((0 until row.childCount).map { row.getChildAt(it) as TextView })
            body.addView(row)
        }
        val width = columns * cell + 2 * padding
        val height = variants.rows.size * cell + 2 * padding
        val popup = PopupWindow(body, width, height, false).apply {
            setBackgroundDrawable(GradientDrawable().apply {
                setColor(palette.key)
                cornerRadius = height / 2f
            })
            elevation = 2 * density
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            windowLayoutType = WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG
            setIsLaidOutInScreen(true)
            setIsClippedToScreen(true)
            isOutsideTouchable = true
            setOnDismissListener {
                if (window === this) this@KeyboardSymbolPopup.dismiss()
                (source.overlayHost ?: source).invalidate()
            }
        }
        source.getLocationOnScreen(location)
        anchor.set(key.rect)
        originX = if (source.down === key) source.downX else anchor.centerX()
        val defaultRow = variants.rows.first { variants.default in it }
        val column = defaultRow.indexOf(variants.default) + (columns - defaultRow.size) / 2f
        val minX = location[0] + margin
        val maxX = (location[0] + source.width - width - margin).coerceAtLeast(minX)
        val x = (location[0] + key.rect.centerX() - padding - (column + .5f) * cell)
            .roundToInt().coerceIn(minX, maxX)
        val y = (location[1] + key.rect.top - height - margin).roundToInt().coerceAtLeast(padding)
        window = popup
        try {
            popup.showAtLocation(source, Gravity.TOP or Gravity.LEFT, x, y)
        } catch (_: WindowManager.BadTokenException) {
            dismiss()
            return false
        }
        defaultButton = if (stableRows) {
            // The popup is shifted towards the screen to stay visible. Use its real
            // outlined row, not the first value in the preferences, as the origin.
            val nearestRow = rowButtons.last()
            val relativeX = location[0] + originX - x - padding - (columns - nearestRow.size) * cell / 2f
            nearestRow[StablePopupHit.nearCell(relativeX, cell.toFloat(), nearestRow.size)]
        } else buttons.first { it.tag == variants.default }
        select(defaultButton)
        return true
    }

    fun move(x: Float, y: Float) {
        val initial = defaultButton ?: return
        source.getLocationOnScreen(location)
        val sourceLeft = location[0]
        val screenX = sourceLeft + x
        val screenY = location[1] + y
        if (stableRows) {
            if (y > anchor.bottom) { select(null); return }
            // Resolve physical rows and columns by screen coordinates. Apply small
            // hysteresis on both axes so a finger resting on a border doesn't flicker.
            val previous = selected
            val cells = rowButtons.map { it.first() }
            if (cells.any { it.height == 0 || it.width == 0 }) return
            val centersY = FloatArray(cells.size) { i ->
                val cell = cells[i]
                cell.getLocationOnScreen(location)
                location[1] + cell.height / 2f
            }
            val previousRow = if (previous == null) -1 else rowButtons.indexOfFirst { it.contains(previous) }
            val slop = minOf(5f * source.resources.displayMetrics.density, cells.first().height * .22f)
            val rowIndex = StablePopupHit.nearest(screenY, centersY, previousRow, slop)
            val row = rowButtons[rowIndex]
            val centersX = FloatArray(row.size) { i ->
                val cell = row[i]
                cell.getLocationOnScreen(location)
                location[0] + cell.width / 2f
            }
            val previousColumn = if (previous == null) -1 else row.indexOf(previous)
            select(row[StablePopupHit.nearest(screenX, centersX, previousColumn, slop)])
            return
        }
        val direct = buttons.firstOrNull { button ->
            button.getLocationOnScreen(location)
            screenX >= location[0] && screenX < location[0] + button.width &&
                screenY >= location[1] && screenY < location[1] + button.height
        }
        if (direct != null || y > anchor.bottom) {
            select(direct)
            return
        }
        val symbols = source.isSymbolPage
        if (!symbols && anchor.contains(x, y)) return
        initial.getLocationOnScreen(location)
        val rowTop = location[1]
        val projectedX = if (symbols) {
            sourceLeft + symbolDragX(x, originX, location[0] - sourceLeft + initial.width / 2f, source.width)
        } else screenX
        val next = buttons.lastOrNull { button ->
            button.getLocationOnScreen(location)
            (!symbols || location[1] == rowTop) && projectedX >= location[0] &&
                projectedX < location[0] + button.width && screenY >= location[1] + button.height
        }
        select(next ?: initial.takeIf { initial.width == 0 && anchor.contains(x, y) })
    }

    fun finish(x: Float, y: Float) {
        move(x, y)
        val value = selected?.tag as? String
        val punctuation = fromLetterPunctuation
        dismiss()
        if (value != null) commit(value, punctuation)
    }

    fun dismiss() {
        val popup = window
        window = null
        buttons.clear()
        rowButtons.clear()
        stableRows = false
        fromLetterPunctuation = false
        selected = null
        defaultButton = null
        popup?.dismiss()
    }

    private fun select(next: TextView?) {
        if (selected === next) return
        val palette = Appearance.palette(source.context)
        selected?.apply {
            isSelected = false
            setTextColor(palette.text)
            background = null
        }
        selected = next
        next?.apply {
            isSelected = true
            setTextColor(palette.onAccent)
            background = GradientDrawable().apply {
                cornerRadius = 100 * source.resources.displayMetrics.density
                setColor(palette.accent)
            }
        }
    }
}

/** Map the two sides of the touch origin to the two sides of the default cell. */
internal fun symbolDragX(x: Float, originX: Float, defaultX: Float, width: Int): Float {
    val edge = if (x < originX) 0f else width.toFloat()
    val travel = edge - originX
    return if (travel == 0f) defaultX else defaultX + (x - originX) / travel * (edge - defaultX)
}
