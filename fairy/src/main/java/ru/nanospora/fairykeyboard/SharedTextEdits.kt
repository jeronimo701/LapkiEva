// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.Context
import android.os.Handler
import android.os.Looper
import ru.govorun.keyboard.TextImprovementResult
import ru.govorun.keyboard.TextImprovementStatus
import java.util.concurrent.atomic.AtomicBoolean

/** Uses the signed Bag's read-only model, without opening Fairy or copying GGUF. */
internal class SharedTextEdits(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    companion object {
        private val worker = java.util.concurrent.Executors.newSingleThreadExecutor { job ->
            Thread(job, "LapkiTextModel").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
        }
        private val runtime by lazy { SharedLlmNative.load() }
        fun supported() = runtime
        fun directReady(context: Context) = modelFd(context)?.use { true } ?: false
        private val candidate = SharedLlmModels.Model.QWEN_2
        private fun modelFd(context: Context): android.os.ParcelFileDescriptor? {
            if (!supported()) return null
            return try { SharedLlmModels.open(context, candidate) }
            catch (_: java.io.IOException) { null }
            catch (_: SecurityException) { null }
            catch (_: IllegalArgumentException) { null }
        }
    }

    fun check(done: (Boolean) -> Unit): () -> Unit {
        val cancelled = AtomicBoolean()
        val task = worker.submit {
            val ready = runCatching { directReady(context) }.getOrDefault(false)
            main.post { if (!cancelled.get()) done(ready) }
        }
        return { cancelled.set(true); task.cancel(false) }
    }

    // A lack of a compatible direct model may fall back. A rejected generation never does.
    fun run(text: String, operation: String, done: (TextImprovementResult?) -> Unit): () -> Unit {
        val cancelled = AtomicBoolean()
        val lock = Any()
        var handle = 0L
        var finished = false // Main thread only.
        val deadline = Runnable {
            if (!finished && !cancelled.get()) {
                finished = true
                cancelled.set(true)
                synchronized(lock) { if (handle != 0L) SharedLlmNative.nativeCancel(handle, 1) }
                done(TextImprovementResult(TextImprovementStatus.FAILED))
            }
        }
        val task = worker.submit {
            if (cancelled.get()) return@submit
            val result = try {
                val prompt = LlmEditPrompt.make(text, operation)
                val fd = if (prompt != null) modelFd(context) else null
                when {
                    prompt == null -> TextImprovementResult(TextImprovementStatus.FAILED)
                    DirectLlmRoute.mayUseLegacy(false, supported(), fd != null) -> null
                    else -> requireNotNull(fd).use { descriptor ->
                        val h = SharedLlmNative.nativeCreate()
                        check(h != 0L)
                        synchronized(lock) {
                            handle = h
                            if (cancelled.get()) SharedLlmNative.nativeCancel(h, 1)
                        }
                        try {
                            val bytes = SharedLlmNative.nativeAnswer(h, 1, descriptor.fd, candidate.bytes, prompt, 2)
                            val raw = Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
                            val output = LlmEditPolicy.validate(text, raw, operation)
                            when {
                                output == null -> TextImprovementResult(TextImprovementStatus.FAILED)
                                output == text.trim() -> TextImprovementResult(TextImprovementStatus.UNCHANGED)
                                else -> TextImprovementResult(TextImprovementStatus.OK, output, needsPreview = true)
                            }
                        } finally {
                            synchronized(lock) { handle = 0L }
                            SharedLlmNative.nativeClose(h)
                        }
                    }
                }
            } catch (_: Exception) {
                TextImprovementResult(TextImprovementStatus.FAILED)
            } catch (_: LinkageError) {
                TextImprovementResult(TextImprovementStatus.FAILED)
            }
            main.post {
                main.removeCallbacks(deadline)
                if (!finished && !cancelled.get()) {
                    finished = true
                    done(result)
                }
            }
        }
        main.postDelayed(deadline, 35_000)
        return {
            main.removeCallbacks(deadline)
            cancelled.set(true)
            task.cancel(false)
            synchronized(lock) { if (handle != 0L) SharedLlmNative.nativeCancel(handle, 1) }
        }
    }
}
