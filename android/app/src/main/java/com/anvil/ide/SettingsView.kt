package com.anvil.ide

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class ToggleView(ctx: Context) : View(ctx) {
    var onToggle: ((Boolean) -> Unit)? = null
    var checked = false
        private set
    private var t = 0f
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    init {
        isClickable = true
        setOnClickListener { set(!checked); onToggle?.invoke(checked) }
    }

    fun set(v: Boolean, animate: Boolean = true) {
        checked = v
        val target = if (v) 1f else 0f
        if (!animate) { t = target; invalidate(); return }
        ValueAnimator.ofFloat(t, target).apply { duration = 160; addUpdateListener { t = it.animatedValue as Float; invalidate() }; start() }
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(context.dp(46), context.dp(28))

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        track.color = if (t > 0.5f) pal.accent else pal.panel2
        c.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, track)
        c.drawCircle(h / 2 + (w - h) * t, h / 2, h / 2 - context.dpf(3.5f), knob)
    }
}

/** Appearance, language, editor options, PHP preview address, plugins and the list of languages. */
class SettingsView(ctx: Context, private val prefs: Prefs, private val plugins: Plugins, private val onRecreate: () -> Unit,
                   private val pickPluginFile: () -> Unit, private val addExample: () -> Unit, private val toast: (String) -> Unit,
                   private val onEditorOptions: () -> Unit) : ScrollView(ctx) {
    private val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(ctx.dp(14), ctx.dp(10), ctx.dp(14), ctx.dp(40)) }

    init { isVerticalScrollBarEnabled = false; addView(col); render() }

    private fun row(title: String, right: View): LinearLayout = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, context.dp(7), 0, context.dp(7))
        addView(label(context, title, 14.5f, pal.text), lp(0, WRAP, 1f))
        addView(right, lp(WRAP, WRAP))
    }

    private fun value(text: String, onClick: () -> Unit) = pill(context, text, false, onClick)

    private fun stepper(get: () -> Int, set: (Int) -> Unit): LinearLayout {
        val ctx = context
        val v = label(ctx, get().toString(), 15f, pal.text, true).apply { gravity = Gravity.CENTER; minWidth = ctx.dp(34) }
        return LinearLayout(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(pill(ctx, "−", false) { set(get() - 1); v.text = get().toString() })
            addView(v)
            addView(pill(ctx, "+", false) { set(get() + 1); v.text = get().toString() })
        }
    }

    private fun toggle(get: Boolean, onChange: (Boolean) -> Unit) = ToggleView(context).apply { set(get, false); onToggle = onChange }

    fun render() {
        val ctx = context
        col.removeAllViews()
        fun section(title: String, vararg rows: View) {
            val c = card(ctx)
            c.addView(label(ctx, title, 12f, pal.sub, true), lp(MATCH, WRAP, b = ctx.dp(4)))
            rows.forEach { c.addView(it, lp(MATCH, WRAP)) }
            col.addView(c, lp(MATCH, WRAP, b = ctx.dp(12)))
        }

        val langName = if (prefs.uiLang == "auto") T.s("language_auto") else T.LANGS.first { it.first == prefs.uiLang }.second
        section(T.s("settings").uppercase(),
            row(T.s("theme"), value(if (prefs.theme == "light") T.s("theme_light") else T.s("theme_dark")) {
                Dialogs.choose(ctx, T.s("theme"), listOf(T.s("theme_dark"), T.s("theme_light")), if (prefs.theme == "light") 1 else 0) {
                    prefs.theme = if (it == 1) "light" else "dark"; onRecreate()
                }
            }),
            row(T.s("language"), value(langName) {
                val items = listOf(T.s("language_auto")) + T.LANGS.map { it.second }
                val cur = if (prefs.uiLang == "auto") 0 else T.LANGS.indexOfFirst { it.first == prefs.uiLang } + 1
                Dialogs.choose(ctx, T.s("language"), items, cur) { prefs.uiLang = if (it == 0) "auto" else T.LANGS[it - 1].first; onRecreate() }
            }))

        section("EDITOR",
            row(T.s("font_size"), stepper({ prefs.fontSize }, { prefs.fontSize = it; onEditorOptions() })),
            row(T.s("tab_width"), stepper({ prefs.tabWidth }, { prefs.tabWidth = it; onEditorOptions() })),
            row(T.s("use_tabs"), toggle(prefs.useTabs) { prefs.useTabs = it; onEditorOptions() }),
            row(T.s("word_wrap"), toggle(prefs.wordWrap) { prefs.wordWrap = it; onEditorOptions() }),
            row(T.s("autosave"), toggle(prefs.autosave) { prefs.autosave = it }))

        val php = field(ctx, T.s("php_url_hint"), mono = true).apply {
            setText(prefs.phpUrl)
            setOnFocusChangeListener { _, f -> if (!f) prefs.phpUrl = text.toString() }
        }
        section(T.s("tab_preview").uppercase(), label(ctx, T.s("php_url"), 14.5f, pal.text), php)

        // plugins
        val infos = plugins.loadAll()
        val pc = card(ctx)
        pc.addView(label(ctx, T.s("plugins"), 16f, pal.text, true))
        pc.addView(label(ctx, T.s("plugins_help"), 12.5f, pal.sub), lp(MATCH, WRAP, t = ctx.dp(4), b = ctx.dp(8)))
        if (infos.isEmpty()) pc.addView(label(ctx, T.s("plugin_none"), 13f, pal.sub))
        for (i in infos) {
            val r = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, ctx.dp(5), 0, ctx.dp(5)) }
            val tv = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            tv.addView(label(ctx, i.title, 14f, pal.text, true))
            tv.addView(label(ctx, i.error?.let { T.f("plugin_bad", it) } ?: i.langs.joinToString(", "), 12f, if (i.error != null) pal.bad else pal.sub))
            r.addView(tv, lp(0, WRAP, 1f))
            r.addView(iconBtn(ctx, Ic.TRASH, pal.bad, 20, 8) { plugins.remove(i.file); toast(T.s("plugin_removed")); onEditorOptions(); render() })
            pc.addView(r, lp(MATCH, WRAP))
        }
        val b1 = LinearLayout(ctx)
        b1.addView(pill(ctx, T.s("install_plugin_file")) { pickPluginFile() }, lp(WRAP, WRAP, r = ctx.dp(8)))
        b1.addView(pill(ctx, T.s("install_plugin_url"), false) {
            Dialogs.prompt(ctx, T.s("install_plugin_url"), T.s("plugin_url_hint"), "https://", T.s("install")) { url ->
                Thread {
                    val res = try { val body = plugins.download(url); plugins.install(body, url.substringAfterLast('/').ifEmpty { "plugin" }) } catch (e: Exception) { e.message ?: "download failed" }
                    post { if (res.isEmpty()) { toast(T.s("plugin_installed")); onEditorOptions(); render() } else toast(T.f("plugin_bad", res)) }
                }.start()
            }
        })
        pc.addView(b1, lp(WRAP, WRAP, t = ctx.dp(10)))
        pc.addView(pill(ctx, T.s("plugin_template"), false) { addExample() }, lp(WRAP, WRAP, t = ctx.dp(8)))
        col.addView(pc, lp(MATCH, WRAP, b = ctx.dp(12)))

        // built-in languages
        val lc = card(ctx)
        lc.addView(label(ctx, T.s("languages_builtin"), 16f, pal.text, true), lp(MATCH, WRAP, b = ctx.dp(6)))
        Native.languages().lines().map { it.split('\t') }.filter { it.size >= 4 && it[3] == "1" }.forEach {
            lc.addView(label(ctx, "${it[1]}  ·  ${it[2].split(',').joinToString(" ") { e -> ".$e" }}", 12.5f, pal.sub), lp(MATCH, WRAP, t = ctx.dp(2)))
        }
        col.addView(lc, lp(MATCH, WRAP))
    }
}
