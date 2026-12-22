// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

internal enum class LapkiMicMode(val title: String, val description: String) {
    AUTO("Авто", "Системный выбор микрофона"),
    PHONE("Телефон", "Только встроенный микрофон устройства"),
    HEADSET("Гарнитура", "Только подключённая гарнитура с микрофоном");
    companion object { fun stored(value: String?) = entries.firstOrNull { it.name == value } ?: AUTO }
}
internal enum class LapkiInputKind { PHONE, WIRED, USB, BLE, SCO, OTHER }
internal data class LapkiInput(val id: Int, val kind: LapkiInputKind)
internal fun selectLapkiInput(mode: LapkiMicMode, devices: List<LapkiInput>): LapkiInput? = when (mode) {
    LapkiMicMode.AUTO -> null
    LapkiMicMode.PHONE -> devices.firstOrNull { it.kind == LapkiInputKind.PHONE }
    LapkiMicMode.HEADSET -> listOf(LapkiInputKind.WIRED, LapkiInputKind.USB, LapkiInputKind.BLE, LapkiInputKind.SCO)
        .firstNotNullOfOrNull { kind -> devices.firstOrNull { it.kind == kind } }
}
internal class LapkiMicTracker(private val expectedId: Int?, private val startMs: Long, private val waitMs: Long = 750L) {
    enum class Step { DISCARD, ACCEPT, FAIL }
    private var confirmed = false
    fun check(before: Int?, after: Int?, nowMs: Long): Step {
        if (expectedId == null) return Step.ACCEPT
        if (before == expectedId && after == expectedId) { confirmed = true; return Step.ACCEPT }
        if (confirmed || nowMs - startMs >= waitMs) return Step.FAIL
        return Step.DISCARD
    }
}
