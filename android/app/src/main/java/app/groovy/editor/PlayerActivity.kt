package app.groovy.editor

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.Toast

/** La pagina Groovy (WebView) con sopra "Elenco" e "Salva". Si apre anche toccando un link. */
class PlayerActivity : Activity() {
    private lateinit var library: Library
    private lateinit var web: WebView
    private val main = Handler(Looper.getMainLooper())
    private var savedId: String? = null       // spartito dell'elenco aperto, se c'è
    private var baseline: String? = null      // link com'era all'apertura o all'ultimo salvataggio
    private var draft: String? = null         // ultimo stato, per quando Android chiude l'app in sottofondo
    private var pending: ((String, String) -> Unit)? = null
    private var fileToSave: String? = null
    private var crashes = 0

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        library = Library(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)   // mentre si studia lo schermo resta acceso

        val url = Web.normalize(intent.data ?: Uri.parse(Web.PAGE))
        savedId = state?.getString(ID) ?: intent.getStringExtra(ID) ?: library.findUrl(url)?.id
        baseline = state?.getString(BASELINE)
        draft = state?.getString(DRAFT)
        crashes = state?.getInt(CRASHES) ?: 0
        if (state == null && savedId == null) Web.refresh(this)

        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webChromeClient = WebChromeClient()       // finestre di conferma della pagina
            webViewClient = Client()
            addJavascriptInterface(Bridge(), "GroovyApp")
        }
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(Color.WHITE); setPadding(dp(8), dp(4), dp(8), dp(4))
            addView(button("‹ Elenco", false) { leave { toLibrary() } })
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(button("Salva", true) { withState { link, title -> save(link, title) {} } })
        }
        setInsetContent(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(web, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        })
        if (Build.VERSION.SDK_INT >= 33)
            onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { leave { finish() } }
        web.loadUrl(draft ?: url)
    }

    @SuppressLint("GestureBackNavigation")   // da Android 13 vale la callback registrata in onCreate
    @Deprecated("Serve fino ad Android 12")
    override fun onBackPressed() = leave { finish() }

    override fun onPause() {
        super.onPause()
        web.evaluateJavascript("if (playing) stop()", null)
        askState()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString(ID, savedId); out.putString(BASELINE, baseline); out.putString(DRAFT, draft); out.putInt(CRASHES, crashes)
    }

    override fun onDestroy() { main.removeCallbacksAndMessages(null); web.destroy(); super.onDestroy() }

    // ---------- stato della pagina: link e titolo attuali ----------
    private fun askState() = web.evaluateJavascript(
        "(async () => { await READY; GroovyApp.state(await makeLink(), DATA.title); })()", null)

    private fun withState(then: (String, String) -> Unit) { pending = then; askState() }

    private fun onState(link: String, title: String) {
        draft = link; crashes = 0
        if (baseline == null) baseline = link
        pending?.let { pending = null; it(link, title) }
    }

    /** Esce; se ci sono modifiche non salvate prima chiede. */
    private fun leave(go: () -> Unit) {
        main.removeCallbacksAndMessages(null)
        withState { link, title ->
            main.removeCallbacksAndMessages(null)
            if (link == baseline) go()
            else AlertDialog.Builder(this).setMessage("Ci sono modifiche non salvate.")
                .setPositiveButton("Salva") { _, _ -> save(link, title, go) }
                .setNegativeButton("Esci senza salvare") { _, _ -> go() }
                .setNeutralButton("Annulla", null).show()
        }
        main.postDelayed({      // la pagina non risponde: mai buttare via le modifiche senza chiedere
            pending = null
            AlertDialog.Builder(this).setMessage("La pagina non risponde. Uscire lo stesso?")
                .setPositiveButton("Esci") { _, _ -> go() }.setNegativeButton("Aspetta", null).show()
        }, 3000)
    }

    private fun toLibrary() {
        startActivity(Intent(this, LibraryActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }

    // ---------- salvataggio ----------
    private fun save(link: String, title: String, then: () -> Unit) {
        val open = library.find(savedId)
        if (open != null) { store(open.copy(url = link), then); return }
        askTitle("Salva nell'elenco", title) { name ->
            val same = library.findTitle(name)
            if (same == null) store(Groove(Library.newId(), name, link), then)
            else AlertDialog.Builder(this).setMessage("“${same.title}” c'è già nell'elenco.")
                .setPositiveButton("Sostituisci") { _, _ -> store(same.copy(url = link), then) }
                .setNegativeButton("Tieni entrambi") { _, _ -> store(Groove(Library.newId(), name, link), then) }
                .setNeutralButton("Annulla", null).show()
        }
    }

    private fun store(g: Groove, then: () -> Unit) {
        library.put(g); savedId = g.id; baseline = g.url
        toast("“${g.title}” salvato")
        then()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    @Deprecated("API semplice, senza librerie aggiuntive")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val html = fileToSave; fileToSave = null
        val uri = data?.data
        if (request != SAVE_FILE || result != RESULT_OK || uri == null || html == null) return
        runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(html.toByteArray()) } }
            .onSuccess { toast("File salvato") }.onFailure { toast("Non sono riuscito a salvare il file") }
    }

    /** Quello che la pagina può chiedere all'app (window.GroovyApp). */
    private inner class Bridge {
        @JavascriptInterface fun state(link: String, title: String) = runOnUiThread { if (!isDestroyed) onState(link, title) }
        @JavascriptInterface fun share(title: String, url: String) = runOnUiThread { shareLink(title, url) }
        @JavascriptInterface fun saveFile(name: String, html: String) = runOnUiThread {
            fileToSave = html
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/html").putExtra(Intent.EXTRA_TITLE, name), SAVE_FILE)
        }
    }

    private inner class Client : WebViewClient() {
        // la pagina arriva sempre dall'app, mai dalla rete: funziona offline
        override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? =
            if (Web.isPage(r.url)) WebResourceResponse("text/html", "utf-8", Web.open(this@PlayerActivity)) else null

        // qualsiasi altro indirizzo si apre nel browser
        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
            if (Web.isPage(r.url)) return false
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, r.url)) }
            return true
        }

        // Android può chiudere il motore della pagina se manca memoria: si riparte dall'ultimo stato, senza far cadere l'app
        override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean {
            if (v !== web || isFinishing) return true
            if (crashes++ == 0) recreate()
            else { toast("La pagina si è chiusa. Riprova."); finish() }
            return true
        }

        override fun onPageFinished(v: WebView, url: String) { if (baseline == null) askState() }
    }

    companion object {
        const val ID = "id"
        private const val BASELINE = "baseline"
        private const val DRAFT = "draft"
        private const val CRASHES = "crashes"
        private const val SAVE_FILE = 1
    }
}
