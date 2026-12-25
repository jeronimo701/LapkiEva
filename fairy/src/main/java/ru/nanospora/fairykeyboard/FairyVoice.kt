// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.media.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.inputmethod.EditorInfo
import ru.govorun.keyboard.*
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

internal class FairyVoice(private val service: InputMethodService, private val editor: KeyboardVoiceEditor,
    private val render: (String, Boolean) -> Unit,
    private val insert: (Long, String, DictationInsertionKind) -> Boolean) : EmbeddedVoice {
    private val main = Handler(Looper.getMainLooper())
    override val itDictationState: Int get() {
        if (!LapkiRnntStore.normal(service)) return 0
        if (!LapkiRnntStore.availableBoth(service)) {
            if (LapkiRnntStore.it(service)) LapkiRnntStore.selectIt(service,false)
            return 1
        }
        return if (LapkiRnntStore.it(service)) 3 else 2
    }
    override fun toggleItDictation(): Boolean {
        if (active) { editor.showDictationNotice("Сначала завершите диктовку"); return false }
        if (itDictationState < 2) { editor.showDictationNotice("Выберите RNNT и загрузите IT в настройках диктовки"); return false }
        LapkiRnntStore.selectIt(service, !LapkiRnntStore.it(service))
        return true
    }
    private val recordingAudioFocus = RecordingAudioFocus(service, main)
    private val link = FairyModelLink(service)
    private val directText = SharedTextEdits(service)
    private var cancelDirectText: (() -> Unit)? = null
    private val notebook = LocalRecordingNote(service)
    private var rememberThisRecording = false
    private var canAttachNote = false
    override val canRememberRecording get() = capturing && canAttachNote
    override val rememberRecordingSelected get() = rememberThisRecording
    override fun toggleRememberRecording(): Boolean {
        if (!canRememberRecording) return false
        rememberThisRecording = !rememberThisRecording
        return true
    }
    private var generation = 0L
    private var visible = false
    private var capture: Capture? = null
    private var voiceLease = false
    private fun releaseVoiceLease(){ if(voiceLease){ voiceLease=false; SharedGiga.endVoice() } }
    private var localWarmup: java.util.concurrent.Future<*>? = null
    private var localDecode: java.util.concurrent.Future<*>? = null
    override var phase = VoicePhase.READY
        private set
    override val active get() = phase == VoicePhase.LISTENING || phase == VoicePhase.PROCESSING
    override val capturing get() = phase == VoicePhase.LISTENING
    private class Capture(val recorder: AudioRecord, val route: LapkiMicRoute, val finish: AtomicBoolean = AtomicBoolean(false))
    override fun setVisible(visible: Boolean) {
        this.visible = visible
        if (!visible) { retryNote = null; cancel() }
    }
    override fun updateVolumeAvailability(available: Boolean) {}
    override fun prepare(editor: Long) {}
    override fun discardPreparation() {}
    override fun close() = cancel()
    override fun cancel() {
        generation++
        rememberThisRecording = false
        canAttachNote = false
        stopRecorder()
        cancelDirectText?.invoke(); cancelDirectText = null
        link.cancel()
        localWarmup?.cancel(false); localWarmup = null
        localDecode?.cancel(false); localDecode = null
        if (phase != VoicePhase.READY) state(VoicePhase.READY, "Готово")
    }
    private fun stopRecorder() {
        val c = capture
        capture = null
        if (c != null) {
            c.finish.set(true)
            runCatching { c.recorder.stop() }
            c.route.close()
        }
        recordingAudioFocus.release()
    }
    private fun state(value: VoicePhase, label: String) {
        phase = value
        if (value != VoicePhase.LISTENING && value != VoicePhase.PROCESSING) releaseVoiceLease()
        render(label, value == VoicePhase.LISTENING)
    }
    @SuppressLint("MissingPermission")
    override fun start(editor: Long, fixture: ByteArray?, trigger: DictationTrigger) {
        if (!visible || active || (service.currentInputEditorInfo?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0) return
        if (!LapkiRnntStore.localAny(service) && !SharedGiga.hasLocalSpeech(service) && !SharedGiga.providerInstalled(service) && !FairyModelLink.available(service)) {
            this.editor.showDictationNotice("Скачай модель речи в «Лапки → Модели и диктовка»"); return
        }
        if (service.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            this.editor.showDictationNotice("Разреши микрофон в настройках Лапок Евы"); return
        }
        val size = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (size <= 0) { this.editor.showDictationNotice("Микрофон недоступен"); return }
        val mode = LapkiMicMode.stored(LapkiDictationSettings.microphoneMode(service))
        val route = LapkiMicRoute.open(service, mode)
        if (route == null) { this.editor.showDictationNotice("${mode.title}: микрофон недоступен. Проверь подключение или выбери Авто"); return }
        val recorder = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(4096, size * 2))
        } catch (_: RuntimeException) { route.close(); this.editor.showDictationNotice("Микрофон недоступен"); return }
        if (!route.apply(recorder)) {
            recorder.release(); route.close(); this.editor.showDictationNotice("Не удалось выбрать микрофон: ${mode.title}"); return
        }
        if (!SharedGiga.beginVoice()) { recorder.release(); route.close(); this.editor.showDictationNotice("Дождись завершения операции с моделью"); return }
        voiceLease=true
        try { recorder.startRecording() } catch (_: RuntimeException) {
            releaseVoiceLease()
            recorder.release(); route.close(); this.editor.showDictationNotice("Микрофон недоступен"); return
        }
        if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            releaseVoiceLease()
            recorder.release(); route.close(); this.editor.showDictationNotice("Микрофон недоступен"); return
        }
        this.editor.beginDictationEditSession()
        val idx = ++generation
        val selectedModel = LapkiRnntStore.captureSelection(service)
        val running = Capture(recorder, route)
        capture = running
        rememberThisRecording = false
        canAttachNote = notebook.available()
        state(VoicePhase.LISTENING, if (route.expectedId == null) "Слушаю…" else "Проверяю микрофон…")
        if (LapkiDictationSettings.pauseMusic(service)) recordingAudioFocus.acquire()
        localWarmup = SharedGiga.prepare(service, selectedModel)
        Thread({
            val audio = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            val tracker = LapkiMicTracker(route.expectedId, SystemClock.uptimeMillis())
            var routeFailed = false
            var routeShown = route.expectedId == null
            try {
                while (!running.finish.get() && audio.size() < 1_920_000) {
                    val beforeRoute = route.expectedId?.let { route.routeId(recorder) }
                    val count = recorder.read(buffer, 0, minOf(buffer.size, 1_920_000 - audio.size()))
                    if (running.finish.get()) {
                        // Preserve the previous Auto-mode stop behavior; an explicit route
                        // must prove both sides of the read and cannot retain an uncertain final block.
                        if (route.expectedId == null && count > 0) audio.write(buffer, 0, count - count % 2)
                        break
                    }
                    if (count <= 0) { if (route.expectedId != null) routeFailed = true; break }
                    when (tracker.check(beforeRoute, route.expectedId?.let { route.routeId(recorder) }, SystemClock.uptimeMillis())) {
                        LapkiMicTracker.Step.DISCARD -> continue // No PCM retained until the real input is validated.
                        LapkiMicTracker.Step.FAIL -> { routeFailed = true; break }
                        LapkiMicTracker.Step.ACCEPT -> {
                            if (!routeShown) { routeShown = true; main.post {
                                if (idx == generation && capture === running && !running.finish.get()) state(VoicePhase.LISTENING, "Слушаю… · ${mode.title}")
                            } }
                            audio.write(buffer, 0, count - count % 2)
                        }
                    }
                }
            } catch (_: RuntimeException) {
                if (!running.finish.get() && route.expectedId != null) routeFailed = true
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
                route.close()
            }
            main.post {
                if (idx != generation || !visible) return@post
                if (capture === running) {
                    capture = null
                    recordingAudioFocus.release()
                }
                if (routeFailed) {
                    rememberThisRecording = false; canAttachNote = false
                    localWarmup?.cancel(false); localWarmup = null
                    state(VoicePhase.READY, "Маршрут микрофона изменился или недоступен: ${mode.title}. Запись отменена")
                    return@post
                }
                val pcm = audio.toByteArray()
                val saveNote = rememberThisRecording
                rememberThisRecording = false
                canAttachNote = false
                if (pcm.size < 3200 || !this.editor.isRecordingEditor(editor)) {
                    state(VoicePhase.READY, "Запись слишком короткая"); return@post
                }
                state(VoicePhase.PROCESSING, "Распознаю…")
                var resolved = false
                val deadline = Runnable {
                    if (!resolved && idx == generation && visible) {
                        resolved = true
                        localDecode?.cancel(false)
                        if (LapkiRnntStore.isRnnt(selectedModel)) {
                            LapkiRnntStore.selectIt(service,false)
                            if (selectedModel == LapkiRnntStore.NORMAL) LapkiRnntStore.selectNormal(service,false)
                            state(VoicePhase.READY, "RNNT: превышено время распознавания")
                            if (saveNote) saveRecording(idx, pcm, "")
                        } else if (this.editor.isRecordingEditor(editor)) fallback(editor, idx, pcm, saveNote)
                        else state(VoicePhase.READY, "Готово")
                    }
                }
                main.postDelayed(deadline, if (LapkiRnntStore.isRnnt(selectedModel)) 90_000 else if (FairyModelLink.available(service)) 20_000 else 45_000)
                localDecode = SharedGiga.recognize(service, selectedModel, pcm) { local, warning ->
                    main.removeCallbacks(deadline)
                    if (!resolved && idx == generation && visible) {
                        resolved = true
                        if (!this.editor.isRecordingEditor(editor)) state(VoicePhase.READY, "Готово")
                        else if (local == null) fallback(editor, idx, pcm, saveNote)
                        else if (local.isBlank()) {
                            state(VoicePhase.READY, "Речь не распознана")
                            if (saveNote) saveRecording(idx, pcm, "")
                        }
                        else {
                            val text = LapkiDictationSettings.transcript(service, local)
                            if (text.isNotEmpty()) insert(editor, text, DictationInsertionKind.FINAL)
                            state(VoicePhase.READY, "Готово")
                            if (saveNote) saveRecording(idx, pcm, text)
                        }
                        if (warning != null) this.editor.showDictationNotice(warning)
                    }
                }
            }
        }, "FairyMic").start()
    }
    private fun saveRecording(idx: Long, pcm: ByteArray, text: String) {
        // Final dictation insertion clears the captured editor token. Notice only in the same still-visible field.
        val connection = service.currentInputConnection
        notebook.save(pcm, text) { success ->
            if (idx == generation && visible && connection != null && service.currentInputConnection === connection)
                editor.showDictationNotice(if (success) "Аудио сохранено в Памяти Евы" else "Не удалось сохранить аудио в Память Евы")
        }
    }
    private fun fallback(editorId: Long, idx: Long, pcm: ByteArray, saveNote: Boolean) {
        if (SharedGiga.useLocalSpeech(service) && SharedGiga.hasLocalSpeech(service)) {
            state(VoicePhase.READY, "Не удалось распознать речь локальной моделью")
            if (saveNote) saveRecording(idx, pcm, "")
            return
        }
        val request = link.start(FairyModelLink.AUDIO, null, null, pcm) { status, result ->
            if (idx == generation && visible) {
                if (!editor.isRecordingEditor(editorId)) {
                    state(VoicePhase.READY, "Готово")
                    return@start
                }
                val transcript = if (status == "ok") LapkiDictationSettings.transcript(service, result.orEmpty()) else ""
                if (status == "ok" && transcript.isNotEmpty() && editor.isRecordingEditor(editorId)) {
                    insert(editorId, transcript, DictationInsertionKind.FINAL)
                    state(VoicePhase.READY, "Готово")
                } else state(VoicePhase.READY, if (status == "unavailable") "Модель в Тени недоступна" else "Не удалось распознать")
                if (saveNote) saveRecording(idx, pcm, transcript)
            }
        }
        if (request == null) {
            state(VoicePhase.READY, "Скачай модель речи в Мешочке или подключи Тень Евы")
            if (saveNote) saveRecording(idx, pcm, "")
        }
    }
    override fun stop(improve: Boolean) {
        if (!capturing) return
        stopRecorder()
        state(VoicePhase.PROCESSING, "Распознаю…")
    }
    private var retryNote: Pair<String, String>? = null
    override fun remember(text: String, completed: (Boolean) -> Unit): Boolean {
        if (!visible || active || text.isBlank() || text.length > 4000) return false
        val candidate = retryNote?.takeIf { it.first == text } ?:
            (text to (System.currentTimeMillis().toString().padStart(13, '0') + "-" +
                java.util.UUID.randomUUID().toString().replace("-", "")))
        retryNote = candidate
        return link.start(FairyModelLink.REMEMBER, text, candidate.second, null) { status, _ ->
            if (status == "ok") retryNote = null
            if (visible) completed(status == "ok")
        } != null
    }
    override fun checkImprovement(style: String?, reply: (String?) -> Unit): (() -> Unit)? {
        if (!visible || active) { reply("Смена стиля сейчас недоступна"); return null }
        if (style == "CUSTOM") { reply(null); return null }
        if (!SharedTextEdits.supported()) return checkFairyModel(reply)
        val epoch = generation
        var fallback: (() -> Unit)? = null
        val direct = directText.check { ready ->
            if (visible && !active && generation == epoch) {
                if (ready) reply(null) else fallback = checkFairyModel(reply)
            }
        }
        return { direct(); fallback?.invoke() }
    }

    private fun checkFairyModel(reply: (String?) -> Unit): (() -> Unit)? {
        val unavailable = "Для стилей и перевода скачай Qwen3.5 2B в Мешочке или подключи Тень Евы с Qwen."
        val unchecked = "Не удалось проверить Qwen. Проверь модель в настройках Тени Евы"
        if (!FairyModelLink.available(service)) { reply(unavailable); return null }
        var ready = false
        val stop = link.start(FairyModelLink.STATUS, null, null, null,
            models = { _, textModelReady -> ready = textModelReady }) { status, _ ->
            reply(when {
                status != "ok" -> unchecked
                ready -> null
                else -> "Скачай и выбери Qwen в настройках Тени Евы"
            })
        }
        if (stop == null) reply(unchecked)
        return stop
    }

    override fun improve(text: String, editor: EditorInfo, style: String?,
        completed: (TextImprovementResult) -> Boolean): (() -> Unit)? {
        if (!visible || active || text.isBlank() || text.length > 540) return null
        val option = if (style == null || style == KeyboardEditStyle.MINIMAL) "GRAMMAR" else style
        if (option == "CUSTOM") {
            val commands = LapkiDictationSettings.personalRules(service)
            if (commands.isBlank()) return null
            val epoch = generation
            val commit = Runnable {
                if (visible && !active && generation == epoch) {
                    val result = PersonalDictationCommands.apply(text, commands)
                    val status = if (result == text) TextImprovementStatus.UNCHANGED else TextImprovementStatus.OK
                    completed(TextImprovementResult(status, result))
                }
            }
            main.post(commit)
            return { main.removeCallbacks(commit) }
        }
        val epoch = generation
        val connection = service.currentInputConnection
        fun eligible() = visible && !active && generation == epoch &&
            connection != null && service.currentInputConnection === connection
        val guarded: (TextImprovementResult) -> Boolean = { result -> eligible() && completed(result) }
        if (!SharedTextEdits.supported()) return improveViaFairy(text, option, guarded)
        var fallback: (() -> Unit)? = null
        val direct = directText.run(text, option) { result ->
            if (eligible()) {
                if (result != null) guarded(result)
                else {
                    fallback = improveViaFairy(text, option, guarded)
                    if (fallback == null) guarded(TextImprovementResult(TextImprovementStatus.UNAVAILABLE))
                }
            }
        }
        val cancel = { direct(); fallback?.invoke(); Unit }
        cancelDirectText = cancel
        return cancel
    }

    private fun improveViaFairy(text: String, option: String,
        completed: (TextImprovementResult) -> Boolean): (() -> Unit)? {
        val kind = if (option == "RU_TO_EN" || option == "EN_TO_RU") FairyModelLink.TRANSLATE else FairyModelLink.STYLE
        return link.start(kind, text, option, null) { status, result ->
            val code = when (status) {
                "ok" -> TextImprovementStatus.OK
                "unchanged" -> TextImprovementStatus.UNCHANGED
                "unavailable" -> TextImprovementStatus.UNAVAILABLE
                else -> TextImprovementStatus.FAILED
            }
            if (visible) completed(TextImprovementResult(code, result))
        }
    }
}
