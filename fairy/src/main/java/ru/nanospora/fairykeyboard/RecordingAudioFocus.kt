// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.pm.ServiceInfo
import android.inputmethodservice.InputMethodService
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler

/** Owned by the IME's main thread; never controls a player directly. */
internal class RecordingAudioFocus(private val ime: InputMethodService, private val main: Handler) {
    private val audio = ime.getSystemService(AudioManager::class.java)
    private var request: AudioFocusRequest? = null
    private var foreground = false
    private var retry: Runnable? = null

    fun acquire() {
        release()
        val manager = audio ?: return
        val candidate = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build())
            .setOnAudioFocusChangeListener({}, main)
            .build()
        if (requestFocus(manager, candidate)) return
        // Android 15 restricts audio focus when another app owns the editor.
        // This is the IME that is actually recording. Promote only that active microphone
        // session, with a notification, and continue dictation if the OS denies promotion.
        if (Build.VERSION.SDK_INT < 35 || !promoteMicrophone()) return
        fun attempt(remaining: Int) {
            retry = null
            if (requestFocus(manager, candidate)) return
            if (remaining <= 0) {
                release()
            } else {
                val job = Runnable { attempt(remaining - 1) }
                retry = job
                main.postDelayed(job, 80)
            }
        }
        attempt(2)
    }

    private fun requestFocus(manager: AudioManager, candidate: AudioFocusRequest): Boolean {
        val accepted = try {
            manager.requestAudioFocus(candidate) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } catch (_: RuntimeException) {
            false
        }
        if (accepted) request = candidate
        return accepted
    }

    private fun promoteMicrophone(): Boolean {
        val notifications = ime.getSystemService(NotificationManager::class.java) ?: return false
        return try {
            notifications.createNotificationChannel(NotificationChannel(
                CHANNEL, ime.getString(R.string.lapki_recording_channel), NotificationManager.IMPORTANCE_LOW
            ).apply {
                setSound(null, null)
                setShowBadge(false)
            })
            val notification = Notification.Builder(ime, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle(ime.getString(R.string.lapki_recording_notification))
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .build()
            ime.startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            foreground = true
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    fun release() {
        retry?.let(main::removeCallbacks)
        retry = null
        val owned = request
        request = null
        if (owned != null) runCatching { audio?.abandonAudioFocusRequest(owned) }
        if (foreground) {
            foreground = false
            runCatching { ime.stopForeground(Service.STOP_FOREGROUND_REMOVE) }
        }
    }

    private companion object {
        const val CHANNEL = "lapki_dictation_recording"
        const val NOTIFICATION = 0x4C41
    }
}
