package app.groovy.editor

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView

const val VIOLET = 0xFF7A2BE2.toInt()
const val INK = 0xFF1D1D1F.toInt()
const val MUTE = 0xFF6B6B72.toInt()

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun Context.button(label: String, primary: Boolean, onClick: () -> Unit) = TextView(this).apply {
    text = label; textSize = 15f; gravity = Gravity.CENTER
    typeface = android.graphics.Typeface.DEFAULT_BOLD
    setTextColor(if (primary) Color.WHITE else INK)
    val shape = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(if (primary) VIOLET else 0xFFEEF0F4.toInt()) }
    background = RippleDrawable(ColorStateList.valueOf(0x33000000), shape, null)
    minHeight = dp(44); setPadding(dp(18), dp(8), dp(18), dp(8))
    isClickable = true; isFocusable = true
    accessibilityDelegate = object : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host, info); info.className = "android.widget.Button"
        }
    }
    setOnClickListener { onClick() }
}

/** Da Android 15 l'app va sotto le barre di sistema: lascia lo spazio (tastiera compresa). */
fun Activity.setInsetContent(v: View) {
    if (Build.VERSION.SDK_INT >= 35) v.setOnApplyWindowInsetsListener { view, i ->
        val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
        view.setPadding(b.left, b.top, b.right, b.bottom)
        WindowInsets.CONSUMED
    }
    setContentView(v)
}

fun Activity.shareLink(title: String, url: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TITLE, title)
        .putExtra(Intent.EXTRA_TEXT, "$title\n$url")
    startActivity(Intent.createChooser(i, null))
}

fun Activity.askTitle(heading: String, current: String, onOk: (String) -> Unit) {
    val input = EditText(this).apply {
        setText(current); isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        selectAll()
    }
    val box = FrameLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(input) }
    AlertDialog.Builder(this).setTitle(heading).setView(box)
        .setPositiveButton("Salva") { _, _ -> onOk(input.text.toString().trim().ifEmpty { current }) }
        .setNegativeButton("Annulla", null)
        .create().apply { window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE) }.show()
    input.requestFocus()
}
