package com.screencast.app

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class IPTVChannel(
    val name: String,
    val url: String,
    val group: String = "General"
)

object IPTVManager {

    fun loadFromUri(context: Context, uri: Uri): List<IPTVChannel> {
        val content = context.contentResolver
            .openInputStream(uri)
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: throw IllegalStateException("No se pudo abrir la lista IPTV")

        return parsePlaylist(content)
    }

    fun parsePlaylist(text: String): List<IPTVChannel> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()

        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val fromJson = parseJson(trimmed)
            if (fromJson.isNotEmpty()) return fromJson
        }

        return parseM3uOrText(trimmed)
    }

    fun isValidUrl(url: String): Boolean {
        val clean = url.trim()
        return clean.startsWith("https://", ignoreCase = true) ||
            clean.startsWith("http://", ignoreCase = true)
    }

    private fun parseJson(raw: String): List<IPTVChannel> {
        val result = mutableListOf<IPTVChannel>()

        return try {
            val array = if (raw.startsWith("[")) {
                JSONArray(raw)
            } else {
                val obj = JSONObject(raw)
                when {
                    obj.has("channels") -> obj.getJSONArray("channels")
                    obj.has("canales") -> obj.getJSONArray("canales")
                    obj.has("streams") -> obj.getJSONArray("streams")
                    else -> JSONArray()
                }
            }

            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString(
                    "title",
                    item.optString("name", "Canal ${i + 1}")
                ).trim().ifBlank { "Canal ${i + 1}" }

                val url = item.optString(
                    "url",
                    item.optString("stream", "")
                ).trim()

                val group = item.optString(
                    "group",
                    item.optString("category", "General")
                ).trim().ifBlank { "General" }

                if (isValidUrl(url)) {
                    result.add(IPTVChannel(name = name, url = url, group = group))
                }
            }

            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseM3uOrText(text: String): List<IPTVChannel> {
        val result = mutableListOf<IPTVChannel>()
        var currentName = "Canal 1"
        var currentGroup = "General"

        text.lineSequence().forEach { originalLine ->
            val line = originalLine.trim()
            if (line.isEmpty()) return@forEach

            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val groupMatch = Regex("""group-title="([^"]*)"""").find(line)
                currentGroup = groupMatch?.groupValues?.getOrNull(1)?.trim()
                    ?.ifBlank { "General" }
                    ?: "General"

                currentName = line.substringAfter(",", "Canal ${result.size + 1}")
                    .trim()
                    .ifBlank { "Canal ${result.size + 1}" }
                return@forEach
            }

            if (line.startsWith("#")) return@forEach

            if (isValidUrl(line)) {
                result.add(
                    IPTVChannel(
                        name = currentName,
                        url = line,
                        group = currentGroup
                    )
                )
                currentName = "Canal ${result.size + 1}"
                currentGroup = "General"
            }
        }

        return result
    }
}
