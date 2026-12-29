package com.clientelitle.glowplayer

data class IptvChannel(
    val name: String,
    val url: String,
    val group: String = "",
    val logo: String = "",
    val tvgId: String = ""
)

object M3uParser {
    fun parse(text: String): List<IptvChannel> {
        val result = mutableListOf<IptvChannel>()
        var name = ""
        var group = ""
        var logo = ""
        var tvgId = ""
        text.lineSequence().forEach { raw ->
            val line = raw.trim().removePrefix("\uFEFF")
            when {
                line.startsWith("#EXTINF", true) -> {
                    name = line.substringAfterLast(',', "").trim().ifBlank { "Canal sin nombre" }
                    group = attribute(line, "group-title")
                    logo = attribute(line, "tvg-logo")
                    tvgId = attribute(line, "tvg-id")
                }
                line.isNotEmpty() && !line.startsWith("#") -> {
                    val url = line.substringBefore('|').trim()
                    if (url.startsWith("http://", true) || url.startsWith("https://", true) || url.startsWith("rtsp://", true)) {
                        val safeName = name.ifBlank { url.substringAfterLast('/').ifBlank { "Canal ${result.size + 1}" } }
                        result.add(IptvChannel(safeName, url, group, logo, tvgId))
                    }
                    name = ""; group = ""; logo = ""; tvgId = ""
                }
            }
        }
        return result
    }

    private fun attribute(line: String, key: String): String {
        val regex = Regex("""(?:^|\\s)${Regex.escape(key)}="([^"]*)"""", RegexOption.IGNORE_CASE)
        return regex.find(line)?.groupValues?.getOrNull(1).orEmpty()
    }
}
