package com.example.iptvplayer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

object ListCache {
    private const val DIRECTORY = "catalog-cache-v1"
    private const val MAX_AGE_MS = 24L * 60L * 60L * 1000L
    private val modes = setOf("vod", "series")
    private val kinds = setOf("items", "categories")

    private fun accountId(accountKey: String): String =
        UUID.nameUUIDFromBytes(accountKey.toByteArray(Charsets.UTF_8)).toString()

    private fun file(context: Context, accountKey: String, mode: String, kind: String): File {
        require(mode in modes)
        require(kind in kinds)
        return File(
            File(context.filesDir, DIRECTORY),
            "${kind}_${mode}_${accountId(accountKey)}.json"
        )
    }

    private fun <T> readArray(file: File, transform: (JSONObject) -> T?): List<T>? {
        if (!file.isFile) return null
        return try {
            val array = JSONArray(file.readText())
            val result = mutableListOf<T>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: return null
                val value = transform(obj) ?: return null
                result.add(value)
            }
            result
        } catch (_: Exception) {
            null
        }
    }

    private fun nullableString(obj: JSONObject, key: String): String? =
        obj.optString(key).takeIf { it.isNotEmpty() }

    private fun XItem.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("icon", icon)
        .put("categoryId", categoryId)
        .put("ext", ext)
        .put("season", season)

    private fun XCategory.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)

    private fun write(file: File, array: JSONArray) {
        synchronized(this) {
            file.parentFile?.mkdirs()
            file.writeText(array.toString())
        }
    }

    fun readItems(context: Context, accountKey: String, mode: String): List<XItem>? =
        readArray(file(context, accountKey, mode, "items")) { obj ->
            XItem(
                id = obj.optString("id"),
                name = obj.optString("name"),
                icon = nullableString(obj, "icon"),
                categoryId = nullableString(obj, "categoryId"),
                ext = nullableString(obj, "ext"),
                season = if (obj.has("season") && !obj.isNull("season")) obj.optInt("season") else null
            )
        }

    fun readCategories(context: Context, accountKey: String, mode: String): List<XCategory>? =
        readArray(file(context, accountKey, mode, "categories")) { obj ->
            XCategory(obj.optString("id"), obj.optString("name"))
        }

    fun writeItems(context: Context, accountKey: String, mode: String, items: List<XItem>) {
        val array = JSONArray()
        items.forEach { array.put(it.toJson()) }
        write(file(context, accountKey, mode, "items"), array)
    }

    fun writeCategories(
        context: Context,
        accountKey: String,
        mode: String,
        categories: List<XCategory>
    ) {
        val array = JSONArray()
        categories.forEach { array.put(it.toJson()) }
        write(file(context, accountKey, mode, "categories"), array)
    }

    fun isFresh(context: Context, accountKey: String, mode: String, kind: String): Boolean {
        val file = file(context, accountKey, mode, kind)
        val age = System.currentTimeMillis() - file.lastModified()
        return file.isFile && age in 0..MAX_AGE_MS
    }

    fun clear(context: Context, accountKey: String) {
        modes.forEach { mode ->
            kinds.forEach { kind -> file(context, accountKey, mode, kind).delete() }
        }
    }

    fun clearAll(context: Context) {
        File(context.filesDir, DIRECTORY).deleteRecursively()
    }
}
