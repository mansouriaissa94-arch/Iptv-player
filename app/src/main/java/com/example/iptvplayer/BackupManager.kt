package com.example.iptvplayer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object BackupManager {
    private const val APP_ID = "nuvex"
    private const val VERSION = 1

    // Les rappels (alarmes système) ne sont pas inclus.
    private val PREFS = listOf(
        "xtream", "accounts", "fav", "favnames", "recent", "resume",
        "watched", "tracks", "plays", "theme", "settings", "ui", "profiles"
    )

    fun export(context: Context): String {
        val data = JSONObject()
        for (name in PREFS) {
            val all = context.getSharedPreferences(name, Context.MODE_PRIVATE).all
            if (all.isEmpty()) continue
            val obj = JSONObject()
            for ((key, value) in all) {
                if (value == null) continue
                obj.put(key, encode(value))
            }
            data.put(name, obj)
        }
        return JSONObject()
            .put("app", APP_ID)
            .put("version", VERSION)
            .put("data", data)
            .toString(2)
    }

    fun import(context: Context, json: String) {
        val root = JSONObject(json)
        if (root.optString("app") != APP_ID) {
            throw Exception("Fichier de sauvegarde invalide")
        }
        val data = root.optJSONObject("data")
            ?: throw Exception("Sauvegarde vide ou incomplète")
        for (name in PREFS) {
            val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE)
                .edit().clear()
            val obj = data.optJSONObject(name)
            if (obj != null) {
                for (key in obj.keys()) {
                    when (val value = decode(obj.getJSONObject(key))) {
                        is String -> editor.putString(key, value)
                        is Set<*> -> {
                            @Suppress("UNCHECKED_CAST")
                            editor.putStringSet(key, value as Set<String>)
                        }
                        is Int -> editor.putInt(key, value)
                        is Long -> editor.putLong(key, value)
                        is Float -> editor.putFloat(key, value)
                        is Boolean -> editor.putBoolean(key, value)
                    }
                }
            }
            editor.apply()
        }
    }

    private fun encode(value: Any): JSONObject = when (value) {
        is String -> JSONObject().put("t", "s").put("v", value)
        is Set<*> -> {
            val arr = JSONArray()
            value.forEach { arr.put(it) }
            JSONObject().put("t", "set").put("v", arr)
        }
        is Int -> JSONObject().put("t", "i").put("v", value)
        is Long -> JSONObject().put("t", "l").put("v", value)
        is Float -> JSONObject().put("t", "f").put("v", value)
        is Boolean -> JSONObject().put("t", "b").put("v", value)
        else -> JSONObject().put("t", "s").put("v", value.toString())
    }

    private fun decode(obj: JSONObject): Any? {
        val v = obj.opt("v") ?: return null
        return when (obj.optString("t")) {
            "s" -> v.toString()
            "set" -> {
                val arr = v as? JSONArray ?: return null
                val set = mutableSetOf<String>()
                for (i in 0 until arr.length()) set.add(arr.optString(i))
                set
            }
            "i" -> (v as? Number)?.toInt()
            "l" -> (v as? Number)?.toLong()
            "f" -> (v as? Number)?.toFloat()
            "b" -> v as? Boolean
            else -> null
        }
    }
}
