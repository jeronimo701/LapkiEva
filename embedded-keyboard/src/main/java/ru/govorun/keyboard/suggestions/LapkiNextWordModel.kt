// SPDX-License-Identifier: GPL-3.0-only
package ru.govorun.keyboard.suggestions

import android.app.Service
import android.content.*
import android.os.*
import android.os.Process
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import ru.govorun.keyboard.Appearance
import ru.govorun.keyboard.KeyboardWorkers
import ru.govorun.keyboard.ui.KeyboardPreferences

/** JNI entry points in the separate process, never loaded into the IME/Qwen process. */
internal object ContextualPrefixNative {
    @JvmStatic external fun open(model: ByteArray, tokenizer: ByteArray, libraries: ByteArray, catalogue: ByteArray): Long
    @JvmStatic external fun suggestWithin(handle: Long, history: ByteArray, prefix: ByteArray, placeCases: Int, budgetMs: Long): Array<String>?
    @JvmStatic external fun close(handle: Long)
}

internal const val KEY_NEURAL_NEXT = "lapki_neural_next_word"
private const val REQUEST = 1
private const val RESULT = 2

/** Client stays in the IME process; only a bounded three-word history crosses private same-UID Binder. */
internal class LapkiNextWordModel(context: Context, private val main: Handler) : AutoCloseable {
    private val app = context.applicationContext
    private val prefs = Appearance.prefs(app)
    private var visible = false
    private var paused = false
    private var closed = false
    private var binding = false
    private var connection: ServiceConnection? = null
    private var service: Messenger? = null
    private var serial = 0L
    private val idle = NeuralIdleState()
    private val idleTimer = Runnable {
        if (idle.expire(SystemClock.uptimeMillis())) release()
        else scheduleIdle()
    }
    private data class Request(val id: Long, val history: String, val result: (List<String>) -> Unit)
    private var pending: Request? = null
    private val inbox = Messenger(Handler(main.looper) { message ->
        val candidate = pending
        if (message.what == RESULT && message.sendingUid == Process.myUid() &&
            candidate != null && candidate.id == message.data.getLong("id") && active()) {
            pending = null
            candidate.result(message.data.getStringArrayList("words").orEmpty())
        }
        true
    })
    private fun enabled() = prefs.getBoolean(KEY_NEURAL_NEXT, true) &&
        prefs.getBoolean(KeyboardPreferences.SUGGESTIONS, true) &&
        prefs.getBoolean(KeyboardPreferences.TYPED_SUGGESTIONS, true)
    private fun scopeActive() = visible && !paused && !closed && enabled()
    private fun active() = scopeActive() && !idle.waitingForTyping
    private fun configureIdle() {
        idle.configure(prefs.getBoolean(KEY_NEURAL_IDLE, false), prefs.getInt(KEY_NEURAL_IDLE_SECONDS, 60),
            SystemClock.uptimeMillis(), scopeActive())
    }
    private fun scheduleIdle() {
        main.removeCallbacks(idleTimer)
        if (!scopeActive()) return
        val now = SystemClock.uptimeMillis()
        if (idle.expire(now)) { release(); return }
        idle.remaining(now)?.let { main.postDelayed(idleTimer, it) }
    }
    private val preference = SharedPreferences.OnSharedPreferenceChangeListener { _, k ->
        if (k in setOf(KEY_NEURAL_NEXT, KeyboardPreferences.SUGGESTIONS, KeyboardPreferences.TYPED_SUGGESTIONS,
                KEY_NEURAL_IDLE, KEY_NEURAL_IDLE_SECONDS)) {
            if (!enabled()) { idle.suspend(); release() }
            else { configureIdle(); scheduleIdle() }
        }
    }
    init { configureIdle(); prefs.registerOnSharedPreferenceChangeListener(preference) }
    fun setVisible(value: Boolean) {
        visible = value
        if (!value) { idle.suspend(); release() }
        else if (scopeActive()) { idle.start(SystemClock.uptimeMillis()); scheduleIdle() }
    }
    fun setPaused(value: Boolean) {
        if (value == paused) return
        paused = value
        if (value) { idle.suspend(); release() }
        else if (scopeActive()) { idle.start(SystemClock.uptimeMillis()); scheduleIdle() }
    }
    fun acceptedTyping() {
        if (!scopeActive()) return
        idle.typed(SystemClock.uptimeMillis()); scheduleIdle()
    }
    fun cancel() { serial++; pending = null }
    fun request(words: List<String>, result: (List<String>) -> Unit) {
        if (!active()) return
        scheduleIdle()
        if (!active()) return
        val history = words.takeLast(3).filter { it.length in 1..48 && it.all { ch -> ch.lowercaseChar() in 'а'..'я' || ch.lowercaseChar() == 'ё' || ch == '-' } }.joinToString(" ")
        if (history.isBlank()) return
        pending = Request(++serial, history, result)
        if (service != null) send() else if (!binding) bind()
    }
    private fun bind() {
        val c = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                if (connection !== this || !active()) return
                service = Messenger(binder); send()
            }
            override fun onServiceDisconnected(name: ComponentName) {
                if (connection === this) release()
            }
            override fun onBindingDied(name: ComponentName) { if (connection === this) release() }
            override fun onNullBinding(name: ComponentName) { if (connection === this) release() }
        }
        connection = c; binding = true
        try {
            if (!app.bindService(Intent(app, LapkiNextWordService::class.java), c, Context.BIND_AUTO_CREATE)) {
                connection = null; binding = false; pending = null
            }
        } catch (_: RuntimeException) { connection = null; binding = false; pending = null }
    }
    private fun send() {
        val request = pending ?: return
        if (!active()) return
        try {
            val message = Message.obtain(null, REQUEST).apply {
                replyTo = inbox
                data = Bundle().apply { putLong("id", request.id); putString("history", request.history) }
            }
            service?.send(message)
        } catch (_: RemoteException) { release() }
    }
    private fun release() {
        main.removeCallbacks(idleTimer)
        cancel(); val c = connection; connection = null; service = null; binding = false
        if (c != null) try { app.unbindService(c) } catch (_: IllegalArgumentException) {}
    }
    override fun close() { closed = true; prefs.unregisterOnSharedPreferenceChangeListener(preference); release() }
}

/** UI-independent local S2 inference, in :lapki_nextword. No Qwen JNI symbols can collide across processes. */
class LapkiNextWordService : Service() {
    private val app get() = applicationContext
    private val worker = KeyboardWorkers.single("LapkiNextWordS2", Process.THREAD_PRIORITY_BACKGROUND)
    private data class Inference(val id: Long, val history: String, val endpoint: Messenger)
    private val pending = AtomicReference<Inference?>()
    private val scheduled = AtomicBoolean(false)
    @Volatile private var active = false
    @Volatile private var closed = false
    private var handle = 0L
    private var tried = false
    private val inbox = Messenger(Handler(Looper.getMainLooper()) { message ->
        if (active && message.what == REQUEST && message.sendingUid == Process.myUid()) {
            val h = message.data.getString("history").orEmpty()
            val endpoint = message.replyTo
            if (endpoint != null && h.length in 1..146 && h.split(' ').size <= 3 &&
                h.all { ch -> ch.lowercaseChar() in 'а'..'я' || ch.lowercaseChar() == 'ё' || ch == '-' || ch == ' ' }) {
                pending.set(Inference(message.data.getLong("id"), h, endpoint)); schedule()
            }
        }
        true
    })
    override fun onBind(intent: Intent?): IBinder { active = true; return inbox.binder }
    override fun onUnbind(intent: Intent?): Boolean { active = false; release(); return false }
    override fun onDestroy() { closed = true; active = false; release(); worker.shutdown(); super.onDestroy() }
    private fun schedule() {
        if (!scheduled.compareAndSet(false, true)) return
        try {
            worker.execute {
                try {
                    while (!closed && active) {
                        val request = pending.getAndSet(null) ?: break
                        val model = open()
                        if (model == 0L || !active) continue
                        val words = try {
                            ContextualPrefixNative.suggestWithin(model, request.history.encodeToByteArray(), ByteArray(0), 0, 350)
                                ?.asList().orEmpty().filter { it.length in 1..64 && it.all { ch -> ch.lowercaseChar() in 'а'..'я' || ch.lowercaseChar() == 'ё' || ch == '-' } }
                                .distinctBy { it.lowercase(Locale.ROOT) }.take(8)
                        } catch (_: RuntimeException) { emptyList() } catch (_: LinkageError) { emptyList() }
                        if (active && words.isNotEmpty() && pending.get() == null) try {
                            request.endpoint.send(Message.obtain(null, RESULT).apply {
                                data = Bundle().apply { putLong("id", request.id); putStringArrayList("words", ArrayList(words)) }
                            })
                        } catch (_: RemoteException) {}
                    }
                } finally { scheduled.set(false); if (!closed && active && pending.get() != null) schedule() }
            }
        } catch (_: RejectedExecutionException) { scheduled.set(false) }
    }
    private fun release() { pending.set(null); try { worker.execute { closeHandle() } } catch (_: RejectedExecutionException) {} }
    private fun open(): Long {
        if (tried) return handle
        if (!active) return 0L
        tried = true
        return try {
            val directory = File(app.noBackupFilesDir, "lapki-next-word-s2-v1")
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException()
            val catalogue = unpack(directory, "catalogue-v2.bin", 9389601L, "a21a0bb28444c6cc3dd899346f4658b2b81b61fcb81ab64408aef5c135dc5bab")
            val tokenizer = unpack(directory, "tokenizer.model", 497253L, "375e171c945dc3d6f3734a7c3d905b5280e47c4762852dd9e21be0f6c0cce29f")
            val model = unpack(directory, "model.gguf", 15407808L, "854b1c41252e898b49d622b6a50d608d8d0c42841ffea99886df186d0a93b590")
            File(directory, "catalogue-v2.bin.batched").createNewFile()
            if (!active) { tried = false; return 0L }
            System.loadLibrary("govorun_prefix_lab")
            handle = ContextualPrefixNative.open(model.path.encodeToByteArray(), tokenizer.path.encodeToByteArray(),
                app.applicationInfo.nativeLibraryDir.encodeToByteArray(), catalogue.path.encodeToByteArray())
            handle
        } catch (_: IOException) { 0L } catch (_: RuntimeException) { 0L } catch (_: LinkageError) { 0L }
    }
    private fun digest(file: File): String {
        val sha = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = input.read(buf); if (n < 0) break; sha.update(buf, 0, n) }
        }
        return sha.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }
    private fun unpack(directory: File, name: String, bytes: Long, hash: String): File {
        val target = File(directory, name)
        if (target.isFile && target.length() == bytes && digest(target) == hash) return target
        val partial = File.createTempFile(name, ".incoming", directory)
        try {
            app.assets.open("prefix-ranker/govorun-ru-s2-q8/$name").use { input -> partial.outputStream().use { output -> input.copyTo(output) } }
            if (partial.length() != bytes || digest(partial) != hash) throw IOException()
            if (!partial.renameTo(target)) throw IOException()
            return target
        } finally { partial.delete() }
    }
    private fun closeHandle() {
        if (handle != 0L) { try { ContextualPrefixNative.close(handle) } catch (_: LinkageError) {} }
        handle = 0L
        tried = false
    }
 }
