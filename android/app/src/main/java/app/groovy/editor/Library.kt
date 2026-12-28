package app.groovy.editor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Uno spartito salvato: solo il titolo mostrato e il link, che contiene tutto lo spartito. */
data class Groove(val id: String, val title: String, val url: String)

/** Elenco degli spartiti salvati sul telefono (SharedPreferences, JSON). */
class Library(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)

    fun all(): List<Groove> {
        val a = JSONArray(prefs.getString(KEY, "[]"))
        return (0 until a.length()).map { a.getJSONObject(it) }
            .map { Groove(it.getString("id"), it.getString("title"), it.getString("url")) }
            .sortedBy { it.title.lowercase() }
    }

    fun find(id: String?): Groove? = all().firstOrNull { it.id == id }
    fun findUrl(url: String): Groove? = all().firstOrNull { it.url == url }
    fun findTitle(title: String): Groove? = all().firstOrNull { it.title.equals(title, ignoreCase = true) }

    /** Aggiunge o, se l'id esiste già, sostituisce. */
    fun put(g: Groove) = store(all().filter { it.id != g.id } + g)
    fun delete(id: String) = store(all().filter { it.id != id })

    private fun store(list: List<Groove>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("title", it.title).put("url", it.url)) }
        prefs.edit().putString(KEY, a.toString()).apply()
    }

    companion object {
        private const val KEY = "grooves"
        fun newId(): String = UUID.randomUUID().toString()
    }
}
