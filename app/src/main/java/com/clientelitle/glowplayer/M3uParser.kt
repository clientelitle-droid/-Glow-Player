package com.clientelitle.glowplayer

import java.io.BufferedReader

data class IptvChannel(
    val name: String,
    val url: String,
    val group: String = "",
    val logo: String = "",
    val tvgId: String = "",
    val headers: Map<String, String> = emptyMap()
)

object M3uParser {
    fun parse(text: String): List<IptvChannel> = parseLines(text.lineSequence())

    fun parse(reader: BufferedReader): List<IptvChannel> = parseLines(generateSequence { reader.readLine() })

    private fun parseLines(lines: Sequence<String>): List<IptvChannel> {
        val result = ArrayList<IptvChannel>()
        var name = ""
        var group = ""
        var logo = ""
        var tvgId = ""
        var headers = emptyMap<String, String>()

        lines.forEach { raw ->
            val line = raw.trim().removePrefix("\uFEFF")
            when {
                line.startsWith("#EXTINF", true) -> {
                    name = line.substringAfter(',', "").trim().ifBlank { "Canal sin nombre" }
                    group = attribute(line, "group-title")
                    logo = attribute(line, "tvg-logo")
                    tvgId = attribute(line, "tvg-id")
                }
                line.isNotEmpty() && !line.startsWith("#") -> {
                    val separator = line.indexOf('|')
                    val url = if (separator >= 0) line.substring(0, separator).trim() else line
                    headers = if (separator >= 0) parseHeaders(line.substring(separator + 1)) else emptyMap()
                    if (url.startsWith("http://", true) || url.startsWith("https://", true) || url.startsWith("rtsp://", true)) {
                        val safeName = name.ifBlank { url.substringAfterLast('/').ifBlank { "Canal \${result.size + 1}" } }
                        result.add(IptvChannel(safeName, url, group, logo, tvgId, headers))
                    }
                    name = ""
                    group = ""
                    logo = ""
                    tvgId = ""
                    headers = emptyMap()
                }
            }
        }
        return result
    }

    private fun parseHeaders(raw: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        raw.split("&").forEach { item ->
            val separator = item.indexOf('=')
            if (separator > 0 && separator < item.lastIndex) {
                val key = item.substring(0, separator).trim()
                val value = item.substring(separator + 1).trim()
                val headerName = when (key.lowercase()) {
                    "user-agent", "http-user-agent" -> "User-Agent"
                    "referer", "referrer", "http-referrer" -> "Referer"
                    "origin" -> "Origin"
                    else -> key
                }
                if (headerName.isNotBlank() && value.isNotBlank()) result[headerName] = value
            }
        }
        return result
    }

    private fun attribute(line: String, key: String): String {
        val regex = Regex("""(?:^|\s)\${Regex.escape(key)}="([^"]*)"""", RegexOption.IGNORE_CASE)
        return regex.find(line)?.groupValues?.getOrNull(1).orEmpty()
    }
}
