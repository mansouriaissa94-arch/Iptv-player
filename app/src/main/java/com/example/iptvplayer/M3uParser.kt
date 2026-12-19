package com.example.iptvplayer

data class Channel(
    val name: String,
    val url: String,
    val logo: String?,
    val group: String?
)

object M3uParser {

    private val logoRegex = Regex("tvg-logo=\"([^\"]*)\"")
    private val groupRegex = Regex("group-title=\"([^\"]*)\"")

    fun parse(content: String): List<Channel> {
        val channels = mutableListOf<Channel>()
        var name: String? = null
        var logo: String? = null
        var group: String? = null

        for (rawLine in content.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("#EXTINF")) {
                name = line.substringAfterLast(",").trim()
                logo = logoRegex.find(line)?.groupValues?.get(1)
                group = groupRegex.find(line)?.groupValues?.get(1)
            } else if (!line.startsWith("#")) {
                if (name != null) {
                    channels.add(Channel(name, line, logo, group))
                }
                name = null
                logo = null
                group = null
            }
        }
        return channels
    }
}
