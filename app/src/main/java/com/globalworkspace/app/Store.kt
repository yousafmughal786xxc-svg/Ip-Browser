package com.globalworkspace.app

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

data class Server(val id: String, val name: String, val country: String, val city: String, val config: String)
data class Site(val name: String, val url: String, val icon: String)
data class Entry(val title: String, val url: String)

/** Normalises user input like "uk" or "usa" to an ISO code used for matching (US, GB, ...). */
fun normCountry(s: String): String {
    val c = s.trim().uppercase(Locale.ROOT)
    return when (c) {
        "UK", "GBR", "UNITED KINGDOM", "ENGLAND" -> "GB"
        "USA", "UNITED STATES", "AMERICA" -> "US"
        else -> c
    }
}

fun countryLabel(code: String): String = when (code) {
    "US" -> "USA"
    "GB" -> "UK"
    else -> Locale("", code).displayCountry.ifBlank { code }
}

class Store(ctx: Context) {
    private val c = ctx.applicationContext
    private val p: SharedPreferences = c.getSharedPreferences("gw", Context.MODE_PRIVATE)

    // VPN configs contain private keys, so they live in encrypted storage.
    private val secure: SharedPreferences by lazy {
        val mk = MasterKey.Builder(c).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            c, "gw_secure", mk,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    var country: String
        get() = p.getString("country", "US")!!
        set(v) = p.edit().putString("country", v).apply()
    var mode: String // full | workspace | perapp
        get() = p.getString("mode", "full")!!
        set(v) = p.edit().putString("mode", v).apply()
    var apps: List<String>
        get() = (p.getString("apps", "") ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }
        set(v) = p.edit().putString("apps", v.joinToString(",")).apply()
    var lockdown: Boolean
        get() = p.getBoolean("lockdown", true)
        set(v) = p.edit().putBoolean("lockdown", v).apply()
    var autoConnect: Boolean
        get() = p.getBoolean("autoConnect", false)
        set(v) = p.edit().putBoolean("autoConnect", v).apply()
    var rotate: Boolean
        get() = p.getBoolean("rotate", false)
        set(v) = p.edit().putBoolean("rotate", v).apply()
    var rotateMin: Int
        get() = p.getInt("rotateMin", 10)
        set(v) = p.edit().putInt("rotateMin", v).apply()
    var search: String // google | ddg | bing
        get() = p.getString("search", "google")!!
        set(v) = p.edit().putString("search", v).apply()

    // ---- Servers (encrypted) ----
    var servers: List<Server>
        get() {
            val a = JSONArray(secure.getString("servers", "[]"))
            return (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Server(o.getString("id"), o.getString("name"), o.getString("country"), o.optString("city"), o.getString("config"))
            }
        }
        set(v) {
            val a = JSONArray()
            v.forEach {
                a.put(JSONObject().put("id", it.id).put("name", it.name).put("country", it.country)
                    .put("city", it.city).put("config", it.config))
            }
            secure.edit().putString("servers", a.toString()).apply()
        }

    fun newId(): String = UUID.randomUUID().toString()

    // ---- Websites ----
    var sites: List<Site>
        get() {
            val s = p.getString("sites", null)
            if (s == null) return defaultSites()
            val a = JSONArray(s)
            return (0 until a.length()).map {
                val o = a.getJSONObject(it); Site(o.getString("n"), o.getString("u"), o.optString("i"))
            }
        }
        set(v) {
            val a = JSONArray()
            v.forEach { a.put(JSONObject().put("n", it.name).put("u", it.url).put("i", it.icon)) }
            p.edit().putString("sites", a.toString()).apply()
        }

    private fun defaultSites() = listOf(
        Site("Google", "https://www.google.com", "🔎"),
        Site("Gmail", "https://mail.google.com", "✉️"),
        Site("YouTube", "https://www.youtube.com", "▶️"),
        Site("Google Drive", "https://drive.google.com", "📁"),
        Site("Google Docs", "https://docs.google.com", "📝"),
        Site("Google AI Studio", "https://aistudio.google.com", "🤖")
    )

    // ---- Bookmarks / history ----
    private fun readList(key: String): MutableList<Entry> {
        val a = JSONArray(p.getString(key, "[]"))
        return (0 until a.length()).map { val o = a.getJSONObject(it); Entry(o.getString("t"), o.getString("u")) }.toMutableList()
    }
    private fun writeList(key: String, l: List<Entry>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("t", it.title).put("u", it.url)) }
        p.edit().putString(key, a.toString()).apply()
    }
    var bookmarks: List<Entry>
        get() = readList("bookmarks")
        set(v) = writeList("bookmarks", v)
    var history: List<Entry>
        get() = readList("history")
        set(v) = writeList("history", v)

    fun addHistory(title: String, url: String) {
        val l = readList("history")
        if (l.isNotEmpty() && l[0].url == url) return
        l.add(0, Entry(title.ifBlank { url }, url))
        writeList("history", l.take(300))
    }
}
