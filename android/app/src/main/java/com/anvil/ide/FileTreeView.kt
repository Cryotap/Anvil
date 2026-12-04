package com.anvil.ide

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/** The Files tab: a tree of the open project with long-press actions. */
class FileTreeView(ctx: Context, private val projects: Projects) : LinearLayout(ctx) {
    var onOpen: ((String) -> Unit)? = null
    var onRenamed: ((String, String) -> Unit)? = null
    var onDeleted: ((String) -> Unit)? = null
    var onChanged: (() -> Unit)? = null
    var onNewProject: (() -> Unit)? = null

    private val list = LinearLayout(ctx).apply { orientation = VERTICAL }
    private val header = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
    private val title = label(ctx, "", 16f, pal.text, true)
    private val expanded = HashSet<String>()
    private var project: String? = null

    init {
        orientation = VERTICAL
        header.setPadding(ctx.dp(14), ctx.dp(8), ctx.dp(6), ctx.dp(4))
        header.addView(title, lp(0, WRAP, 1f))
        header.addView(iconBtn(ctx, Ic.FILE, pal.sub) { newEntry("", false) }, lp(WRAP, WRAP))
        header.addView(iconBtn(ctx, Ic.FOLDER, pal.sub) { newEntry("", true) }, lp(WRAP, WRAP))
        header.addView(iconBtn(ctx, Ic.REFRESH, pal.sub) { refresh() }, lp(WRAP, WRAP))
        addView(header, lp(MATCH, WRAP))
        val sv = ScrollView(ctx).apply { addView(list); isVerticalScrollBarEnabled = false }
        addView(sv, lp(MATCH, 0, 1f))
    }

    fun setProject(name: String?) {
        project = name
        expanded.clear()
        refresh()
    }

    fun refresh() {
        val ctx = context
        list.removeAllViews()
        val p = project
        title.text = p ?: T.s("no_project")
        header.visibility = if (p == null) GONE else VISIBLE
        if (p == null) {
            val box = LinearLayout(ctx).apply { orientation = VERTICAL; gravity = Gravity.CENTER; setPadding(ctx.dp(24), ctx.dp(60), ctx.dp(24), 0) }
            box.addView(label(ctx, T.s("no_project"), 18f, pal.text, true).apply { gravity = Gravity.CENTER }, lp(MATCH, WRAP))
            box.addView(label(ctx, T.s("no_project_hint"), 14f, pal.sub).apply { gravity = Gravity.CENTER }, lp(MATCH, WRAP, t = ctx.dp(6), b = ctx.dp(18)))
            box.addView(pill(ctx, T.s("new_project")) { onNewProject?.invoke() }, lp(WRAP, WRAP))
            list.addView(box, lp(MATCH, WRAP))
            return
        }
        addDir(File(projects.dir(p), ""), "", 0)
        if (list.childCount == 0) {
            list.addView(label(ctx, T.s("no_file_hint"), 13f, pal.sub).apply { setPadding(ctx.dp(16), ctx.dp(16), ctx.dp(16), 0) })
        }
    }

    private fun addDir(dir: File, rel: String, depth: Int) {
        val kids = (dir.listFiles() ?: return).filter { !Native.isIgnored(if (rel.isEmpty()) it.name else "$rel/${it.name}") || it.name == ".gitignore" }
            .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        for (f in kids) {
            val r = if (rel.isEmpty()) f.name else "$rel/${f.name}"
            addRow(f, r, depth)
            if (f.isDirectory && r in expanded) addDir(f, r, depth + 1)
        }
    }

    private fun addRow(f: File, rel: String, depth: Int) {
        val ctx = context
        val isDir = f.isDirectory
        val row = LinearLayout(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(10 + depth * 16), ctx.dp(9), ctx.dp(10), ctx.dp(9))
            isClickable = true
            setOnClickListener { if (isDir) { if (!expanded.add(rel)) expanded.remove(rel); refresh() } else onOpen?.invoke(rel) }
            setOnLongClickListener { actions(rel, isDir); true }
        }
        val icon = if (isDir) (if (rel in expanded) Ic.FOLDER_OPEN else Ic.FOLDER) else Ic.FILE
        row.addView(IconView(ctx, icon, if (isDir) pal.accent else pal.sub, 18), lp(WRAP, WRAP, r = ctx.dp(10)))
        row.addView(label(ctx, f.name, 14.5f, pal.text), lp(0, WRAP, 1f))
        if (!isDir) {
            val n = f.length()
            row.addView(label(ctx, if (n < 1024) "$n B" else "${n / 1024} KB", 11f, pal.sub))
        }
        list.addView(row, lp(MATCH, WRAP))
    }

    private fun actions(rel: String, isDir: Boolean) {
        val items = ArrayList<String>()
        if (isDir) { items.add(T.s("new_file")); items.add(T.s("new_folder")) }
        items.add(T.s("rename")); items.add(T.s("delete"))
        Dialogs.choose(context, rel, items) { i ->
            when (items[i]) {
                T.s("new_file") -> newEntry(rel, false)
                T.s("new_folder") -> newEntry(rel, true)
                T.s("rename") -> rename(rel)
                T.s("delete") -> Dialogs.confirm(context, T.s("delete"), T.f("delete_q", rel), T.s("delete"), true) { delete(rel) }
            }
        }
    }

    private fun resolve(rel: String): File? {
        val p = project ?: return null
        val clean = Native.safePath(rel)
        if (clean.isEmpty()) return null
        val base = projects.dir(p)
        val f = File(base, clean)
        return if (f.canonicalPath.startsWith(base.canonicalPath + File.separator)) f else null
    }

    private fun newEntry(parentRel: String, folder: Boolean) {
        Dialogs.prompt(context, T.s(if (folder) "new_folder" else "new_file"), T.s(if (folder) "folder_name" else "file_name"), "", T.s("create")) { name ->
            val rel = if (parentRel.isEmpty()) name else "$parentRel/$name"
            val f = resolve(rel)
            if (f == null || name.endsWith("/")) { onChanged?.let { }; android.widget.Toast.makeText(context, T.s("bad_name"), android.widget.Toast.LENGTH_SHORT).show(); return@prompt }
            if (f.exists()) { android.widget.Toast.makeText(context, T.s("exists"), android.widget.Toast.LENGTH_SHORT).show(); return@prompt }
            try {
                if (folder) f.mkdirs() else { f.parentFile?.mkdirs(); f.createNewFile() }
            } catch (e: Exception) { android.widget.Toast.makeText(context, e.message ?: "", android.widget.Toast.LENGTH_SHORT).show(); return@prompt }
            if (parentRel.isNotEmpty()) expanded.add(parentRel)
            Native.safePath(rel).split('/').dropLast(if (folder) 0 else 1).fold("") { acc, s -> (if (acc.isEmpty()) s else "$acc/$s").also { expanded.add(it) } }
            refresh()
            onChanged?.invoke()
            if (!folder) onOpen?.invoke(Native.safePath(rel))
        }
    }

    private fun rename(rel: String) {
        val old = resolve(rel) ?: return
        val parent = rel.substringBeforeLast('/', "")
        Dialogs.prompt(context, T.s("rename"), T.s("file_name"), old.name, T.s("rename")) { name ->
            val newRel = if (parent.isEmpty()) name else "$parent/$name"
            val nf = resolve(newRel)
            if (nf == null) { android.widget.Toast.makeText(context, T.s("bad_name"), android.widget.Toast.LENGTH_SHORT).show(); return@prompt }
            if (nf.exists()) { android.widget.Toast.makeText(context, T.s("exists"), android.widget.Toast.LENGTH_SHORT).show(); return@prompt }
            if (old.renameTo(nf)) {
                if (rel in expanded) { expanded.remove(rel); expanded.add(Native.safePath(newRel)) }
                onRenamed?.invoke(rel, Native.safePath(newRel))
                refresh()
                onChanged?.invoke()
            }
        }
    }

    private fun delete(rel: String) {
        val f = resolve(rel) ?: return
        f.deleteRecursively()
        expanded.remove(rel)
        onDeleted?.invoke(rel)
        refresh()
        onChanged?.invoke()
    }
}
