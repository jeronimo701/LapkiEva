// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.Executors

/** Probe descriptors and the signed Shadow STATUS service, never load weights or send editor text. */
internal class TextEditModelReadiness(context: Context) {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "LapkiModelReadiness").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
    }
    private val shadowLink = FairyModelLink(app)
    data class State(val direct: Boolean = false, val shadow: Boolean = false)
    @Volatile var state = State()
        private set
    @Volatile var checking = false
        private set
    private var lastChecked = -1L
    private var callback: (() -> Unit)? = null

    fun refresh(onChanged: () -> Unit) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { refresh(onChanged) }
            return
        }
        if (checking) { callback = onChanged; return }
        val now = SystemClock.elapsedRealtime()
        if (lastChecked >= 0L && now - lastChecked < 5000L) return
        callback = onChanged
        checking = true
        worker.execute {
            // directReady opens and closes a validated read-only descriptor, not the model runtime session.
            val direct = runCatching { SharedTextEdits.directReady(app) }.getOrDefault(false)
            val hasShadow = !direct && runCatching { FairyModelLink.available(app) }.getOrDefault(false)
            main.post {
                if (direct || !hasShadow) {
                    finish(State(direct, false))
                } else {
                    var ready = false
                    val request = runCatching {
                        shadowLink.start(FairyModelLink.STATUS, null, null, null,
                            models = { _, llm -> ready = llm }) { status, _ ->
                            finish(State(false, status == "ok" && ready))
                        }
                    }.getOrNull()
                    if (request == null && checking) finish(State())
                }
            }
        }
    }

    private fun finish(next: State) {
        if (!checking) return
        val changed = state != next || lastChecked < 0L
        state = next
        lastChecked = SystemClock.elapsedRealtime()
        checking = false
        val action = callback
        callback = null
        if (changed) action?.invoke()
    }
}
