package com.anvil.ide

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView

/** The website preview: a WebView pointed at the local project server (or at your PHP server). */
class PreviewView(ctx: Context, private val host: IdeHost) : LinearLayout(ctx) {
    private val server = PreviewServer { host.currentProject?.let { host.projects.dir(it) } }
    private lateinit var web: WebView
    private lateinit var urlText: TextView
    private lateinit var note: TextView
    private var entry: String? = null

    init {
        orientation = VERTICAL
        setBackgroundColor(pal.bg)
        val bar = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(ctx.dp(6), 0, ctx.dp(6), 0); setBackgroundColor(pal.panel) }
        bar.addView(iconBtn(ctx, Ic.BACK, pal.text, 20, 9) { if (web.canGoBack()) web.goBack() }, lp(WRAP, WRAP))
        urlText = mono(ctx, "", 12f, pal.sub).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE; setPadding(ctx.dp(8), 0, ctx.dp(8), 0) }
        bar.addView(urlText, lp(0, WRAP, 1f))
        bar.addView(iconBtn(ctx, Ic.REFRESH, pal.text, 20, 9) { reload() }, lp(WRAP, WRAP))
        addView(bar, lp(MATCH, WRAP))
        note = label(ctx, T.s("preview_php_note"), 12f, pal.warn).apply {
            setPadding(ctx.dp(12), ctx.dp(6), ctx.dp(12), ctx.dp(6)); setBackgroundColor(Theme.alpha(pal.warn, 0x22)); visibility = GONE
        }
        addView(note, lp(MATCH, WRAP))
        web = makeWeb(ctx)
        addView(web, lp(MATCH, 0, 1f))
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun makeWeb(ctx: Context): WebView = WebView(ctx).apply {
        setBackgroundColor(0xFFFFFFFF.toInt())
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val u = r.url
                val local = u.host == "127.0.0.1" || u.host == "localhost"
                if (local || u.scheme == "about" || u.scheme == "data") return false
                try { context.startActivity(Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
                return true
            }
            override fun onPageFinished(v: WebView, url: String) { urlText.text = url.replace(Regex("^http://127\\.0\\.0\\.1:\\d+/[0-9a-f]+"), "") .ifEmpty { "/" } }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                val lvl = m.messageLevel().name.lowercase()
                host.terminalPrint("[${lvl}] ${m.message()}  (${m.sourceId().substringAfterLast('/')}:${m.lineNumber()})")
                return true
            }
        }
    }

    /** Points the preview at the project's entry page (index.html / index.php). */
    fun open(entryFile: String?) {
        entry = entryFile
        if (entryFile == null) { web.loadUrl("about:blank"); note.visibility = GONE; return }
        val php = entryFile.endsWith(".php", true)
        val phpUrl = host.prefs.phpUrl
        if (php && phpUrl.isNotEmpty()) {
            note.visibility = GONE
            web.loadUrl(phpUrl.trimEnd('/') + "/" + entryFile)
        } else {
            note.text = T.s("preview_php_note")
            note.visibility = if (php) VISIBLE else GONE
            web.loadUrl(server.urlFor(entryFile))
        }
    }

    fun reload() { if (entry != null) web.reload() }

    /** The WebView must not live in two parents; callers re-attach this view with removeView/addView. */
    fun destroy() { server.stop(); web.destroy() }
}
