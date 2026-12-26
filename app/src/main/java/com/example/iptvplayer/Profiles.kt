package com.example.iptvplayer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Profile(
    val id: String,
    val name: String,
    val pin: String,
    val kids: Boolean,
    val accountKeys: Set<String> = emptySet()
)

object Profiles {
    const val DEFAULT_ID = "default"

    private fun prefs(context: Context) =
        context.getSharedPreferences("profiles", Context.MODE_PRIVATE)

    fun defaultProfile() = Profile(DEFAULT_ID, "Principal", "", false)

    fun displayName(context: Context, profile: Profile): String =
        if (profile.id == DEFAULT_ID && profile.name == "Principal") {
            AppLocalization.text(context, "Principal")
        } else {
            profile.name
        }

    fun all(context: Context): List<Profile> {
        val raw = prefs(context).getString("list", null)
        if (raw.isNullOrEmpty()) {
            val def = defaultProfile()
            save(context, listOf(def))
            return listOf(def)
        }
        return try {
            val arr = JSONArray(raw)
            val list = (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val accountKeys = o.optJSONArray("accounts")?.let { accounts ->
                    (0 until accounts.length()).mapNotNull { index ->
                        accounts.optString(index).takeIf { it.isNotEmpty() }
                    }.toSet()
                } ?: emptySet()
                val p = Profile(
                    o.optString("id"), o.optString("name"),
                    o.optString("pin"), o.optBoolean("kids"), accountKeys
                )
                if (p.id.isEmpty() || p.name.isEmpty()) null else p
            }
            if (list.isEmpty()) listOf(defaultProfile()) else list
        } catch (e: Exception) {
            listOf(defaultProfile())
        }
    }

    fun save(context: Context, list: List<Profile>) {
        val arr = JSONArray()
        list.forEach { p ->
            val accounts = JSONArray()
            p.accountKeys.sorted().forEach { accounts.put(it) }
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("pin", p.pin)
                    .put("kids", p.kids)
                    .put("accounts", accounts)
            )
        }
        prefs(context).edit().putString("list", arr.toString()).apply()
    }

    fun current(context: Context): Profile {
        val id = prefs(context).getString("current", null) ?: DEFAULT_ID
        return all(context).firstOrNull { it.id == id } ?: defaultProfile()
    }

    fun setCurrent(context: Context, id: String) {
        prefs(context).edit().putString("current", id).apply()
    }

    fun newId(): String = UUID.randomUUID().toString()

    // Le profil par défaut garde les clés de favoris historiques,
    // les autres profils préfixent les clés avec leur id.
    fun favPrefix(profile: Profile): String =
        if (profile.id == DEFAULT_ID) "" else "${profile.id}|"

    fun stripFavPrefix(key: String): String {
        val i = key.indexOf('|')
        return if (i >= 0) key.substring(i + 1) else key
    }
}
