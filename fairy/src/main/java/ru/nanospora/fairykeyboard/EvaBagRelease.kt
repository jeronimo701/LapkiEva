// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard

import org.json.JSONObject
import java.net.URL
import java.net.HttpURLConnection
import java.io.ByteArrayOutputStream

/** Fetch metadata only, on a user's tap; the browser downloads and Android installs the APK. */
internal object EvaBagRelease {
    fun latest(): String? {
        val connection = URL(EvaBagReleasePolicy.API).openConnection() as HttpURLConnection
        return try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 7_000
            connection.readTimeout = 7_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "LapkiEva-Android")
            if (connection.responseCode != 200) return null
            val data = connection.inputStream.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                while (true) {
                    val n = stream.read(buf)
                    if (n < 0) break
                    if (out.size() + n > 262_144) return null
                    out.write(buf, 0, n)
                }
                out.toByteArray().toString(Charsets.UTF_8)
            }
            val json = JSONObject(data)
            if (!json.has("draft") || !json.has("prerelease") || json.isNull("draft") || json.isNull("prerelease")) return null
            val assets = json.getJSONArray("assets")
            if (assets.length() > 100) return null
            val parsed = (0 until assets.length()).map { n ->
                val a = assets.getJSONObject(n)
                EvaBagReleasePolicy.Asset(a.optString("name"), a.optString("state"),
                    a.optString("browser_download_url"), a.optLong("size", -1), a.optString("digest"))
            }
            EvaBagReleasePolicy.resolve(json.getString("tag_name"), json.getBoolean("draft"), json.getBoolean("prerelease"), parsed)
        } catch (_: Exception) { null }
        finally { connection.disconnect() }
    }
}
