// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.*
import android.content.pm.PackageManager
import android.os.*
import java.util.UUID

internal class FairyModelLink(private val context: Context) {
    companion object {
        const val AUDIO = 1
        const val STYLE = 2
        const val TRANSLATE = 3
        const val CANCEL = 4
        const val REMEMBER = 5
        const val STATUS = 6
        const val RESPONSE = 100
        private const val SHADOW = "ru.nanospora.evashadow2"
        private val service = ComponentName(SHADOW, "$SHADOW.KeyboardModelService")
        private const val permission = "$SHADOW.permission.KEYBOARD_MODELS"
        fun openModelSettings(context: Context): Boolean = runCatching {
            val pm = context.packageManager
            if (pm.checkSignatures(context.packageName, SHADOW) != PackageManager.SIGNATURE_MATCH) {
                return false
            }
            val settings = ComponentName(SHADOW, "$SHADOW.KeyboardModelSettingsActivity")
            val activity = runCatching { pm.getActivityInfo(settings, 0) }.getOrNull()
            val intent = if (activity?.exported == true && activity.permission == permission)
                Intent().setComponent(settings)
            else pm.getLaunchIntentForPackage(SHADOW) ?: return false
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
        fun available(context: Context): Boolean = runCatching {
            val pm = context.packageManager
            val info = pm.getServiceInfo(service, 0)
            info.enabled && info.exported && info.permission == permission &&
                pm.checkSignatures(context.packageName, SHADOW) == PackageManager.SIGNATURE_MATCH &&
                context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }
    private val main = Handler(Looper.getMainLooper())
    private var abort: (() -> Unit)? = null
    fun cancel() { abort?.invoke() }

    fun start(kind: Int, text: String?, option: String?, pcm: ByteArray?,
        models: ((Boolean, Boolean) -> Unit)? = null, done: (String, String?) -> Unit): (() -> Unit)? {
        if (!available(context) || abort != null) return null
        val id = UUID.randomUUID().toString()
        var bound = false
        var closed = false
        var remote: Messenger? = null
        lateinit var connection: ServiceConnection
        var timeout: Runnable? = null
        fun message(code: Int) = Message.obtain(null, code).apply {
            data.putString("id", id)
        }
        fun finish(status: String?, result: String? = null) {
            if (closed) return
            closed = true
            timeout?.let(main::removeCallbacks)
            if (status == null || status == "timeout") runCatching { remote?.send(message(CANCEL)) }
            if (bound) runCatching { context.unbindService(connection) }
            abort = null
            if (status != null) done(status, result)
        }
        val inbox = Messenger(Handler(Looper.getMainLooper()) { response ->
            val b = response.data
            if (response.what == RESPONSE && b.getString("id") == id &&
                context.packageManager.getPackagesForUid(response.sendingUid)?.contains(SHADOW) == true) {
                if (kind == STATUS && b.getString("status") == "ok")
                    models?.invoke(b.getBoolean("asr"), b.getBoolean("textModel"))
                finish(b.getString("status") ?: "failed", b.getString("text"))
            }
            true
        })
        connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                if (closed || name != service) return
                val messenger = Messenger(binder)
                remote = messenger
                val request = message(kind).apply {
                    replyTo = inbox
                    if (text != null) data.putString("text", text)
                    if (option != null) data.putString("option", option)
                }
                try {
                    if (pcm == null) {
                        messenger.send(request)
                    } else {
                        val (reader, writer) = ParcelFileDescriptor.createPipe()
                        try {
                            reader.use {
                                request.data.putParcelable("pcm", it)
                                messenger.send(request)
                            }
                        } catch (error: Exception) {
                            writer.close()
                            throw error
                        }
                        Thread({ runCatching { ParcelFileDescriptor.AutoCloseOutputStream(writer).use { it.write(pcm) } } }, "FairyAudioPipe").start()
                    }
                } catch (_: Exception) { finish("failed") }
            }
            override fun onServiceDisconnected(name: ComponentName) = finish("unavailable")
            override fun onNullBinding(name: ComponentName) = finish("unavailable")
            override fun onBindingDied(name: ComponentName) = finish("unavailable")
        }
        abort = { finish(null) }
        try {
            bound = context.bindService(Intent().setComponent(service), connection, Context.BIND_AUTO_CREATE)
        } catch (_: SecurityException) {}
        if (!bound) { abort = null; return null }
        timeout = Runnable { finish("timeout") }.also { main.postDelayed(it, when (kind) { AUDIO -> 90000L; STATUS -> 4500L; else -> 35000L }) }
        return { finish(null) }
    }
}
