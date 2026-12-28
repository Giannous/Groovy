package app.groovy.editor

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** La pagina web: copia dentro l'app (offline) che si aggiorna da sola quando cambia il sito. */
object Web {
    const val HOST = "giannous.github.io"
    const val PAGE = "https://$HOST/Groovy/"

    fun isPage(u: Uri): Boolean =
        u.scheme == "https" && u.host.equals(HOST, true) && u.path.orEmpty().trimEnd('/') in setOf("/Groovy", "/Groovy/index.html")

    /** Indirizzo da aprire per un link ricevuto: sempre la nostra pagina, più lo spartito dopo il #. */
    fun normalize(u: Uri): String {
        val f = u.encodedFragment.orEmpty()
        return if (f.startsWith("g=")) "$PAGE#$f" else PAGE
    }

    /** Primo link Groovy dentro un testo qualsiasi (es. un messaggio intero). */
    fun findLink(text: String): String? = Regex("https://\\S+").findAll(text)
        .map { Uri.parse(it.value) }.firstOrNull { isPage(it) && it.encodedFragment.orEmpty().startsWith("g=") }
        ?.let { normalize(it) }

    // la copia scaricata vale solo per la versione dell'app che l'ha scaricata
    @Suppress("DEPRECATION")
    private fun cached(c: Context): File {
        val updated = c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime
        return File(c.filesDir, "page-$updated.html")
    }

    fun open(c: Context): InputStream = cached(c).let { if (it.exists()) it.inputStream() else c.assets.open("index.html") }

    /** Scarica l'ultima versione in sottofondo; si vede alla prossima apertura. Senza rete non fa niente. */
    fun refresh(context: Context) {
        val c = context.applicationContext
        thread {
            runCatching {
                val con = URL(PAGE).openConnection() as HttpURLConnection
                con.connectTimeout = 10_000; con.readTimeout = 15_000
                val html = try {
                    if (con.responseCode != 200) return@runCatching
                    con.inputStream.use { it.readBytes() }
                } finally { con.disconnect() }
                // solo una pagina completa e che conosce l'app
                val s = String(html)
                if (!s.contains("window.GroovyApp") || !s.trimEnd().endsWith("</html>")) return@runCatching
                val dst = cached(c)
                val tmp = File.createTempFile("page", ".tmp", c.cacheDir)
                tmp.writeBytes(html)
                c.filesDir.listFiles { f -> f.name.startsWith("page-") && f != dst }?.forEach { it.delete() }
                tmp.renameTo(dst)
            }
        }
    }
}
