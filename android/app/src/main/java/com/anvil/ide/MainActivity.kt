package com.anvil.ide

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File

class MainActivity : Activity(), IdeHost {
    private class Doc(var rel: String) {
        var dirty = false
        var lang = "plaintext"
        var text: String? = null
        var sel = 0
        val hist = History()
    }

    override lateinit var prefs: Prefs
    override lateinit var projects: Projects
    override val currentProject: String? get() = prefs.currentProject.ifEmpty { null }?.takeIf { projects.dir(it).isDirectory }

    private lateinit var plugins: Plugins
    private val main = Handler(Looper.getMainLooper())

    private lateinit var root: LinearLayout
    private lateinit var titleView: TextView
    private lateinit var content: FrameLayout
    private lateinit var nav: LinearLayout
    private val navItems = HashMap<String, LinearLayout>()

    private lateinit var tree: FileTreeView
    private lateinit var editorPage: LinearLayout
    private lateinit var editor: CodeEditor
    private lateinit var emptyView: LinearLayout
    private lateinit var docBar: LinearLayout
    private lateinit var langChip: TextView
    private lateinit var posView: TextView
    private lateinit var splitBtn: IconView
    private lateinit var splitHolder: FrameLayout
    private lateinit var terminal: TerminalView
    private lateinit var previewPage: FrameLayout
    private var preview: PreviewView? = null
    private lateinit var conn: ConnectionsView
    private lateinit var settings: SettingsView
    private lateinit var js: JsRunner

    private val docs = ArrayList<Doc>()
    private var active = -1
    private var tab = "files"
    private var prevTab = "files"
    private var adHocPreview = false
    private val pages = HashMap<String, View>()

    private val saveRun = Runnable { saveAndRefresh() }

    // ---------------------------------------------------------------------------------------------
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        prefs = Prefs(this)
        Theme.set(prefs.theme)
        T.setLang(prefs.uiLang)
        projects = Projects(this)
        plugins = Plugins(this)
        plugins.loadAll()
        js = JsRunner(this) { terminal.print(it + "\n") }

        window.setBackgroundDrawable(ColorDrawable(pal.bg))
        window.statusBarColor = pal.panel
        window.navigationBarColor = pal.panel
        if (Build.VERSION.SDK_INT >= 30) {
            val m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (pal.dark) 0 else m, m)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (pal.dark) 0 else (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or (if (Build.VERSION.SDK_INT >= 26) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0))
        }

        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(pal.bg) }
        root.addView(buildTopBar(), lp(MATCH, WRAP))
        content = FrameLayout(this)
        root.addView(content, lp(MATCH, 0, 1f))
        nav = buildNav()
        root.addView(nav, lp(MATCH, WRAP))
        setContentView(root)
        root.post { askStorage() }
        root.watchInsets { l, t, r, bt ->
            root.setPadding(l, t, r, bt)
            nav.visibility = if (bt > dp(160)) View.GONE else View.VISIBLE
        }

        buildPages()
        applyEditorPrefs()
        val cur = currentProject
        if (cur != null) openProject(cur) else { tree.setProject(null); refreshWebNav() }
        showTab("files")
    }

    // ---- building the screen ----------------------------------------------------------------------
    private fun buildTopBar(): View {
        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(pal.panel); setPadding(dp(14), dp(2), dp(4), dp(2)) }
        val titleBox = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            setOnClickListener { projectMenu() }
        }
        titleView = label(this, "Anvil", 17f, pal.text, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        titleBox.addView(titleView, lp(WRAP, WRAP))
        titleBox.addView(IconView(this, Ic.CHEVRON_D, pal.sub, 16), lp(WRAP, WRAP, l = dp(4)))
        bar.addView(titleBox, lp(0, WRAP, 1f))
        bar.addView(iconBtn(this, Ic.FORMAT, pal.text) { formatCurrent() }, lp(WRAP, WRAP))
        bar.addView(iconBtn(this, Ic.PLAY, pal.accent) { runCurrent() }, lp(WRAP, WRAP))
        bar.addView(iconBtn(this, Ic.MORE, pal.text) { moreMenu() }, lp(WRAP, WRAP))
        bar.addView(iconBtn(this, Ic.GEAR, pal.text) { if (tab != "settings") { prevTab = tab; showTab("settings") } else showTab(prevTab) }, lp(WRAP, WRAP))
        return bar
    }

    private fun buildNav(): LinearLayout {
        val n = LinearLayout(this).apply { setBackgroundColor(pal.panel) }
        fun item(id: String, icon: Int, key: String) {
            val v = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(7), 0, dp(7))
                isClickable = true
                setOnClickListener { showTab(id) }
                tag = icon
            }
            v.addView(IconView(this, icon, pal.sub, 22), lp(WRAP, WRAP))
            v.addView(label(this, T.s(key), 10.5f, pal.sub).apply { maxLines = 1 }, lp(WRAP, WRAP, t = dp(2)))
            navItems[id] = v
            n.addView(v, lp(0, WRAP, 1f))
        }
        item("files", Ic.FOLDER, "tab_files")
        item("editor", Ic.CODE, "tab_editor")
        item("terminal", Ic.TERMINAL, "tab_terminal")
        item("preview", Ic.GLOBE, "tab_preview")
        item("connections", Ic.BRANCH, "tab_git")
        return n
    }

    private fun buildPages() {
        tree = FileTreeView(this, projects).apply {
            onOpen = { openFile(it); showTab("editor") }
            onRenamed = { a, b -> docRenamed(a, b) }
            onDeleted = { docDeleted(it) }
            onChanged = { refreshWebNav() }
            onNewProject = { newProject() }
        }
        pages["files"] = tree

        // editor page
        editorPage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(pal.edBg) }
        val docScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; setBackgroundColor(pal.panel) }
        docBar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        docScroll.addView(docBar)
        editorPage.addView(docScroll, lp(MATCH, dp(38)))

        val info = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(pal.panel); setPadding(dp(10), 0, dp(6), dp(3)) }
        langChip = label(this, "", 12f, pal.accent, true).apply {
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = roundRect(this@MainActivity, Theme.alpha(pal.accent, 0x26), 10)
            isClickable = true
            setOnClickListener { pickLanguage() }
        }
        info.addView(langChip, lp(WRAP, WRAP))
        posView = mono(this, "", 11.5f, pal.sub).apply { setPadding(dp(10), 0, 0, 0) }
        info.addView(posView, lp(0, WRAP, 1f))
        splitBtn = iconBtn(this, Ic.SPLIT, pal.sub, 18, 6) { toggleSplit() }
        info.addView(splitBtn, lp(WRAP, WRAP))
        editorPage.addView(info, lp(MATCH, WRAP))

        val frame = FrameLayout(this)
        editor = CodeEditor(this).apply {
            onEdited = { docEdited() }
            onCursor = { posView.text = "Ln ${cursorLine()}, Col ${cursorCol()}" }
        }
        frame.addView(editor, FrameLayout.LayoutParams(MATCH, MATCH))
        emptyView = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(pal.edBg); setPadding(dp(30), 0, dp(30), 0) }
        emptyView.addView(label(this, T.s("no_file_open"), 18f, pal.text, true).apply { gravity = Gravity.CENTER })
        emptyView.addView(label(this, T.s("no_file_hint"), 13.5f, pal.sub).apply { gravity = Gravity.CENTER }, lp(MATCH, WRAP, t = dp(6)))
        frame.addView(emptyView, FrameLayout.LayoutParams(MATCH, MATCH))
        editorPage.addView(frame, lp(MATCH, 0, 1f))
        editorPage.addView(buildSymbolBar(), lp(MATCH, WRAP))
        splitHolder = FrameLayout(this).apply { visibility = View.GONE }
        editorPage.addView(splitHolder, lp(MATCH, 0, 1f))
        pages["editor"] = editorPage

        terminal = TerminalView(this, prefs)
        pages["terminal"] = terminal
        previewPage = FrameLayout(this)
        pages["preview"] = previewPage
        conn = ConnectionsView(this, this)
        pages["connections"] = conn
        settings = SettingsView(this, prefs, plugins, { recreateSafely() }, { pickPluginFile() }, { addExamplePlugin() }, { toast(it) }, { onPluginsOrPrefsChanged() })
        pages["settings"] = settings
        pages.values.forEach { content.addView(it, FrameLayout.LayoutParams(MATCH, MATCH)); it.visibility = View.GONE }
    }

    private fun buildSymbolBar(): View {
        val sv = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; setBackgroundColor(pal.panel) }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), dp(2), dp(4), dp(2)) }
        fun btn(v: View) { row.addView(v, lp(WRAP, WRAP, r = dp(4))) }
        fun sym(txt: String, ins: String? = null) = btn(label(this, txt, 15f, pal.text, true).apply {
            gravity = Gravity.CENTER
            minWidth = dp(34)
            setPadding(dp(8), dp(7), dp(8), dp(7))
            background = roundRect(this@MainActivity, pal.panel2, 8)
            isClickable = true
            setOnClickListener { editor.insertText(ins ?: if (txt == "⇥") editor.tabUnit else txt) }
        })
        btn(iconBtn(this, Ic.UNDO, pal.text, 18, 8) { editor.undo() })
        btn(iconBtn(this, Ic.REDO, pal.text, 18, 8) { editor.redo() })
        sym("⇥")
        for (s in listOf("{", "}", "(", ")", "[", "]", "<", ">", ";", ":", "\"", "'", "=", "/", "\\", "_", "-", "+", "*", "&", "|", "!", "$", "#", "%", "?", ",", ".")) sym(s)
        sv.addView(row)
        return sv
    }

    // ---- tabs ---------------------------------------------------------------------------------------
    override fun showTab(id: String) {
        if (id == "preview") {
            val entry = previewEntry()
            if (entry == null) { toast(T.s("preview_none")); return }
            if (prefs.splitPreview) { prefs.splitPreview = false; applySplit() }
            ensurePreview().let { p -> (p.parent as? ViewGroup)?.removeView(p); previewPage.addView(p, FrameLayout.LayoutParams(MATCH, MATCH)); p.open(entry) }
        }
        tab = id
        pages.forEach { (k, v) -> v.visibility = if (k == id) View.VISIBLE else View.GONE }
        navItems.forEach { (k, v) ->
            val on = k == id
            (v.getChildAt(0) as IconView).tint = if (on) pal.accent else pal.sub
            (v.getChildAt(0) as IconView).invalidate()
            (v.getChildAt(1) as TextView).setTextColor(if (on) pal.accent else pal.sub)
        }
        when (id) {
            "terminal" -> currentProject?.let { terminal.setWorkDir(projects.dir(it)) }
            "connections" -> conn.render()
            "files" -> tree.refresh()
            "editor" -> if (active >= 0) editor.requestFocus()
        }
        if (id != "editor") editor.hideKeyboard()
    }

    private fun ensurePreview(): PreviewView {
        preview?.let { return it }
        val p = PreviewView(this, this)
        preview = p
        return p
    }

    private fun previewEntry(): String? {
        if (adHocPreview && active >= 0 && docs.getOrNull(active)?.lang == "html") return docs[active].rel
        val p = currentProject ?: return null
        return projects.webEntry(p)
    }

    private fun refreshWebNav() {
        val p = currentProject
        val entry = p?.let { projects.webEntry(it) }
        val show = entry != null || adHocPreview
        navItems["preview"]?.visibility = if (show) View.VISIBLE else View.GONE
        splitBtn.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) {
            if (prefs.splitPreview) { prefs.splitPreview = false }
            applySplit()
            if (tab == "preview") showTab("files")
        } else if (prefs.splitPreview) applySplit()
    }

    private fun toggleSplit() {
        if (previewEntry() == null) { toast(T.s("preview_none")); return }
        prefs.splitPreview = !prefs.splitPreview
        applySplit()
    }

    private fun applySplit() {
        val on = prefs.splitPreview && previewEntry() != null
        splitBtn.set(Ic.SPLIT, if (on) pal.accent else pal.sub)
        if (on) {
            val p = ensurePreview()
            (p.parent as? ViewGroup)?.removeView(p)
            splitHolder.addView(p, FrameLayout.LayoutParams(MATCH, MATCH))
            splitHolder.visibility = View.VISIBLE
            p.open(previewEntry())
        } else {
            preview?.let { (it.parent as? ViewGroup)?.removeView(it) }
            splitHolder.visibility = View.GONE
        }
    }

    // ---- projects ------------------------------------------------------------------------------------
    private fun projectMenu() {
        val list = projects.list()
        val cur = currentProject
        val items = ArrayList<String>(list)
        items.add("＋ " + T.s("new_project"))
        items.add(T.s("import_files"))
        items.add(T.s("import_folder"))
        items.add(T.s("storage_location") + ": " + projects.location())
        if (cur != null) { items.add(T.s("rename_project")); items.add(T.s("delete_project")) }
        Dialogs.choose(this, T.s("projects"), items, list.indexOf(cur)) { i ->
            when {
                i < list.size -> openProject(list[i])
                i == list.size -> newProject()
                i == list.size + 1 -> pickImport(false)
                i == list.size + 2 -> pickImport(true)
                i == list.size + 3 -> storageInfo()
                items[i] == T.s("rename_project") -> Dialogs.prompt(this, T.s("rename_project"), T.s("project_name"), cur ?: "", T.s("rename")) { n ->
                    flushOpenFiles()
                    if (projects.rename(cur!!, n)) { prefs.currentProject = n; openProject(n) } else toast(T.s("bad_name"))
                }
                else -> Dialogs.confirm(this, T.s("delete_project"), T.f("delete_project_q", cur ?: ""), T.s("delete"), true) {
                    closeAllDocs()
                    projects.delete(cur!!)
                    prefs.currentProject = ""
                    val next = projects.list().firstOrNull()
                    if (next != null) openProject(next) else { tree.setProject(null); titleView.text = "Anvil"; refreshWebNav(); showTab("files") }
                }
            }
        }
    }

    private fun newProject() {
        Dialogs.prompt(this, T.s("new_project"), T.s("project_name"), "", T.s("create")) { name ->
            if (!projects.validName(name) || projects.dir(name).exists()) { toast(T.s(if (projects.validName(name)) "exists" else "bad_name")); return@prompt }
            Dialogs.choose(this, T.s("choose_template"), listOf(T.s("template_web"), T.s("template_empty"))) { t ->
                val d = projects.create(name) ?: return@choose
                if (t == 0) {
                    File(d, "index.html").writeText(ExtraStrings.INDEX_HTML)
                    File(d, "style.css").writeText(ExtraStrings.STYLE_CSS)
                    File(d, "script.js").writeText(ExtraStrings.SCRIPT_JS)
                    prefs.setOpenFiles(name, listOf("index.html"))
                    prefs.setActiveFile(name, "index.html")
                }
                openProject(name)
                showTab(if (t == 0) "editor" else "files")
            }
        }
    }

    override fun openProject(name: String) {
        flushOpenFiles()
        closeAllDocs(save = false)
        prefs.currentProject = name
        adHocPreview = false
        titleView.text = name
        tree.setProject(name)
        for (rel in prefs.openFiles(name)) if (File(projects.dir(name), rel).isFile) docs.add(Doc(rel).also { it.lang = langFor(it.rel) })
        val act = docs.indexOfFirst { it.rel == prefs.activeFile(name) }
        if (docs.isNotEmpty()) switchTo(if (act >= 0) act else 0) else showEmpty()
        renderDocTabs()
        terminal.setWorkDir(projects.dir(name))
        refreshWebNav()
        applySplit()
        conn.render()
    }

    private fun closeAllDocs(save: Boolean = true) {
        if (save) flushOpenFiles()
        docs.clear()
        active = -1
        showEmpty()
    }

    // ---- documents ----------------------------------------------------------------------------------
    private fun langFor(rel: String): String {
        val p = currentProject
        val o = if (p != null) prefs.langOverride(p, rel) else ""
        return if (o.isNotEmpty()) o else Native.detectLanguage(rel)
    }

    private fun langName(id: String): String =
        Native.languages().lines().map { it.split('\t') }.firstOrNull { it[0] == id }?.getOrNull(1) ?: id

    fun openFile(rel: String) {
        val p = currentProject ?: return
        val i = docs.indexOfFirst { it.rel == rel }
        if (i >= 0) { switchTo(i); return }
        val f = File(projects.dir(p), rel)
        if (!f.isFile) return
        if (f.length() > Projects.MAX_EDIT_BYTES) { toast(T.s("file_too_big")); return }
        if (Projects.looksBinary(f)) { toast(T.s("binary_file")); return }
        val d = Doc(rel).also { it.lang = langFor(rel) }
        docs.add(d)
        switchTo(docs.size - 1)
        saveOpenList()
    }

    private fun captureCurrent() {
        val d = docs.getOrNull(active) ?: return
        d.text = editor.currentText()
        d.sel = editor.selectionStart
    }

    private fun switchTo(i: Int) {
        captureCurrent()
        active = i
        val d = docs[i]
        val p = currentProject ?: return
        val text = d.text ?: try { File(projects.dir(p), d.rel).readText() } catch (e: Exception) { "" }
        d.text = text
        emptyView.visibility = View.GONE
        editor.visibility = View.VISIBLE
        editor.load(text, d.lang, d.hist)
        editor.setSelection(d.sel.coerceIn(0, text.length))
        langChip.text = langName(d.lang)
        prefs.setActiveFile(p, d.rel)
        renderDocTabs()
        if (previewEntry() != null || d.lang == "html") refreshWebNav()
    }

    private fun showEmpty() {
        editor.visibility = View.GONE
        emptyView.visibility = View.VISIBLE
        langChip.text = ""
        posView.text = ""
        renderDocTabs()
    }

    private fun renderDocTabs() {
        docBar.removeAllViews()
        docs.forEachIndexed { i, d ->
            val on = i == active
            val chip = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), 0, dp(4), 0)
                setBackgroundColor(if (on) pal.edBg else Color.TRANSPARENT)
                isClickable = true
                setOnClickListener { switchTo(i) }
            }
            chip.addView(label(this, d.rel.substringAfterLast('/') + if (d.dirty) " •" else "", 13f, if (on) pal.text else pal.sub, on))
            chip.addView(iconBtn(this, Ic.CLOSE, pal.sub, 14, 8) { closeDoc(i) }, lp(WRAP, WRAP))
            docBar.addView(chip, lp(WRAP, MATCH))
        }
    }

    private fun closeDoc(i: Int) {
        if (i == active) captureCurrent()
        writeDoc(docs[i])
        docs.removeAt(i)
        active = -1
        saveOpenList()
        if (docs.isEmpty()) showEmpty() else switchTo(minOf(i, docs.size - 1))
    }

    private fun saveOpenList() {
        val p = currentProject ?: return
        prefs.setOpenFiles(p, docs.map { it.rel })
    }

    private fun docEdited() {
        val d = docs.getOrNull(active) ?: return
        if (!d.dirty) { d.dirty = true; renderDocTabs() }
        main.removeCallbacks(saveRun)
        if (prefs.autosave) main.postDelayed(saveRun, 700)
    }

    private fun writeDoc(d: Doc) {
        val p = currentProject ?: return
        val t = d.text ?: return
        if (!d.dirty) return
        try {
            File(projects.dir(p), d.rel).apply { parentFile?.mkdirs() }.writeText(t)
            d.dirty = false
        } catch (e: Exception) { toast(e.message ?: "save failed") }
    }

    override fun flushOpenFiles() {
        if (!::editor.isInitialized) return
        captureCurrent()
        var changed = false
        docs.forEach { if (it.dirty) { writeDoc(it); changed = true } }
        if (changed) renderDocTabs()
    }

    private fun saveAndRefresh() {
        flushOpenFiles()
        val p = preview
        if (p != null && (prefs.splitPreview || tab == "preview")) p.reload()
    }

    private fun docRenamed(old: String, new: String) {
        flushOpenFiles()
        val p = currentProject ?: return
        for (d in docs) {
            if (d.rel == old) { d.rel = new; d.lang = langFor(new) }
            else if (d.rel.startsWith("$old/")) d.rel = new + d.rel.removePrefix(old)
        }
        if (active >= 0) langChip.text = langName(docs[active].lang)
        saveOpenList()
        if (active >= 0) prefs.setActiveFile(p, docs[active].rel)
        renderDocTabs()
    }

    private fun docDeleted(rel: String) {
        val gone = docs.filter { it.rel == rel || it.rel.startsWith("$rel/") }
        if (gone.isEmpty()) return
        val activeDoc = docs.getOrNull(active)
        docs.removeAll(gone.toSet())
        active = -1
        saveOpenList()
        if (docs.isEmpty()) showEmpty() else switchTo(docs.indexOf(activeDoc).takeIf { it >= 0 } ?: 0)
    }

    override fun onProjectFilesChanged() {
        val p = currentProject ?: return
        tree.refresh()
        val keepRel = docs.getOrNull(active)?.rel
        docs.removeAll { !File(projects.dir(p), it.rel).isFile }
        docs.forEach { it.text = null; it.dirty = false; it.lang = langFor(it.rel) }
        active = -1
        saveOpenList()
        if (docs.isEmpty()) showEmpty() else switchTo(docs.indexOfFirst { it.rel == keepRel }.takeIf { it >= 0 } ?: 0)
        refreshWebNav()
        preview?.reload()
    }

    // ---- actions ------------------------------------------------------------------------------------------
    private fun formatCurrent() {
        val d = docs.getOrNull(active)
        if (d == null) { toast(T.s("no_file_open")); return }
        val src = editor.currentText()
        val res = Native.format(d.lang, src, prefs.tabWidth, prefs.useTabs)
        if (res.isEmpty()) return
        if (res[0] == '0') {
            val out = res.substring(1)
            if (out == src) toast(T.s("no_changes")) else { editor.replaceAllText(out); toast(T.s("formatted")) }
        } else toast(T.s("format_failed") + ": " + res.substring(1))
    }

    private fun runCurrent() {
        val d = docs.getOrNull(active)
        val p = currentProject
        if (d == null || p == null) { toast(T.s("no_file_open")); return }
        flushOpenFiles()
        when (d.lang) {
            "html" -> { adHocPreview = projects.webEntry(p) == null; refreshWebNav(); previewOpen(d.rel) }
            "php" -> {
                if (projects.webEntry(p) == d.rel) { previewOpen(d.rel) } else runShell(d, p)
            }
            "javascript" -> {
                terminal.print("$ run ${d.rel}\n", pal.accent)
                js.run(editor.currentText())
                showTab("terminal")
            }
            else -> runShell(d, p)
        }
    }

    private fun previewOpen(rel: String) {
        if (prefs.splitPreview) { applySplit(); preview?.open(rel); showTab("editor") }
        else {
            val pv = ensurePreview()
            (pv.parent as? ViewGroup)?.removeView(pv)
            previewPage.addView(pv, FrameLayout.LayoutParams(MATCH, MATCH))
            pv.open(rel)
            tab = "preview"
            showTabNoOpen("preview")
        }
    }

    private fun showTabNoOpen(id: String) {
        pages.forEach { (k, v) -> v.visibility = if (k == id) View.VISIBLE else View.GONE }
        navItems.forEach { (k, v) ->
            val on = k == id
            (v.getChildAt(0) as IconView).tint = if (on) pal.accent else pal.sub
            (v.getChildAt(0) as IconView).invalidate()
            (v.getChildAt(1) as TextView).setTextColor(if (on) pal.accent else pal.sub)
        }
    }

    private fun runShell(d: Doc, p: String) {
        val tpl = Native.runTemplate(d.lang)
        if (tpl.isEmpty()) { toast(T.s("no_run")); return }
        terminal.setWorkDir(projects.dir(p))
        terminal.runCommand(tpl.replace("{file}", "'" + d.rel.replace("'", "'\\''") + "'"))
        showTab("terminal")
    }

    private fun pickLanguage() {
        val d = docs.getOrNull(active) ?: return
        val l = Native.languages().lines().map { it.split('\t') }.filter { it.size >= 2 }
        Dialogs.choose(this, T.s("pick_language"), l.map { it[1] }, l.indexOfFirst { it[0] == d.lang }) { i ->
            val p = currentProject ?: return@choose
            d.lang = l[i][0]
            prefs.setLangOverride(p, d.rel, if (d.lang == Native.detectLanguage(d.rel)) "" else d.lang)
            editor.lang = d.lang
            langChip.text = l[i][1]
        }
    }

    private fun moreMenu() {
        val d = docs.getOrNull(active)
        val items = ArrayList<Pair<String, () -> Unit>>()
        if (d != null && editor.conflictCount() > 0) {
            items.add(T.s("next_conflict") to { editor.nextConflict() })
            items.add(T.s("keep_mine_block") to { editor.resolveConflict(0) })
            items.add(T.s("keep_theirs_block") to { editor.resolveConflict(1) })
            items.add(T.s("keep_both_block") to { editor.resolveConflict(2) })
        }
        items.add(T.s("find") to { findDialog() })
        items.add(T.s("comment") to { if (!editor.toggleComment(Native.commentToken(d!!.lang))) toast(T.s("no_comment")) })
        items.add(T.s("indent") to { editor.indentSelection(false) })
        items.add(T.s("outdent") to { editor.indentSelection(true) })
        items.add(T.s("goto_line") to { Dialogs.prompt(this, T.s("goto_line"), T.s("line_hint"), "", T.s("ok")) { editor.gotoLine(it.toIntOrNull() ?: 1) } })
        items.add(T.s("undo") to { editor.undo() })
        items.add(T.s("redo") to { editor.redo() })
        items.add(T.s("save") to { flushOpenFiles(); toast(T.s("saved")) })
        items.add(T.s("split") to { toggleSplit(); showTab("editor") })
        Dialogs.choose(this, T.s("more"), items.map { it.first }) { i ->
            val label = items[i].first
            if (d == null && label != T.s("split")) { toast(T.s("no_file_open")); return@choose }
            items[i].second()
        }
    }

    override fun openInEditor(rel: String) {
        openFile(rel)
        showTab("editor")
    }

    private fun findDialog() {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val q = field(this, T.s("find_hint"))
        val r = field(this, T.s("replace_hint"))
        col.addView(q, lp(MATCH, WRAP))
        col.addView(r, lp(MATCH, WRAP, t = dp(8)))
        val sel = editor.text.substring(minOf(editor.selectionStart, editor.selectionEnd).coerceAtLeast(0), maxOf(editor.selectionStart, editor.selectionEnd).coerceAtLeast(0))
        if (sel.isNotEmpty() && !sel.contains('\n')) q.setText(sel)
        Dialogs.custom(this, T.s("find"), col,
            T.s("replace_all") to { _: android.app.Dialog ->
                val n = editor.replaceAll(q.text.toString(), r.text.toString())
                toast(if (n == 0) T.s("not_found") else T.f("replaced", n))
            },
            T.s("find_next") to { _: android.app.Dialog -> if (!editor.find(q.text.toString())) toast(T.s("not_found")) })
    }

    // ---- plugins / prefs ---------------------------------------------------------------------------------------
    private fun applyEditorPrefs() {
        editor.tabUnit = if (prefs.useTabs) "\t" else " ".repeat(prefs.tabWidth)
        editor.applyFontSize(prefs.fontSize)
        editor.setWrap(prefs.wordWrap)
    }

    /** Settings changed or plugins were added/removed: re-detect languages and re-colour. */
    private fun onPluginsOrPrefsChanged() {
        applyEditorPrefs()
        docs.forEach { it.lang = langFor(it.rel) }
        docs.getOrNull(active)?.let { editor.lang = it.lang; langChip.text = langName(it.lang) }
    }

    // ---- storage + import ----------------------------------------------------------------------------
    private var importFolder = false

    private fun askStorage() {
        if (Build.VERSION.SDK_INT < 30 || projects.canUseShared() || prefs.storageAsked) return
        prefs.storageAsked = true
        Dialogs.confirm(this, T.s("storage_location"), T.s("storage_ask"), T.s("allow")) { openStorageSettings() }
    }

    private fun storageInfo() {
        if (projects.usingShared()) { Dialogs.message(this, T.s("storage_location"), T.f("storage_in", projects.location())); return }
        if (Build.VERSION.SDK_INT < 30) { Dialogs.message(this, T.s("storage_location"), T.s("storage_old")); return }
        Dialogs.confirm(this, T.s("storage_location"), T.s("storage_ask"), T.s("allow")) { openStorageSettings() }
    }

    private fun openStorageSettings() {
        try {
            startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, android.net.Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            try { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } catch (e2: Exception) { toast(T.s("storage_old")) }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::projects.isInitialized && ::tree.isInitialized && projects.refreshRoot()) {
            flushOpenFiles()
            val cur = prefs.currentProject
            val next = if (cur.isNotEmpty() && projects.dir(cur).isDirectory) cur else projects.list().firstOrNull()
            if (next != null) openProject(next) else { closeAllDocs(save = false); tree.setProject(null); titleView.text = "Anvil"; showTab("files") }
            toast(T.f("storage_in", projects.location()))
        }
    }

    private fun pickImport(folder: Boolean) {
        importFolder = folder
        val i = if (folder) Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        else Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"; putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true) }
        @Suppress("DEPRECATION")
        startActivityForResult(i, if (folder) REQ_IMPORT_FOLDER else REQ_IMPORT_FILES)
    }

    private fun runImport(work: () -> Importer.Stats, after: () -> Unit) {
        toast(T.s("importing"))
        Thread {
            val st = try { work() } catch (e: Exception) { null }
            Handler(Looper.getMainLooper()).post {
                after()
                toast(if (st == null) T.s("import_failed") else T.f("imported_n", st.files, st.skipped))
            }
        }.start()
    }

    private fun importFilesInto(uris: List<android.net.Uri>) {
        val p = currentProject
        if (p == null) { toast(T.s("git_need_project")); return }
        runImport({ Importer.files(this, uris, projects.dir(p)) }) { tree.refresh() }
    }

    private fun importTree(uri: android.net.Uri) {
        try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) { }
        val folder = Importer.treeName(this, uri)
        val p = currentProject
        val asNew = {
            val name = projects.uniqueName(folder)
            runImport({ Importer.tree(this, uri, projects.dir(name)) }) { openProject(name); showTab("files") }
        }
        if (p == null) { asNew(); return }
        Dialogs.choose(this, T.f("import_where", folder), listOf(T.s("import_new_project"), T.f("import_into", p))) { i ->
            if (i == 0) asNew()
            else {
                var sub = java.io.File(projects.dir(p), folder.replace(Regex("[/\\\\]"), "_").ifBlank { "Imported" })
                var n = 2
                while (sub.exists()) { sub = java.io.File(projects.dir(p), "$folder ($n)"); n++ }
                val target = sub
                runImport({ Importer.tree(this, uri, target) }) { tree.refresh() }
            }
        }
    }

    private fun pickPluginFile() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*" }
        @Suppress("DEPRECATION")
        startActivityForResult(i, REQ_PLUGIN)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(req, res, data)
        if (res != RESULT_OK) return
        if (req == REQ_IMPORT_FILES) {
            val list = ArrayList<android.net.Uri>()
            data?.clipData?.let { c -> for (k in 0 until c.itemCount) list.add(c.getItemAt(k).uri) }
            if (list.isEmpty()) data?.data?.let { list.add(it) }
            if (list.isNotEmpty()) importFilesInto(list)
            return
        }
        if (req == REQ_IMPORT_FOLDER) { data?.data?.let { importTree(it) }; return }
        if (req != REQ_PLUGIN) return
        val uri = data?.data ?: return
        try {
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return
            if (bytes.size > 1_000_000) { toast(T.f("plugin_bad", "larger than 1 MB")); return }
            val err = plugins.install(String(bytes, Charsets.UTF_8), uri.lastPathSegment?.substringAfterLast('/') ?: "plugin")
            if (err.isEmpty()) { toast(T.s("plugin_installed")); onPluginsOrPrefsChanged(); settings.render() } else toast(T.f("plugin_bad", err))
        } catch (e: Exception) { toast(T.f("plugin_bad", e.message ?: "")) }
    }

    private fun addExamplePlugin() {
        val p = currentProject
        if (p == null) { toast(T.s("git_need_project")); return }
        File(projects.dir(p), Plugins.EXAMPLE_NAME).writeText(Plugins.EXAMPLE)
        tree.refresh()
        toast(T.s("plugin_template_done"))
    }

    private fun recreateSafely() { flushOpenFiles(); recreate() }

    // ---- IdeHost / lifecycle -----------------------------------------------------------------------------------
    override fun toast(msg: String) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
    override fun terminalPrint(line: String) { if (::terminal.isInitialized) terminal.print(line + "\n", pal.sub) }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            tab == "settings" -> showTab(prevTab)
            tab != "files" -> showTab("files")
            else -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    override fun onPause() { super.onPause(); flushOpenFiles() }

    override fun onDestroy() {
        super.onDestroy()
        if (::terminal.isInitialized) terminal.destroy()
        preview?.destroy()
        if (::js.isInitialized) js.finish()
    }

    companion object { const val REQ_PLUGIN = 11; const val REQ_IMPORT_FILES = 12; const val REQ_IMPORT_FOLDER = 13 }
}
