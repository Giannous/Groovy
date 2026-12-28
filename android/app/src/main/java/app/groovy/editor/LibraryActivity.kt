package app.groovy.editor

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Schermata iniziale: i titoli degli spartiti salvati. */
class LibraryActivity : Activity() {
    private lateinit var library: Library
    private lateinit var list: LinearLayout
    private lateinit var linkBox: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        library = Library(this)
        if (savedInstanceState == null) Web.refresh(this)

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        linkBox = linkCard()
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.logo); adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_START
            contentDescription = "Groovy"
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(16))
            addView(logo, LinearLayout.LayoutParams(WRAP_CONTENT, dp(40)))
            addView(linkBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(16) })
            addView(list, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        }
        val bar = LinearLayout(this).apply {
            setPadding(dp(16), dp(10), dp(16), dp(12))
            addView(button("＋ Nuovo", true) { openPage(Web.PAGE, null) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(button("Incolla link", false) { paste() }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { leftMargin = dp(10) })
        }
        setInsetContent(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(ScrollView(context).apply { addView(content) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(bar)
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
        linkBox.visibility = if (linksEnabled()) View.GONE else View.VISIBLE
    }

    private fun refresh() {
        list.removeAllViews()
        val all = library.all()
        if (all.isEmpty()) list.addView(TextView(this).apply {
            text = "Nessuno spartito salvato.\n\nApri un link di Groovy e premi “Salva”: lo ritrovi qui, anche senza internet."
            textSize = 16f; setTextColor(MUTE); setPadding(0, dp(24), 0, 0)
        })
        all.forEach { list.addView(row(it)) }
    }

    private fun row(g: Groove): View {
        val ripple = TypedValue().also { theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true) }.resourceId
        val round = TypedValue().also { theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, it, true) }.resourceId
        val title = TextView(this).apply {
            text = g.title; textSize = 18f; setTextColor(INK); maxLines = 2; ellipsize = TextUtils.TruncateAt.END
        }
        val more = TextView(this).apply {
            text = "⋮"; textSize = 22f; setTextColor(MUTE); gravity = Gravity.CENTER; setBackgroundResource(round)
            contentDescription = "Opzioni per ${g.title}"
            setOnClickListener { menu(it, g) }
        }
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(56); setBackgroundResource(ripple)
            addView(title, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(more, LinearLayout.LayoutParams(dp(48), dp(48)))
            setOnClickListener { openPage(g.url, g.id) }
            setOnLongClickListener { menu(more, g); true }
        }
    }

    private fun menu(anchor: View, g: Groove) = PopupMenu(this, anchor).apply {
        menu.add("Condividi").setOnMenuItemClickListener { shareLink(g.title, g.url); true }
        menu.add("Rinomina").setOnMenuItemClickListener {
            askTitle("Rinomina", g.title) { t -> library.put(g.copy(title = t)); refresh() }; true
        }
        menu.add("Elimina").setOnMenuItemClickListener {
            AlertDialog.Builder(this@LibraryActivity).setMessage("Eliminare “${g.title}”?")
                .setPositiveButton("Elimina") { _, _ -> library.delete(g.id); refresh() }
                .setNegativeButton("Annulla", null).show(); true
        }
    }.show()

    private fun paste() {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip
        val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(this).toString() else ""
        val url = Web.findLink(text)
        if (url == null) Toast.makeText(this, "Negli appunti non c'è un link di Groovy.", Toast.LENGTH_LONG).show()
        else openPage(url, null)
    }

    private fun openPage(url: String, id: String?) =
        startActivity(Intent(this, PlayerActivity::class.java).setData(Uri.parse(url)).putExtra(PlayerActivity.ID, id))

    // ---- apertura dei link: da Android 12 va attivata una volta nelle impostazioni ----
    private fun linksEnabled(): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val s = getSystemService(DomainVerificationManager::class.java).getDomainVerificationUserState(packageName) ?: return true
        val host = s.hostToStateMap[Web.HOST]
        return host == DomainVerificationUserState.DOMAIN_STATE_VERIFIED ||
            (s.isLinkHandlingAllowed && host == DomainVerificationUserState.DOMAIN_STATE_SELECTED)
    }

    private fun linkCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(14))
        background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(0xFFF3EBFD.toInt()) }
        addView(TextView(context).apply {
            text = "Vuoi aprire i link di Groovy direttamente qui? Nella prossima schermata premi “Aggiungi link” e spunta ${Web.HOST}."
            textSize = 15f; setTextColor(INK)
        })
        addView(button("Attiva i link", true) {
            if (Build.VERSION.SDK_INT >= 31) {
                val pkg = Uri.parse("package:$packageName")
                runCatching { startActivity(Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, pkg)) }
                    .onFailure { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)) }
            }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(10) })
    }
}
