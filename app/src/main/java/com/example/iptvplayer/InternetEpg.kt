package com.example.iptvplayer

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

object InternetEpg {

    private const val EPG_URL = "https://iptv-epg.org/files/epg-fr.xml"

    private var parsed: Map<String, List<XProgram>>? = null

    private fun normalize(s: String): String =
        s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    @Synchronized
    fun load(channelName: String, allNames: List<String>): List<XProgram> {
        if (parsed == null) {
            parsed = try {
                parse(allNames)
            } catch (e: Exception) {
                emptyMap()
            }
        }
        val map = parsed ?: return emptyList()
        val key = normalize(channelName)
        map[key]?.let { return it }
        for ((k, v) in map) {
            if (k.length >= 5 && key.length >= 5 && (k in key || key in k)) return v
        }
        return emptyList()
    }

    private fun parse(names: List<String>): Map<String, List<XProgram>> {
        val wanted = names.map { normalize(it) }.toSet()
        if (wanted.isEmpty()) return emptyMap()
        val conn = URL(EPG_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        val idToKey = mutableMapOf<String, String>()
        val result = mutableMapOf<String, MutableList<XProgram>>()
        val now = System.currentTimeMillis() / 1000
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
                                val key = normalize(parser.nextText())
                                if (key in wanted) idToKey[id] = key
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
                            val key = progChannel?.let { idToKey[it] }
                            val title = progTitle
                            if (key != null && title != null && progStart > 0 &&
                                progStop >= now - 3600
                            ) {
                                result.getOrPut(key) { mutableListOf() }.add(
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
        return result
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
