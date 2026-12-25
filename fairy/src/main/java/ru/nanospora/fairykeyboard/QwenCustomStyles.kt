// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import android.content.Context

/** Fixed operation IDs remain compatible with saved selections. */
internal object QwenCustomStyles {
    val ids = listOf("BIBLICAL", "YODA", "STONE")
    const val MAX_NAME = 40
    const val MAX_PROMPT = 500
    private fun prefs(context: Context) = context.getSharedPreferences("qwen_custom_styles", Context.MODE_PRIVATE)
    fun defaultName(id: String) = when (id) {
        "BIBLICAL" -> "Библейский"
        "YODA" -> "Йода"
        "STONE" -> "Каменный век"
        else -> ""
    }
    fun defaultPrompt(id: String): String = LlmEditPrompt.defaultStyleTask(id).orEmpty()
    private fun validUnicode(value: String): Boolean {
        var i = 0
        while (i < value.length) {
            val c = value[i++]
            if (Character.isHighSurrogate(c)) {
                if (i >= value.length || !Character.isLowSurrogate(value[i++])) return false
            } else if (Character.isLowSurrogate(c)) return false
        }
        return true
    }
    private fun valid(value: String, max: Int, multiline: Boolean): Boolean =
        value.isNotBlank() && value.length <= max && validUnicode(value) &&
            "<|" !in value && "|>" !in value && value.none {
                (Character.isISOControl(it) || it == '\u2028' || it == '\u2029') &&
                    (!multiline || (it != '\n' && it != '\r' && it != '\t'))
            }
    fun validName(value: String) = valid(value, MAX_NAME, false)
    fun validPrompt(value: String) = valid(value, MAX_PROMPT, true) && LlmEditPrompt.acceptsOverride("BIBLICAL", value)
    fun name(context: Context, id: String): String =
        if (id !in ids) defaultName(id)
        else prefs(context).getString("${id}_name", null)?.takeIf(::validName) ?: defaultName(id)
    /** Null intentionally preserves existing language-sensitive default behavior. */
    fun promptOverride(context: Context, id: String): String? =
        if (id !in ids) null
        else prefs(context).getString("${id}_prompt", null)
            ?.takeIf { validPrompt(it) && it != defaultPrompt(id) }
    fun prompt(context: Context, id: String) = promptOverride(context, id) ?: defaultPrompt(id)
    fun save(context: Context, id: String, name: String, prompt: String): Boolean {
        if (id !in ids || !validName(name) || !validPrompt(prompt)) return false
        val edit = prefs(context).edit()
        if (name.trim() == defaultName(id)) edit.remove("${id}_name")
        else edit.putString("${id}_name", name.trim())
        if (prompt.trim() == defaultPrompt(id)) edit.remove("${id}_prompt")
        else edit.putString("${id}_prompt", prompt.trim())
        edit.apply()
        return true
    }
    fun reset(context: Context, id: String) {
        if (id in ids) prefs(context).edit().remove("${id}_name").remove("${id}_prompt").apply()
    }
}
