// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import java.io.File
import java.util.UUID

/** Send only the explicitly selected recording to the local, same-signature notebook. */
internal class LocalRecordingNote(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())

    fun available(): Boolean = runCatching {
        val pm = context.packageManager
        val provider = pm.resolveContentProvider(AUTHORITY, 0)
        provider?.packageName == RECIPIENT &&
            pm.checkSignatures(context.packageName, RECIPIENT) == PackageManager.SIGNATURE_MATCH &&
            context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED &&
            pm.getPackageInfo(RECIPIENT, 0).longVersionCode >= 314
    }.getOrDefault(false)

    fun save(pcm: ByteArray, text: String, done: (Boolean) -> Unit) {
        if (pcm.size !in 3200..1920000 || pcm.size % 2 != 0) {
            main.post { done(false) }
            return
        }
        val id = System.currentTimeMillis().toString().padStart(13, '0') + "-" + UUID.randomUUID().toString().replace("-", "")
        Thread({
            val ok = runCatching {
                if (!available()) return@runCatching false
                val tmp = File.createTempFile("lapki-note-", ".pcm", context.cacheDir)
                try {
                    tmp.writeBytes(pcm)
                    ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                        check(tmp.delete()) // No audio file remains in Lapki while the notebook is saving it.
                        val extras = Bundle().apply {
                            putParcelable("pcm", fd)
                            putInt("bytes", pcm.size)
                            putString("text", text.take(4000))
                        }
                        context.contentResolver.call(URI, "save_lapki_recording_v1", id, extras)
                            ?.getString("note_id") == id
                    }
                } finally {
                    tmp.delete()
                }
            }.getOrDefault(false)
            main.post { done(ok) }
        }, "LapkiNotebook").start()
    }

    companion object {
        private const val RECIPIENT = "ru.nanospora.evashadow.notebook"
        private const val AUTHORITY = "$RECIPIENT.quick-note"
        private const val PERMISSION = "$RECIPIENT.permission.QUICK_NOTE"
        private val URI = Uri.parse("content://$AUTHORITY")
    }
}
