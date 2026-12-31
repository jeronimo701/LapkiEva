// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.util.concurrent.CancellationException

/** State lives in the IME process, shared with Settings but independent of its lifecycle. */
internal object SpeechDownloadWork {
    private val lease = SpeechDownloadLease()
    data class State(val token: Long = 0, val model: String = "", val title: String = "",
        val phase: String = "", val percent: Int? = null, val outcome: String? = null) {
        val active get() = token != 0L && outcome == null
        val cancelling get() = phase == "Отмена…"
    }
    private val mutable = MutableStateFlow(State())
    val states = mutable.asStateFlow()
    @Synchronized fun claim(model: String, title: String): Long {
        val token = lease.claim()
        if (token != 0L) mutable.value = State(token, model, title, "Подготовка…")
        return token
    }
    fun owns(token: Long) = lease.owns(token)
    fun stopped(token: Long) = lease.stopped(token)
    @Synchronized fun update(token: Long, phase: String, percent: Int?): Boolean {
        if (stopped(token)) return false
        val next = mutable.value.copy(phase = phase, percent = percent)
        if (next == mutable.value) return false
        mutable.value = next
        return true
    }
    @Synchronized fun cancel(token: Long): Boolean {
        if (!lease.cancel(token)) return false
        mutable.value = mutable.value.copy(phase = "Отмена…", percent = null)
        return true
    }
    @Synchronized fun finish(token: Long, result: String) {
        if (lease.finish(token)) mutable.value = mutable.value.copy(phase = "", percent = null, outcome = result)
    }
}

/** Only starts from a visible Settings action; no receiver, scheduler, boot or automatic redelivery. */
internal class LapkiSpeechDownloadService : Service() {
    companion object {
        private const val START = "ru.nanospora.fairykeyboard.SPEECH_DOWNLOAD_START"
        private const val CANCEL = "ru.nanospora.fairykeyboard.SPEECH_DOWNLOAD_CANCEL"
        private const val CHANNEL = "lapki_speech_downloads"
        private const val NOTIFICATION = 6194
        private const val TOKEN = "token"
        private const val MODEL = "model"
        private const val REPLACE = "replace"
        private const val RESUME_ID = "resumeId"
        private fun journal(context: Context) = context.getSharedPreferences("lapki_speech_background_work",0)
        // Notice only; never schedules or starts a transfer after process death.
        fun takeInterrupted(context: Context): String? {
            if (SpeechDownloadWork.states.value.active || LapkiSpeechDownload.active(context)>=0) return null
            val title = journal(context).getString("active_title", null) ?: return null
            journal(context).edit().remove("active_title").commit()
            return title + ": загрузка была прервана. Повторите её вручную."
        }
        fun start(context: Context, model: String, title: String, replace: Boolean, resumeId: Long = -1): Boolean {
            if(context !is Activity || context.isFinishing || context.isDestroyed)return false
            val token = SpeechDownloadWork.claim(model, title)
            if (token == 0L) return false
            return try {
                context.startForegroundService(Intent(context, LapkiSpeechDownloadService::class.java)
                    .setAction(START).putExtra(TOKEN, token).putExtra(MODEL, model)
                    .putExtra(REPLACE, replace).putExtra(RESUME_ID, resumeId))
                true
            } catch (_: RuntimeException) {
                SpeechDownloadWork.finish(token, "Не удалось запустить фоновую загрузку.")
                false
            }
        }
        fun cancel(context: Context, token: Long) {
            // Cancelling the worker is independent of service redelivery or a notification permission.
            if (!SpeechDownloadWork.cancel(token)) return
            runCatching { context.startService(Intent(context, LapkiSpeechDownloadService::class.java)
                .setAction(CANCEL).putExtra(TOKEN, token)) }
        }
    }
    private val main = Handler(Looper.getMainLooper())
    private var currentToken = 0L
    private var thread: Thread? = null
    @Volatile private var destroyed = false
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val token = intent?.getLongExtra(TOKEN, 0L) ?: 0L
        if (intent?.action == CANCEL) {
            if (token == currentToken && SpeechDownloadWork.cancel(token)) publish()
            if (currentToken == 0L) stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action != START || !SpeechDownloadWork.owns(token)) {
            if (currentToken == 0L) stopSelf()
            return START_NOT_STICKY
        }
        if (currentToken != 0L) return START_NOT_STICKY
        currentToken = token
        val model = intent?.getStringExtra(MODEL).orEmpty()
        val replace = intent?.getBooleanExtra(REPLACE, false) ?: false
        val resumeId = intent?.getLongExtra(RESUME_ID, -1L) ?: -1L
        try {
            val nm = requireNotNull(getSystemService(NotificationManager::class.java))
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Загрузка моделей диктовки", NotificationManager.IMPORTANCE_LOW))
            startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } catch (_: RuntimeException) {
            SpeechDownloadWork.finish(token, "Не удалось запустить фоновую загрузку.")
            currentToken = 0L
            stopSelf()
            return START_NOT_STICKY
        }
        thread = Thread({ runDownload(token, model, replace, resumeId) }, "LapkiSpeechDownload").also { it.start() }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        val state = SpeechDownloadWork.states.value
        val open = PendingIntent.getActivity(this, 0, Intent(this, FairySettings::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(FairySettings.EXTRA_SECTION, "Voice"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val cancel = PendingIntent.getService(this, state.token.toInt(), Intent(this, LapkiSpeechDownloadService::class.java)
            .setAction(CANCEL).putExtra(TOKEN, state.token), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val suffix = state.percent?.let { " " + it + "%" }.orEmpty()
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Лапки Евы: " + state.title)
            .setContentText(state.phase + suffix)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .setProgress(100, state.percent ?: 0, state.percent == null)
            .apply { if (!state.cancelling) addAction(Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel, "Отменить", cancel).build()) }
            .build()
    }
    private fun publish() {
        if (!destroyed && currentToken != 0L) runCatching {
            getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION, notification())
        }
    }
    private fun report(token: Long, phase: String, percent: Int? = null) {
        if (SpeechDownloadWork.update(token, phase, percent)) main.post { if (currentToken == token) publish() }
    }

    private fun runDownload(token: Long, model: String, replace: Boolean, resumeId: Long) {
        val app = applicationContext
        val stop = java.util.function.BooleanSupplier { SpeechDownloadWork.stopped(token) }
        var dmId = -1L
        var result = "Модель проверена и установлена."
        try {
            journal(app).edit().putString("active_title", SpeechDownloadWork.states.value.title).commit()
            if (stop.getAsBoolean()) throw CancellationException()
            val speech = SharedGiga.Speech.values().firstOrNull { it.id == model }
            if (speech != null) {
                val old = LapkiSpeechDownload.active(app)
                if (resumeId >= 0) {
                    if (old != resumeId || LapkiSpeechDownload.activeModel(app) != speech)
                        throw IOException("Saved download unavailable")
                    dmId = resumeId
                } else {
                    if (old >= 0) throw IOException("Another saved download active")
                    dmId = LapkiSpeechDownload.start(app, speech, replace)
                }
                var committed = false
                while (!stop.getAsBoolean()) {
                    val stage = LapkiSpeechDownload.progress(app, dmId)
                    when (stage.status()) {
                        LapkiSpeechDownload.READY -> {
                            val uri = LapkiSpeechDownload.file(app, dmId) ?: throw IOException("Archive unavailable")
                            report(token, "Проверка и распаковка…")
                            LapkiLocalSpeechStore.install(app, speech, uri, stop, { }, LapkiSpeechDownload.reinstall(app))
                            committed = true
                            break
                        }
                        LapkiSpeechDownload.FAILED -> throw IOException("Download failed")
                        LapkiSpeechDownload.WAITING -> {
                            report(token, "Ожидание системной загрузки", stage.percent().takeIf { it < 100 })
                            Thread.sleep(700)
                        }
                        else -> {
                            val percent = stage.percent()
                            if(percent>=100)report(token,"Ожидание архива…")
                            else report(token, "Скачивание", percent)
                            Thread.sleep(700)
                        }
                    }
                }
                if (!committed) throw CancellationException()
            } else {
                if (resumeId >= 0 || LapkiSpeechDownload.active(app) >= 0)
                    throw IOException("Another saved download active")
                if (model != LapkiRnntStore.BASE_ID && model != LapkiRnntStore.DEV_ID)
                    throw IOException("Unknown model")
                if (model == LapkiRnntStore.DEV_ID && !LapkiRnntStore.available(app, LapkiRnntStore.BASE_ID))
                    throw IOException("RNNT base required")
                report(token, "Скачивание", 0)
                LapkiRnntStore.download(app, model, stop, { value ->
                    if (value >= 100) report(token, "Проверка и установка…")
                    else report(token, "Скачивание", value.coerceIn(0, 99))
                })
            }
        } catch (_: CancellationException) {
            result = "Загрузка отменена. Ранее установленные модели сохранены."
        } catch (_: Exception) {
            result = if (stop.getAsBoolean()) "Загрузка отменена. Ранее установленные модели сохранены."
                else if (SharedGiga.busy()) "Завершите диктовку и повторите загрузку."
                else "Загрузка или проверка не завершилась. Проверьте интернет и свободное место."
        } finally {
            if (dmId >= 0) runCatching { LapkiSpeechDownload.clear(app, dmId) }
            runCatching { journal(app).edit().remove("active_title").commit() }
            val outcome = result
            main.post {
                SpeechDownloadWork.finish(token, outcome)
                if (currentToken == token) {
                    currentToken = 0
                    thread = null
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15 dataSync budget exhausted: cancel the existing worker and stop promptly.
        SpeechDownloadWork.cancel(currentToken)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onDestroy() {
        destroyed = true
        if (currentToken != 0L) SpeechDownloadWork.cancel(currentToken)
        super.onDestroy()
    }
}
