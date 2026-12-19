package com.example.iptvplayer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class XCategory(val id: String, val name: String)

data class XItem(
    val id: String,
    val name: String,
    val icon: String?,
    val categoryId: String?,
    val ext: String?
)

class XtreamApi(
    server: String,
    user: String,
    pass: String,
    private val ctx: Context? = null
) {

    private val user = URLEncoder.encode(user.trim(), "UTF-8")
    private val pass = URLEncoder.encode(pass.trim(), "UTF-8")

    private val base: String = server.trim().trimEnd('/').let {
        if (it.startsWith("http")) it else "http://$it"
    }

    // Cache mémoire
    private var cacheLiveCats: List<XCategory>? = null
    private var cacheVodCats: List<XCategory>? = null
    private var cacheSeriesCats: List<XCategory>? = null
    private var cacheLive: List<XItem>? = null
    private var cacheVod: List<XItem>? = null
    private var cacheSeries: List<XItem>? = null
    private val cacheEpisodes = mutableMapOf<String, List<XItem>>()
    private val cacheVodByCat = mutableMapOf<String, List<XItem>>()
    private val cacheSeriesByCat = mutableMapOf<String, List<XItem>>()
    private val cacheLiveByCat = mutableMapOf<String, List<XItem>>()

    private fun get(action: String = "", extra: String = ""): String {
        var url = "$base/player_api.php?username=$user&password=$pass"
        if (action.isNotEmpty()) url += "&action=$action"
        url += extra
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 20000
        conn.setRequestProperty("Accept-Encoding", "gzip")
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    fun login(): Boolean {
        val raw = get().trim()
        if (!raw.startsWith("{")) {
            throw Exception("Réponse serveur invalide (pas un JSON objet): ${raw.take(120)}")
        }
        val json = JSONObject(raw)
        val info = json.optJSONObject("user_info") ?: return false
        return info.optString("auth") == "1"
    }

    fun liveCategories(): List<XCategory> =
        cacheLiveCats ?: categories("get_live_categories").also { cacheLiveCats = it }

    fun vodCategories(): List<XCategory> =
        cacheVodCats ?: categories("get_vod_categories").also { cacheVodCats = it }

    fun seriesCategories(): List<XCategory> =
        cacheSeriesCats ?: categories("get_series_categories").also { cacheSeriesCats = it }

    fun live(): List<XItem> =
        cacheLive ?: items("get_live_streams", "stream_id", "stream_icon")
            .also { cacheLive = it }

    fun vod(): List<XItem> =
        cacheVod ?: items("get_vod_streams", "stream_id", "stream_icon")
            .also { cacheVod = it }

    fun series(): List<XItem> =
        cacheSeries ?: items("get_series", "series_id", "cover")
            .also { cacheSeries = it }

    fun liveByCategory(catId: String): List<XItem> =
        cacheLiveByCat[catId] ?: items(
            "get_live_streams",
            "stream_id",
            "stream_icon",
            "&category_id=$catId"
        ).also { cacheLiveByCat[catId] = it }

    fun vodByCategory(catId: String): List<XItem> =
        cacheVodByCat[catId] ?: items(
            "get_vod_streams",
            "stream_id",
            "stream_icon",
            "&category_id=$catId"
        ).also { cacheVodByCat[catId] = it }

    fun seriesByCategory(catId: String): List<XItem> =
        cacheSeriesByCat[catId] ?: items(
            "get_series",
            "series_id",
            "cover",
            "&category_id=$catId"
        ).also { cacheSeriesByCat[catId] = it }

    fun episodes(seriesId: String): List<XItem> {
        cacheEpisodes[seriesId]?.let { return it }
        val raw = get("get_series_info", "&series_id=$seriesId").trim()
        if (!raw.startsWith("{")) {
            throw Exception("Réponse épisodes invalide: ${raw.take(120)}")
        }
        val json = JSONObject(raw)
        val list = mutableListOf<XItem>()
        val eps = json.optJSONObject("episodes") ?: return list
        val seasons = eps.keys().asSequence().toList()
            .sortedBy { it.toIntOrNull() ?: 0 }
        for (season in seasons) {
            val arr = eps.optJSONArray(season) ?: continue
            for (i in 0 until arr.length()) {
                val e = arr.getJSONObject(i)
                val title = e.optString("title", "Épisode")
                list.add(
                    XItem(
                        id = e.optString("id"),
                        name = "S$season - $title",
                        icon = e.optJSONObject("info")?.optString("movie_image"),
                        categoryId = null,
                        ext = e.optString("container_extension", "mp4")
                    )
                )
            }
        }
        cacheEpisodes[seriesId] = list
        return list
    }

    fun liveUrl(id: String) = "$base/live/$user/$pass/$id.m3u8"
    fun movieUrl(id: String, ext: String?) = "$base/movie/$user/$pass/$id.${ext ?: "mp4"}"
    fun episodeUrl(id: String, ext: String?) = "$base/series/$user/$pass/$id.${ext ?: "mp4"}"

    private fun categories(action: String): List<XCategory> {
        val raw = get(action).trim()
        if (!raw.startsWith("[")) {
            throw Exception("Réponse catégories invalide: ${raw.take(120)}")
        }
        val arr = JSONArray(raw)
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            XCategory(o.optString("category_id"), o.optString("category_name"))
        }
    }

    private fun items(
        action: String,
        idKey: String,
        iconKey: String,
        extra: String = ""
    ): List<XItem> {
        val raw = get(action, extra).trim()
        if (!raw.startsWith("[")) {
            throw Exception("Réponse éléments invalide: ${raw.take(120)}")
        }
        val arr = JSONArray(raw)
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
}
