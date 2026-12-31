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
import java.io.IOException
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
    private val textProgressLease = QwenProgressLease()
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
    private var processingPcm: LongDictationPcm? = null
    private var chunkDeadline: Runnable? = null
    private fun closeProcessing() {
        chunkDeadline?.let(main::removeCallbacks); chunkDeadline = null
        processingPcm?.let { runCatching { it.close() } }; processingPcm = null
    }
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
        closeProcessing()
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
        if (service.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            if (trigger == DictationTrigger.TAP && fixture == null) {
                if (!LapkiMicPermissionActivity.open(service))
                    this.editor.showDictationNotice("Микрофон: Лапки Евы → Модели и диктовка → Разрешения")
            } else {
                this.editor.showDictationNotice("Нажми значок микрофона, чтобы дать разрешение")
            }
            return
        }
        LapkiMicPermissionActivity.clearIfGranted(service)
        if (!LapkiRnntStore.localAny(service) && !SharedGiga.hasLocalSpeech(service) && !SharedGiga.providerInstalled(service) && !FairyModelLink.available(service)) {
            this.editor.showDictationNotice("Скачай модель речи в «Лапки → Модели и диктовка»"); return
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
        val minutes = LapkiDictationSettings.durationMinutes(service)
        val chunkSeconds = if (!LapkiRnntStore.localAny(service) && !SharedGiga.hasLocalSpeech(service) && !SharedGiga.providerInstalled(service)) minOf(60,LapkiDictationSettings.debugChunkSeconds(service)) else LapkiDictationSettings.debugChunkSeconds(service)
        val running = Capture(recorder, route)
        capture = running
        rememberThisRecording = false
        canAttachNote = notebook.available()
        state(VoicePhase.LISTENING, if (route.expectedId == null) "Слушаю…" else "Проверяю микрофон…")
        if (LapkiDictationSettings.pauseMusic(service)) recordingAudioFocus.acquire()
        localWarmup = SharedGiga.prepare(service, selectedModel)
        Thread({
            var spool: LongDictationPcm? = null
            val buffer = ByteArray(4096)
            val tracker = LapkiMicTracker(route.expectedId, SystemClock.uptimeMillis())
            var routeFailed = false
            var captureFailed = false
            var routeShown = route.expectedId == null
            var segments: List<LongDictationPcm.Segment> = emptyList()
            try {
                val audio = LongDictationPcm(service.cacheDir, minutes)
                spool = audio
                while (!running.finish.get() && audio.size() < audio.limit()) {
                    val beforeRoute = route.expectedId?.let { route.routeId(recorder) }
                    val count = recorder.read(buffer, 0, minOf(buffer.size, audio.limit() - audio.size()))
                    if (running.finish.get()) {
                        if (route.expectedId == null && count > 0) audio.append(buffer, count - count % 2)
                        break
                    }
                    if (count <= 0) { if (route.expectedId != null) routeFailed = true else captureFailed = true; break }
                    when (tracker.check(beforeRoute, route.expectedId?.let { route.routeId(recorder) }, SystemClock.uptimeMillis())) {
                        LapkiMicTracker.Step.DISCARD -> continue
                        LapkiMicTracker.Step.FAIL -> { routeFailed = true; break }
                        LapkiMicTracker.Step.ACCEPT -> {
                            if (!routeShown) { routeShown = true; main.post {
                                if (idx == generation && capture === running && !running.finish.get()) state(VoicePhase.LISTENING, "Слушаю: "+mode.title)
                            } }
                            audio.append(buffer, count - count % 2)
                        }
                    }
                }
            } catch (_: IOException) { captureFailed = true }
              catch (_: RuntimeException) {
                if (!running.finish.get()) {
                    if (route.expectedId != null) routeFailed = true else captureFailed = true
                }
              } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                runCatching { route.close() }
            }
            val audio = spool
            if (!routeFailed && !captureFailed && audio != null && audio.size() >= 3200)
                try { segments = audio.plan(if (selectedModel == "whisper-tiny") minOf(chunkSeconds,30) else chunkSeconds) } catch (_: IOException) { captureFailed = true }
            main.post {
                if (idx != generation || !visible) { runCatching { audio?.close() }; return@post }
                if (capture === running) {
                    capture = null
                    recordingAudioFocus.release()
                }
                if (routeFailed || captureFailed || audio == null || segments.isEmpty() || !this.editor.isRecordingEditor(editor)) {
                    runCatching { audio?.close() }
                    rememberThisRecording = false; canAttachNote = false
                    localWarmup?.cancel(false); localWarmup = null
                    state(VoicePhase.READY, when {
                        routeFailed -> "Микрофон изменился или недоступен: "+mode.title+". Запись отменена"
                        captureFailed -> "Запись прервана микрофоном или хранилищем"
                        else -> "Запись слишком короткая"
                    })
                    return@post
                }
                processingPcm = audio
                val saveNote = rememberThisRecording
                rememberThisRecording = false
                canAttachNote = false
                val effectiveSeconds = if (selectedModel == "whisper-tiny") minOf(chunkSeconds,30) else chunkSeconds
                processChunks(editor, idx, selectedModel, audio, segments, effectiveSeconds, saveNote)
            }
        }, "FairyMic").start()
    }
    /** One in-flight bounded chunk; only one FINAL commit after all chunks succeed. */
    private fun processChunks(editorId: Long, idx: Long, selectedModel: String,
        audio: LongDictationPcm, initialChunks: List<LongDictationPcm.Segment>, initialSeconds: Int, saveNote: Boolean) {
        var chunks = LongDictationPcm.work(initialChunks, initialSeconds).toMutableList()
        var smallestFallback = initialSeconds
        var refinements = 0
        val all = StringBuilder()
        val pieces = ArrayList<String>()
        var warned: String? = null
        var legacy = false
        var activeModel = selectedModel
        fun valid() = idx == generation && visible && processingPcm === audio && this.editor.isRecordingEditor(editorId)
        fun finish(label: String, successful: Boolean) {
            if (processingPcm !== audio) return
            val eligible = valid()
            val wholeResult = successful && eligible && runCatching {
                val connection = service.currentInputConnection ?: return@runCatching false
                connection.getSelectedText(0).isNullOrEmpty() &&
                    DictationFinalPunctuation.standalone(
                        connection.getTextBeforeCursor(128, 0)?.toString() ?: return@runCatching false,
                        connection.getTextAfterCursor(128, 0)?.toString() ?: return@runCatching false)
            }.getOrDefault(false)
            val text = if (successful && eligible) LapkiDictationSettings.transcript(service,
                DictationFinalPunctuation.compose(pieces, wholeResult && LapkiDictationSettings.cleanup(service)),
                wholeResult) else ""
            val note = if (saveNote && eligible && audio.size() <= LongDictationPcm.NOTE_LIMIT) runCatching { audio.note() }.getOrNull() else null
            val tooLong = saveNote && eligible && successful && audio.size() > LongDictationPcm.NOTE_LIMIT
            val recovered = !successful && eligible && all.isNotBlank()
            if (recovered) RecoveryText.keep(all.toString())
            closeProcessing()
            localDecode = null
            if (text.isNotEmpty()) insert(editorId, text, DictationInsertionKind.FINAL)
            state(VoicePhase.READY, when {
                recovered -> "Ошибка распознавания; доступен восстановленный фрагмент"
                successful && text.isEmpty() -> "Речь не распознана"
                else -> label
            })
            if (note != null) saveRecording(idx, note, text)
            if (eligible && !successful) {
                this.editor.showDictationNotice(if (recovered)
                    "Запись распознана не полностью. Готовый текст сохранён в возврате; неполный текст не вставлен."
                    else warned ?: label)
            } else if (eligible && successful) {
                val notices = listOfNotNull(
                    if (tooLong) "Память Евы принимает аудио до 1 мин." else null,
                    if (smallestFallback < initialSeconds) "Часть уменьшена до "+smallestFallback+" сек; вся запись распознана." else null,
                    warned
                )
                if (notices.isNotEmpty()) this.editor.showDictationNotice(notices.joinToString(" "))
            }
        }
        fun next(i: Int) {
            if (!valid()) { finish("Готово", false); return }
            if (i == chunks.size) { finish("Готово", true); return }
            state(VoicePhase.PROCESSING, "Распознаю: "+(i+1)+"/"+chunks.size)
            val item = chunks[i]
            val pcm = try { audio.read(item.segment()) } catch (_: IOException) { finish("Ошибка чтения записи", false); return }
            var done = false
            fun deliver(text: String?) {
                if (done || processingPcm !== audio) return
                done = true
                chunkDeadline?.let(main::removeCallbacks); chunkDeadline = null
                if (!valid()) { finish("Готово", false); return }
                if (text == null) { finish("Не удалось распознать всю запись", false); return }
                LongDictationPcm.join(all, text)
                pieces.add(text)
                next(i + 1)
            }
            fun viaLegacy() {
                if (done || !valid()) { deliver(null); return }
                if (pcm.size > LongDictationPcm.NOTE_LIMIT) {
                    if (i != 0) { deliver(null); return }
                    // Legacy protocol accepts no more than one minute. Restart segmentation
                    // before any recognized part was accepted; no partial insertion or truncation.
                    chunks = try { LongDictationPcm.work(audio.plan(60),60).toMutableList() } catch (_: IOException) { deliver(null); return }
                    done = true
                    legacy = true
                    smallestFallback = minOf(smallestFallback,60)
                    next(0)
                    return
                }
                legacy = true
                val request = link.start(FairyModelLink.AUDIO, null, null, pcm) { status, result ->
                    deliver(if (status == "ok") result.orEmpty() else null)
                }
                if (request == null) deliver(null)
            }
            if (legacy) { viaLegacy(); return }
            val deadline = Runnable {
                if (done || processingPcm !== audio) return@Runnable
                if (!valid()) { deliver(null); return@Runnable }
                localDecode?.cancel(false)
                warned = "Превышено время распознавания части "+(i+1)+"/"+chunks.size
                deliver(null)
            }
            chunkDeadline = deadline
            main.postDelayed(deadline, LongDictationPcm.deadlineMs(LapkiRnntStore.isRnnt(activeModel),pcm.size))
            localDecode = SharedGiga.recognize(service, activeModel, pcm) { local, warning, retrySmaller ->
                if (!done && valid()) {
                    chunkDeadline?.let(main::removeCallbacks); chunkDeadline = null
                    if (local == null && retrySmaller && refinements < 128) {
                        val smaller = try { audio.smaller(item) } catch (_: IOException) { emptyList() }
                        if (smaller.isNotEmpty()) {
                            refinements++
                            smallestFallback = minOf(smallestFallback,smaller.first().ceiling())
                            // Same failed span only; all previous transcript parts remain untouched.
                            chunks.removeAt(i); chunks.addAll(i,smaller)
                            done = true
                            localDecode = null
                            next(i)
                            return@recognize
                        }
                    }
                    if (warning != null) warned = warning
                    if (LapkiRnntStore.isRnnt(activeModel) && local != null) activeModel = LapkiRnntStore.captureSelection(service)
                    if (local == null && !retrySmaller && i == 0 && !(SharedGiga.useLocalSpeech(service) && SharedGiga.hasLocalSpeech(service))) viaLegacy()
                    else deliver(local)
                } else if (!done && processingPcm === audio) deliver(null)
            }
        }
        next(0)
    }
    private fun saveRecording(idx: Long, pcm: ByteArray, text: String) {
        // Final dictation insertion clears the captured editor token. Notice only in the same still-visible field.
        val connection = service.currentInputConnection
        notebook.save(pcm, text) { success ->
            if (idx == generation && visible && connection != null && service.currentInputConnection === connection)
                editor.showDictationNotice(if (success) "Аудио сохранено в Памяти Евы" else "Не удалось сохранить аудио в Память Евы")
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
        if (LapkiTranslation.external(service, style)) {
            val epoch = generation
            return LapkiTranslation.check(service) { ready ->
                if (visible && !active && generation == epoch)
                    reply(if (ready) null else LapkiTranslation.unavailableHint(service))
            }
        }
        val customPrompt = style?.let { QwenCustomStyles.promptOverride(service, it) }
        val directRequired = customPrompt != null
        val customUnavailable = "Для своего промпта нужна модель Qwen 2B из Мешочка."
        if (!SharedTextEdits.supported()) {
            if (directRequired) { reply(customUnavailable); return null }
            return checkFairyModel(reply)
        }
        val epoch = generation
        var fallback: (() -> Unit)? = null
        val direct = directText.check { ready ->
            if (visible && !active && generation == epoch) {
                if (ready) reply(null) else if (directRequired) reply(customUnavailable) else fallback = checkFairyModel(reply)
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
        if (!visible || active || text.isBlank()) return null
        if (text.length > LlmEditChunks.MAX_TOTAL) {
            completed(TextImprovementResult(TextImprovementStatus.TOO_LONG))
            return null
        }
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
        val customPrompt = QwenCustomStyles.promptOverride(service, option)
        val owner = textProgressLease.begin()
        val connection = service.currentInputConnection
        fun eligible() = visible && !active && generation == epoch && textProgressLease.owns(owner) &&
            connection != null && service.currentInputConnection === connection
        fun progress(index: Int, total: Int) {
            if (eligible()) this.editor.updateTextEditProgress(index, total)
        }
        fun clearProgress() {
            if (textProgressLease.end(owner)) {
                cancelDirectText = null
                this.editor.updateTextEditProgress(0, 0)
            }
        }
        val guarded: (TextImprovementResult) -> Boolean = { result ->
            try {
                // The signed legacy service owns its prompts; verify its short rewrite locally as well.
                val checked = if (result.status == TextImprovementStatus.OK && !result.needsPreview) {
                    val value = LlmEditPolicy.validate(text, result.text, option)
                    when {
                        value == null -> TextImprovementResult(TextImprovementStatus.FAILED)
                        value == text.trim() -> TextImprovementResult(TextImprovementStatus.UNCHANGED)
                        else -> TextImprovementResult(TextImprovementStatus.OK, value, needsPreview = true)
                    }
                } else result
                eligible() && completed(checked)
            } finally { clearProgress() }
        }
        if (LapkiTranslation.external(service, option)) {
            // Selected external translator route never reaches direct Qwen or signed Shadow.
            var done = false
            val stop = LapkiTranslation.translate(service, text, option, ::progress) { result ->
                done = true
                guarded(result)
            }
            val cancel = { stop(); clearProgress() }
            if (!done) cancelDirectText = cancel
            return cancel
        }
        if (LlmEditChunks.requiresBatch(text))
            return improveChunks(text, option, customPrompt, ::eligible, ::progress, ::clearProgress, guarded)
        progress(1, 1)
        if (!SharedTextEdits.supported()) {
            if (customPrompt != null) { guarded(TextImprovementResult(TextImprovementStatus.UNAVAILABLE)); return null }
            val remote = improveViaFairy(text, option, guarded)
            if (remote == null) { clearProgress(); return null }
            val cancel = { remote(); clearProgress() }
            cancelDirectText = cancel
            return cancel
        }
        var fallback: (() -> Unit)? = null
        val direct = directText.run(text, option, customPrompt) { result ->
            if (eligible()) {
                if (result != null) guarded(result)
                else {
                    fallback = if (customPrompt == null) improveViaFairy(text, option, guarded) else null
                    if (fallback == null) guarded(TextImprovementResult(TextImprovementStatus.UNAVAILABLE))
                }
            }
        }
        val cancel = { direct(); fallback?.invoke(); clearProgress() }
        cancelDirectText = cancel
        return cancel
    }


    /** One UI transaction for all chunks. The signed legacy service is called serially. */
    private fun improveChunks(text: String, option: String, customPrompt: String?, eligible: () -> Boolean,
                              updateProgress: (Int, Int) -> Unit, clearProgress: () -> Unit,
                              completed: (TextImprovementResult) -> Boolean): (() -> Unit)? {
        val parts = LlmEditChunks.split(text)
        if (parts == null) {
            completed(TextImprovementResult(TextImprovementStatus.TOO_LONG))
            return null
        }
        var cancelled = false
        var finished = false
        var cancelPart: (() -> Unit)? = null
        val total = parts.count { it.process() }
        fun live() = !cancelled && !finished && eligible()
        fun progress(index: Int) {
            if (live()) updateProgress(index, total)
        }
        fun finish(result: LlmEditChunks.Result) {
            if (!live()) return
            finished = true
            cancelPart = null
            cancelDirectText = null
            val translation = option == "RU_TO_EN" || option == "EN_TO_RU"
            val warning = if (result.failures() > 0 || result.protectedParts() > 0) {
                val action = if (translation) "Переведено" else "Обработано"
                (if (total > 0) action + " " + (total - result.failures()) + "/" + total + ". "
                 else "Нет текста для обработки. ") +
                    if (result.protectedParts() > 0) "Исходных фрагментов: " + (result.failures() + result.protectedParts()) + "."
                    else "Неудачные части сохранены в исходном виде."
            } else null
            val status = when {
                result.text() != text -> TextImprovementStatus.OK
                result.failures() > 0 -> TextImprovementStatus.FAILED
                else -> TextImprovementStatus.UNCHANGED
            }
            if (status != TextImprovementStatus.OK && warning != null) editor.showDictationNotice(warning)
            completed(TextImprovementResult(status, result.text(), needsPreview = true, previewNotice = warning))
        }
        val assembly = LlmEditChunks.Assembly(text, parts)
        var at = 0
        var calls = 0
        lateinit var next: Runnable
        next = Runnable {
            if (!live()) return@Runnable
            while (at < parts.size && !parts[at].process()) assembly.append(parts[at++], null)
            if (at == parts.size) {
                finish(assembly.finish())
                return@Runnable
            }
            val part = parts[at++]
            progress(++calls)
            val handle = improveViaFairy(part.core(), option) callback@{ response ->
                if (!live()) return@callback false
                cancelPart = null
                val validated = when (response.status) {
                    TextImprovementStatus.OK -> LlmEditPolicy.validate(part.core(), response.text, option)
                    TextImprovementStatus.UNCHANGED -> part.core()
                    else -> null
                }
                assembly.append(part, validated)
                if (response.status == TextImprovementStatus.UNAVAILABLE) finish(assembly.preserveRest())
                else main.post(next)
                true
            }
            if (handle == null) {
                assembly.append(part, null)
                finish(assembly.preserveRest())
            } else cancelPart = handle
        }
        val cancel = {
            cancelled = true
            main.removeCallbacks(next)
            cancelPart?.invoke()
            cancelPart = null
            clearProgress()
        }
        cancelDirectText = cancel
        if (total > 0) progress(1)
        if (total == 0) main.post(next)
        else if (SharedTextEdits.supported()) {
            cancelPart = directText.runChunks(text, parts, option, customPrompt, ::progress) { result ->
                if (live()) {
                    cancelPart = null
                    if (result == null && customPrompt == null) main.post(next) else finish(result ?: assembly.preserveRest())
                }
            }
        } else if (customPrompt == null) main.post(next) else finish(assembly.preserveRest())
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
