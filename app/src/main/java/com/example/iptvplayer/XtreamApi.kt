package com.example.iptvplayer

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

class XtreamApi(server: String, user: String, pass: String) {

    private val user = URLEncoder.encode(user.trim(), "UTF-8")
    private val pass = URLEncoder.encode(pass.trim(), "UTF-8")

    private val base: String = server.trim().trimEnd('/').let {
        if (it.startsWith("http")) it else "http://$it"
    }

    private fun get(action: String = "", extra: String = ""): String {
        var url = "$base/player_api.php?username=$user&password=$pass"
        if (action.isNotEmpty()) url += "&action=$action"
        url += extra
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    fun login(): Boolean {
        val json = JSONObject(get())
        val info = json.optJSONObject("user_info") ?: return false
        return info.optString("auth") == "1"
    }

    fun liveCategories() = categories("get_live_categories")
    fun vodCategories() = categories("get_vod_categories")
    fun seriesCategories() = categories("get_series_categories")

    fun live() = items("get_live_streams", "stream_id", "stream_icon")
    fun vod() = items("get_vod_streams", "stream_id", "stream_icon")
    fun series() = items("get_series", "series_id", "cover")

    fun episodes(seriesId: String): List<XItem> {
        val json = JSONObject(get("get_series_info", "&series_id=$seriesId"))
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
        return list
    }

    fun liveUrl(id: String) = "$base/live/$user/$pass/$id.m3u8"
    fun movieUrl(id: String, ext: String?) = "$base/movie/$user/$pass/$id.${ext ?: "mp4"}"
    fun episodeUrl(id: String, ext: String?) = "$base/series/$user/$pass/$id.${ext ?: "mp4"}"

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
}
