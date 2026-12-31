// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast

/** Only launched by an explicit tap on the visible IME microphone; never captures audio. */
class LapkiMicPermissionActivity : Activity() {
    companion object {
        private const val PERMISSION = Manifest.permission.RECORD_AUDIO
        private const val REQUEST_MIC = 711
        private const val PREFS = "lapki_mic_permission"
        private const val ASKED = "asked"
        private var launchAt: Long? = null
        private var activityActive = false

        internal fun open(context: Context): Boolean {
            if (context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED) {
                clearIfGranted(context)
                return true
            }
            val now = SystemClock.elapsedRealtime()
            if (activityActive || launchAt?.let { now - it < 5000L } == true) return true
            launchAt = now
            return try {
                context.startActivity(Intent(context, LapkiMicPermissionActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or Intent.FLAG_ACTIVITY_NO_ANIMATION))
                true
            } catch (_: RuntimeException) {
                launchAt = null
                false
            }
        }

        private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        internal fun clearIfGranted(context: Context) {
            if (context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED &&
                prefs(context).getBoolean(ASKED, false))
                prefs(context).edit().remove(ASKED).apply()
        }

        internal fun observeResult(context: Context, permissions: Array<out String>, results: IntArray) {
            val index = permissions.indexOf(PERMISSION)
            val resultPresent = index >= 0 && index < results.size
            val granted = context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
            val asked = prefs(context).getBoolean(ASKED, false)
            val next = LapkiMicPermissionPolicy.afterResult(asked, resultPresent, granted)
            if (asked != next) prefs(context).edit().putBoolean(ASKED, next).apply()
        }
    }

    private var requesting = false
    private var prompt: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        launchAt = null
        activityActive = true
        requesting = savedInstanceState?.getBoolean("requesting") ?: false
        if (checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED) {
            clearIfGranted(this)
            finishWithHint("Микрофон разрешён. Нажми микрофон ещё раз для диктовки.")
            return
        }
        // Do not send another request on rotation while Android's dialog owns the result.
        if (requesting) return
        when (LapkiMicPermissionPolicy.next(false, shouldShowRequestPermissionRationale(PERMISSION),
            prefs(this).getBoolean(ASKED, false))) {
            LapkiMicPermissionPolicy.Next.REQUEST -> requestMic()
            LapkiMicPermissionPolicy.Next.EXPLAIN -> showExplanation(false)
            LapkiMicPermissionPolicy.Next.SETTINGS -> showExplanation(true)
            LapkiMicPermissionPolicy.Next.GRANTED -> finish()
        }
    }

    private fun requestMic() {
        if (requesting || isFinishing) return
        requesting = true
        try {
            requestPermissions(arrayOf(PERMISSION), REQUEST_MIC)
        } catch (_: RuntimeException) {
            requesting = false
            finishWithHint("Разреши микрофон: Лапки Евы → Модели и диктовка → Разрешения")
        }
    }

    private fun showExplanation(settings: Boolean) {
        prompt = AlertDialog.Builder(this)
            .setTitle("Микрофон для диктовки")
            .setMessage(if (settings)
                "Android больше не показывает запрос. Разрешение можно включить в системных настройках приложения."
                else "Для голосового ввода Лапкам нужен доступ к микрофону. Без него клавиатура работает как обычно.")
            .setNegativeButton("Отмена") { _, _ -> finish() }
            .setPositiveButton(if (settings) "Настройки Android" else "Разрешить") { _, _ ->
                if (settings) {
                    try {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                        finish()
                    } catch (_: RuntimeException) {
                        finishWithHint("Лапки Евы → Модели и диктовка → Разрешения")
                    }
                } else requestMic()
            }
            .setOnCancelListener { finish() }
            .show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_MIC) return
        requesting = false
        observeResult(this, permissions, grantResults)
        if (checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED) {
            finishWithHint("Микрофон разрешён. Нажми микрофон ещё раз для диктовки.")
        } else if (permissions.contains(PERMISSION) && grantResults.isNotEmpty()) {
            finishWithHint(if (shouldShowRequestPermissionRationale(PERMISSION))
                "Без разрешения диктовка недоступна."
                else "Микрофон не разрешён. Настройки Лапок → Модели и диктовка → Разрешения.")
        } else finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("requesting", requesting)
        super.onSaveInstanceState(outState)
    }

    private fun finishWithHint(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onDestroy() {
        prompt?.dismiss(); prompt = null
        activityActive = false
        launchAt = null
        super.onDestroy()
    }
}
