package com.gokhanergun.indirici

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject

object Defaults {
    val map = mapOf(
        // görünüm
        "theme" to "system", "dynamic" to "true", "accent" to "default", "fontScale" to "1.00",
        // varsayılan indirme seçimleri
        "mode" to "video", "vq" to "best", "vf" to "mp4", "af" to "mp3", "aq" to "0",
        // indirme
        "maxParallel" to "2", "fragments" to "4", "limit" to "", "playlist" to "false",
        "template" to "title", "wifiOnly" to "false",
        // gömme / ekstra
        "thumb" to "true", "meta" to "true", "chapters" to "false",
        "subs" to "false", "subLangs" to "tr,en", "embedSubs" to "false",
        "sponsor" to "false", "proxy" to "", "extra" to "",
        // genel
        "notify" to "true", "clipboard" to "true",
        // yt-dlp
        "channel" to "stable", "autoUpdate" to "true", "lastUpd" to "0",
    )
}

/** Compose ile reaktif çalışan basit ayar deposu. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("indirici", Context.MODE_PRIVATE)
    private val state = mutableStateMapOf<String, String>().also { m ->
        Defaults.map.forEach { (k, v) -> m[k] = sp.getString(k, v) ?: v }
    }

    fun s(k: String): String = state[k] ?: Defaults.map[k] ?: ""
    fun b(k: String): Boolean = s(k) == "true"
    fun i(k: String): Int = s(k).toIntOrNull() ?: 0
    fun f(k: String): Float = s(k).toFloatOrNull() ?: 1f

    fun set(k: String, v: String) {
        state[k] = v
        sp.edit().putString(k, v).apply()
    }

    fun set(k: String, v: Boolean) = set(k, v.toString())

    var history: String
        get() = sp.getString("history", "[]") ?: "[]"
        set(v) { sp.edit().putString("history", v).apply() }
}

data class Hist(
    val title: String,
    val name: String,
    val uri: String,
    val mime: String,
    val size: Long,
    val time: Long,
    val mode: String,
)

object HistStore {
    val items = mutableStateListOf<Hist>()

    fun load() {
        items.clear()
        try {
            val a = JSONArray(App.prefs.history)
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                items.add(
                    Hist(
                        o.optString("title"), o.optString("name"), o.optString("uri"),
                        o.optString("mime"), o.optLong("size"), o.optLong("time"), o.optString("mode"),
                    )
                )
            }
        } catch (_: Exception) {
        }
    }

    fun add(h: Hist) {
        items.add(0, h)
        while (items.size > 300) items.removeAt(items.size - 1)
        save()
    }

    fun remove(h: Hist) {
        items.remove(h)
        save()
    }

    private fun save() {
        val a = JSONArray()
        items.toList().forEach {
            a.put(
                JSONObject().put("title", it.title).put("name", it.name).put("uri", it.uri)
                    .put("mime", it.mime).put("size", it.size).put("time", it.time).put("mode", it.mode)
            )
        }
        App.prefs.history = a.toString()
    }
}
