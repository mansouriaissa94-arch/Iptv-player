package com.example.iptvplayer

import android.content.Context
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

class LocalM3uApi(
    private val m3uFile: File,
    private val epgFile: File?,
    private val context: Context? = null
) : TvApi {

    private data class Entry(
        val id: String,
        val name: String,
        val icon: String?,
        val group: String,
        val url: String,
        val tvgId: String?
    )

    private fun text(value: String): String =
        context?.let { AppLocalization.text(it, value) } ?: value

    private val idPrefix = "m${m3uFile.absolutePath.hashCode()}_"

    private val entries: List<Entry> by lazy { parseM3u() }

    private val epgData: Pair<Map<String, String>, Map<String, List<XProgram>>> by lazy {
        parseXmltv()
    }

    override fun login(): Boolean = entries.isNotEmpty()

    override fun liveCategories(): List<XCategory> =
        entries.groupBy { it.group }.map { XCategory(it.key, it.key) }

    override fun live(): List<XItem> = entries.map {
        XItem(
            id = it.id, name = it.name, icon = it.icon,
            categoryId = it.group, ext = null
        )
    }

    override fun vodCategories(): List<XCategory> = emptyList()
    override fun seriesCategories(): List<XCategory> = emptyList()
    override fun vod(): List<XItem> = emptyList()
    override fun series(): List<XItem> = emptyList()
    override fun vodInfo(vodId: String): XInfo = XInfo()
    override fun seriesDetails(seriesId: String): Pair<XInfo, List<XItem>> =
        XInfo() to emptyList()
    override fun episodes(seriesId: String): List<XItem> = emptyList()

    override fun shortEpg(streamId: String): List<XProgram> {
        val entry = entries.firstOrNull { it.id == streamId } ?: return emptyList()
        val list = programmesFor(entry) ?: return emptyList()
        val now = System.currentTimeMillis() / 1000
        return list.filter { it.stop >= now - 3600 }
            .map { it.copy(nowPlaying = it.start <= now && it.stop > now) }
            .take(50)
    }

    override fun sourceEpg(
        streamId: String,
        channelName: String,
        futureDays: Int
    ): List<XProgram>? {
        if (epgFile == null) return null
        val entry = entries.firstOrNull { it.id == streamId } ?: return null
        val list = programmesFor(entry) ?: return null
        val now = System.currentTimeMillis() / 1000
        val end = now + futureDays * 86400L
        return list.filter { it.stop >= now - 3600 && it.start < end }
            .map { it.copy(nowPlaying = it.start <= now && it.stop > now) }
    }

    override fun liveUrl(id: String): String =
        entries.firstOrNull { it.id == id }?.url ?: ""

    override fun movieUrl(id: String, ext: String?): String = ""
    override fun episodeUrl(id: String, ext: String?): String = ""

    private fun programmesFor(entry: Entry): List<XProgram>? {
        if (epgFile == null) return null
        val direct = entry.tvgId?.let { epgData.second[it] }
        if (!direct.isNullOrEmpty()) return direct
        val target = normalize(entry.tvgId?.let { epgData.first[it] } ?: entry.name)
        if (target.isEmpty()) return null
        val matchId = epgData.first.entries.firstOrNull { normalize(it.value) == target }?.key
            ?: epgData.second.keys.firstOrNull { normalize(it) == target }
        return matchId?.let { epgData.second[it] }
    }

    private fun normalize(s: String): String =
        s.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "")

    private fun parseM3u(): List<Entry> {
        val result = mutableListOf<Entry>()
        val attrRegex = Regex("([\\w-]+)=\"([^\"]*)\"")
        var tvgId: String? = null
        var tvgName: String? = null
        var logo: String? = null
        var group: String? = null
        var name: String? = null
        var haveInf = false
        m3uFile.forEachLine { rawLine ->
            val line = rawLine.trim()
            when {
                line.startsWith("#EXTINF:") -> {
                    haveInf = true
                    val attrs = attrRegex.findAll(line)
                        .associate { it.groupValues[1] to it.groupValues[2] }
                    tvgId = attrs["tvg-id"]
                    tvgName = attrs["tvg-name"]
                    logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }
                    group = attrs["group-title"]?.takeIf { it.isNotBlank() }
                    name = line.substringAfter(',', "").trim()
                        .ifEmpty { tvgName }
                }
                line.startsWith("#") -> {
                }
                line.isEmpty() -> {
                }
                else -> {
                    if (haveInf &&
                        (line.startsWith("http://") || line.startsWith("https://"))
                    ) {
                        result.add(
                            Entry(
                                id = "$idPrefix${result.size}",
                                name = name ?: tvgName ?: text("Chaîne ${result.size + 1}"),
                                icon = logo,
                                group = group ?: text("Sans groupe"),
                                url = line,
                                tvgId = tvgId
                            )
                        )
                    }
                    haveInf = false
                    tvgId = null
                    tvgName = null
                    logo = null
                    group = null
                    name = null
                }
            }
        }
        return result
    }

    private fun parseXmltv(): Pair<Map<String, String>, Map<String, List<XProgram>>> {
        val names = mutableMapOf<String, String>()
        val programs = mutableMapOf<String, MutableList<XProgram>>()
        if (epgFile == null) return names to programs
        epgFile.inputStream().buffered().use { stream ->
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(stream, null)
            var channelId: String? = null
            var progChannel: String? = null
            var progStart = 0L
            var progStop = 0L
            var progTitle: String? = null
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "channel" -> channelId = parser.getAttributeValue(null, "id")
                        "display-name" -> {
                            val id = channelId
                            if (id != null) names[id] = parser.nextText()
                        }
                        "programme" -> {
                            progChannel = parser.getAttributeValue(null, "channel")
                            progStart = parseDate(parser.getAttributeValue(null, "start"))
                            progStop = parseDate(parser.getAttributeValue(null, "stop"))
                            progTitle = null
                        }
                        "title" -> {
                            if (progChannel != null) progTitle = parser.nextText()
                        }
                    }
                    XmlPullParser.END_TAG -> when (parser.name) {
                        "channel" -> channelId = null
                        "programme" -> {
                            val ch = progChannel
                            val title = progTitle
                            if (ch != null && title != null && progStart > 0 &&
                                progStop > progStart
                            ) {
                                programs.getOrPut(ch) { mutableListOf() }.add(
                                    XProgram(
                                        title = title,
                                        start = progStart,
                                        stop = progStop,
                                        nowPlaying = false
                                    )
                                )
                            }
                            progChannel = null
                            progTitle = null
                        }
                    }
                }
                event = parser.next()
            }
        }
        return names to programs
    }

    private fun parseDate(s: String?): Long {
        if (s.isNullOrBlank()) return 0L
        for (pattern in listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmmss")) {
            try {
                val d = SimpleDateFormat(pattern, Locale.ROOT).parse(s.trim())
                if (d != null) return d.time / 1000
            } catch (e: Exception) {
            }
        }
        return 0L
    }
}
