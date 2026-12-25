// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioRecord
import java.util.concurrent.atomic.AtomicBoolean

/** Per-capture audio routing. No system mode change, no Bluetooth scanning or arbitrary fallback. */
internal class LapkiMicRoute private constructor(
    private val manager: AudioManager?, private val preferred: AudioDeviceInfo?, private val ownsCommunication: Boolean,
    val mode: LapkiMicMode,
) : AutoCloseable {
    private val closed = AtomicBoolean(false)
    val expectedId get() = preferred?.id
    fun apply(recorder: AudioRecord): Boolean = preferred == null ||
        try { recorder.setPreferredDevice(preferred) } catch (_: RuntimeException) { false }
    fun routeId(recorder: AudioRecord): Int? = try { recorder.routedDevice?.id } catch (_: RuntimeException) { null }
    override fun close() {
        if (closed.compareAndSet(false, true) && ownsCommunication) runCatching { manager?.clearCommunicationDevice() }
    }
    companion object {
        private fun kind(device: AudioDeviceInfo): LapkiInputKind = when (device.type) {
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> LapkiInputKind.PHONE
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> LapkiInputKind.WIRED
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> LapkiInputKind.USB
            AudioDeviceInfo.TYPE_BLE_HEADSET -> LapkiInputKind.BLE
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> LapkiInputKind.SCO
            else -> LapkiInputKind.OTHER
        }
        fun open(context: Context, mode: LapkiMicMode): LapkiMicRoute? {
            if (mode == LapkiMicMode.AUTO) return LapkiMicRoute(null, null, false, mode)
            val manager = context.getSystemService(AudioManager::class.java) ?: return null
            val inputs = try { manager.getDevices(AudioManager.GET_DEVICES_INPUTS).filter { it.isSource } }
                catch (_: RuntimeException) { return null }
            val pick = selectLapkiInput(mode, inputs.map { LapkiInput(it.id, kind(it)) }) ?: return null
            val preferred = inputs.firstOrNull { it.id == pick.id } ?: return null
            // Explicit Bluetooth microphone may need a temporary communication selection.
            // Never change a call's mode; request only a matched sink and restore only our own request.
            var owns = false
            if (pick.kind == LapkiInputKind.BLE || pick.kind == LapkiInputKind.SCO) {
                try {
                    if (manager.mode == AudioManager.MODE_NORMAL) {
                        val candidates = manager.availableCommunicationDevices.filter { it.isSink && it.type == preferred.type }
                        val address = preferred.address
                        val matched = if (address.isNotBlank()) candidates.singleOrNull { it.address == address }
                            else candidates.singleOrNull()
                        if (matched != null && manager.communicationDevice?.id != matched.id)
                            owns = manager.setCommunicationDevice(matched)
                    }
                } catch (_: RuntimeException) { /* Direct input request may still work; actual route is verified. */ }
            }
            return LapkiMicRoute(manager, preferred, owns, mode)
        }
    }
}
