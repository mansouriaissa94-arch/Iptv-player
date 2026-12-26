package com.example.iptvplayer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class XCategory(val id: String, val name: String)

data class XItem(
    val id: String,
    val name: String,
    val icon: String?,
    val categoryId: String?,
    val ext: String?,
    val season: Int? = null
)

data class XProgram(
    val title: String,
    val start: Long,
    val stop: Long,
    val nowPlaying: Boolean
)

data class XInfo(
    val name: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val plot: String? = null,
    val cast: String? = null,
    val director: String? = null,
    val genre: String? = null,
    val release: String? = null,
    val duration: String? = null,
    val rating5: Float? = null,
    val trailer: String? = null
)

class XtreamApi(
    server: String,
    user: String,
    pass: String,
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 60_000,
    private val context: Context? = null
) : TvApi {

    private fun text(value: String): String =
        context?.let { AppLocalization.text(it, value) } ?: value

    private val user = URLEncoder.encode(user.trim(), "UTF-8")
    private val pass = URLEncoder.encode(pass.trim(), "UTF-8")

    private val base: String = server.trim().trimEnd('/').let {
        if (it.startsWith("http")) it else "http://$it"
    }

    var expiration: String? = null
        private set

    private fun get(action: String = "", extra: String = ""): String {
        var url = "$base/player_api.php?username=$user&password=$pass"
        if (action.isNotEmpty()) url += "&action=$action"
        url += extra
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = connectTimeoutMs
        conn.readTimeout = readTimeoutMs
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    override fun login(): Boolean {
        val json = JSONObject(get())
        val info = json.optJSONObject("user_info") ?: return false
        val values = listOf(
            "expire", "expire_date", "exp_date", "expiry", "expiration",
            "expiry_date", "expiration_date"
        ).mapNotNull { key ->
            val value = info.opt(key)
            if (value == null || value == JSONObject.NULL) return@mapNotNull null
            when (value) {
                is Number -> value.toLong().toString()
                else -> value.toString().trim()
            }.takeIf { it.isNotEmpty() && !it.equals("null", true) && it != "-" }
        }
        val unlimitedValues = setOf("0", "never", "unlimited", "illimited", "lifetime")
        expiration = values.firstOrNull { it.lowercase(Locale.ROOT) !in unlimitedValues }
            ?: values.firstOrNull()
        return info.optString("auth") == "1"
    }

    override fun liveCategories() = categories("get_live_categories")
    override fun vodCategories() = categories("get_vod_categories")
    override fun seriesCategories() = categories("get_series_categories")

    override fun live() = items("get_live_streams", "stream_id", "stream_icon")
    override fun vod() = items("get_vod_streams", "stream_id", "stream_icon")
    override fun series() = items("get_series", "series_id", "cover")

    // Détails d'un film
    override fun vodInfo(vodId: String): XInfo {
        val json = JSONObject(get("get_vod_info", "&vod_id=$vodId"))
        val i = json.optJSONObject("info") ?: return XInfo()
        return infoFrom(i)
    }

    // Détails d'une série et de ses épisodes (un seul appel)
    override fun seriesDetails(seriesId: String): Pair<XInfo, List<XItem>> {
        val json = JSONObject(get("get_series_info", "&series_id=$seriesId"))
        val info = json.optJSONObject("info")?.let { infoFrom(it) } ?: XInfo()
        return info to parseEpisodes(json)
    }

    override fun episodes(seriesId: String): List<XItem> {
        val json = JSONObject(get("get_series_info", "&series_id=$seriesId"))
        return parseEpisodes(json)
    }

    // Programme court d'une chaîne en direct (en cours + à venir)
    override fun shortEpg(streamId: String): List<XProgram> {
        val json = JSONObject(get("get_short_epg", "&stream_id=$streamId"))
        val arr = json.optJSONArray("epg") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val title = o.optString("title").trim()
            if (title.isEmpty()) return@mapNotNull null
            XProgram(
                title = title,
                start = o.optLong("start_timestamp"),
                stop = o.optLong("stop_timestamp"),
                nowPlaying = o.optString("now_playing") == "1"
            )
        }
    }

    override fun liveUrl(id: String) = "$base/live/$user/$pass/$id.m3u8"

    fun findCatchupUrl(
        streamId: String,
        startEpoch: Long,
        durationSec: Long,
        preferredExtension: String = "m3u8"
    ): String? {
        val start = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.ROOT)
            .format(Date(startEpoch * 1000))
        val duration = (durationSec / 60).coerceAtLeast(1)
        val otherExtension = if (preferredExtension == "ts") "m3u8" else "ts"
        for (extension in listOf(preferredExtension, otherExtension)) {
            val url = "$base/timeshift/$user/$pass/$duration/$start/$streamId.$extension"
            if (catchupAvailable(url)) return url
        }
        return null
    }

    private fun catchupAvailable(url: String): Boolean {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            conn.requestMethod = "HEAD"
            conn.instanceFollowRedirects = true
            val code = conn.responseCode
            if (code == 405 || code == 501) return catchupAvailableGet(url)
            val type = conn.contentType.orEmpty().lowercase(Locale.ROOT)
            return code in 200..299 && !type.contains("text/html")
        } catch (e: Exception) {
            return false
        } finally {
            conn.disconnect()
        }
    }

    private fun catchupAvailableGet(url: String): Boolean {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            conn.setRequestProperty("Range", "bytes=0-0")
            conn.instanceFollowRedirects = true
            val code = conn.responseCode
            if (code in 200..299) conn.inputStream.close()
            val type = conn.contentType.orEmpty().lowercase(Locale.ROOT)
            return code in 200..299 && !type.contains("text/html")
        } catch (e: Exception) {
            return false
        } finally {
            conn.disconnect()
        }
    }

    override fun movieUrl(id: String, ext: String?) = "$base/movie/$user/$pass/$id.${ext ?: "mp4"}"
    override fun episodeUrl(id: String, ext: String?) = "$base/series/$user/$pass/$id.${ext ?: "mp4"}"

    private fun parseEpisodes(json: JSONObject): List<XItem> {
        val list = mutableListOf<XItem>()
        val eps = json.optJSONObject("episodes") ?: return list
        val seasons = eps.keys().asSequence().toList()
            .sortedBy { it.toIntOrNull() ?: 0 }
        for (season in seasons) {
            val arr = eps.optJSONArray(season) ?: continue
            for (i in 0 until arr.length()) {
                val e = arr.getJSONObject(i)
                val title = e.optString("title", text("Épisode"))
                list.add(
                    XItem(
                        id = e.optString("id"),
                        name = text("S$season - $title"),
                        icon = e.optJSONObject("info")?.optString("movie_image"),
                        categoryId = null,
                        ext = e.optString("container_extension", "mp4"),
                        season = season.toIntOrNull()
                    )
                )
            }
        }
        return list
    }

    private fun categories(action: String): List<XCategory> {
        val arr = JSONArray(get(action))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            XCategory(o.optString("category_id"), o.optString("category_name"))
        }
    }

    private fun items(action: String, idKey: String, iconKey: String): List<XItem> {
        val arr = JSONArray(get(action))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            XItem(
                id = o.optString(idKey),
                name = o.optString("name"),
                icon = o.optString(iconKey).takeIf { s -> s.isNotEmpty() },
                categoryId = o.optString("category_id"),
                ext = o.optString("container_extension").takeIf { s -> s.isNotEmpty() }
            )
        }
    }

    // ---------- Lecture des détails ----------

    private fun JSONObject.str(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val v = optString(key, "").trim()
        return if (v.isEmpty() || v == "null") null else v
    }

    private fun firstUrl(o: JSONObject, key: String): String? {
        val raw = o.opt(key) ?: return null
        if (raw is JSONArray) {
            for (k in 0 until raw.length()) {
                val s = raw.optString(k, "").trim()
                if (s.isNotEmpty() && s != "null") return s
            }
            return null
        }
        val s = raw.toString().trim()
        return if (s.isEmpty() || s == "null") null else s
    }

    private fun niceDuration(i: JSONObject): String? {
        val secs = i.optLong("duration_secs", 0L)
        if (secs > 0) {
            val h = secs / 3600
            val m = (secs % 3600) / 60
            return text(if (h > 0) "${h}h ${m}m" else "${m}m")
        }
        val d = i.str("duration")
        if (d != null && d != "00:00:00") return d
        val r = i.str("episode_run_time")
        if (r != null && r != "0") return text("$r min")
        return null
    }

    private fun rating5(i: JSONObject): Float? {
        val r5 = i.optDouble("rating_5based", Double.NaN)
        if (!r5.isNaN() && r5 > 0) return r5.toFloat().coerceIn(0f, 5f)
        val r10 = i.optDouble("rating", Double.NaN)
        if (!r10.isNaN() && r10 > 0) return (r10 / 2).toFloat().coerceIn(0f, 5f)
        return null
    }

    private fun infoFrom(i: JSONObject) = XInfo(
        name = i.str("name") ?: i.str("o_name"),
        poster = i.str("movie_image") ?: i.str("cover") ?: i.str("cover_big"),
        backdrop = firstUrl(i, "backdrop_path"),
        plot = i.str("plot") ?: i.str("description"),
        cast = i.str("cast") ?: i.str("actors"),
        director = i.str("director"),
        genre = i.str("genre"),
        release = i.str("releasedate") ?: i.str("releaseDate") ?: i.str("release_date"),
        duration = niceDuration(i),
        rating5 = rating5(i),
        trailer = i.str("youtube_trailer")
    )
}
