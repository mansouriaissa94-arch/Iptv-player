package com.example.iptvplayer

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs

object InternetEpg {

    private const val EPG_URL = "https://iptv-epg.org/files/epg-fr.xml"

    private val stopWords = setOf("fr", "hd", "sd", "4k", "uhd", "tv")

    private var parsed: List<Pair<Set<String>, List<XProgram>>>? = null

    private fun stripAccents(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")

    private fun tokens(s: String): Set<String> =
        stripAccents(s).lowercase(Locale.ROOT)
            .replace(Regex("(?<=[a-z])(?=[0-9])|(?<=[0-9])(?=[a-z])"), " ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .split(" ")
            .filter { it.isNotBlank() && it !in stopWords }
            .toSet()

    private fun tokenEq(a: String, b: String): Boolean =
        a == b || (a.length >= 4 && b.length >= 4 &&
            (a.startsWith(b) || b.startsWith(a)))

    private fun matches(a: Set<String>, b: Set<String>): Boolean {
        if (a == b) return true
        if (a.isEmpty() || b.isEmpty()) return false
        val small = if (a.size <= b.size) a else b
        val big = if (a.size <= b.size) b else a
        return small.all { st -> big.any { bt -> tokenEq(st, bt) } }
    }

    @Synchronized
    fun load(channelName: String, allNames: List<String>): List<XProgram> {
        if (parsed == null) {
            parsed = parse(allNames)
        }
        val list = parsed ?: return emptyList()
        val t = tokens(channelName)
        list.firstOrNull { it.first == t }?.let { return it.second }
        return list.filter { matches(it.first, t) }
            .minByOrNull { abs(it.first.size - t.size) }
            ?.second ?: emptyList()
    }

    @Synchronized
    fun preload(allNames: List<String>) {
        if (parsed == null && allNames.isNotEmpty()) {
            parsed = parse(allNames)
        }
    }

    private fun parse(names: List<String>): List<Pair<Set<String>, List<XProgram>>> {
        val wanted = names.map { tokens(it) }.filter { it.isNotEmpty() }.toSet()
        if (wanted.isEmpty()) return emptyList()
        val conn = URL(EPG_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 10000
        conn.readTimeout = 20000
        val idToTokens = mutableMapOf<String, Set<String>>()
        val validChannels = mutableMapOf<String, Boolean>()
        val result = mutableMapOf<Set<String>, MutableList<XProgram>>()
        val now = System.currentTimeMillis() / 1000
        val pastLimit = now - 7L * 24 * 3600
        conn.inputStream.buffered().use { stream ->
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
                            if (id != null) {
                                idToTokens[id] = tokens(parser.nextText())
                                validChannels.remove(id)
                            }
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
                            val channel = progChannel
                            val t = channel?.let { idToTokens[it] }
                            val title = progTitle
                            val validChannel = channel?.let { id ->
                                validChannels.getOrPut(id) {
                                    idToTokens[id]?.let { epgTokens ->
                                        wanted.any { wantedTokens ->
                                            matches(wantedTokens, epgTokens)
                                        }
                                    } == true
                                }
                            } == true
                            if (t != null && title != null && progStart > 0 &&
                                progStop >= pastLimit && validChannel
                            ) {
                                result.getOrPut(t) { mutableListOf() }.add(
                                    XProgram(
                                        title = title,
                                        start = progStart,
                                        stop = progStop,
                                        nowPlaying = progStart <= now && progStop > now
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
        return result.map { it.key to it.value }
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
