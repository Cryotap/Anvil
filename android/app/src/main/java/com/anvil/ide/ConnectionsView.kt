package com.anvil.ide

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

/** The Connections tab: GitHub account, link the open project to a repository, import, push, clone. */
class ConnectionsView(ctx: Context, private val host: IdeHost) : ScrollView(ctx) {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(ctx.dp(14), ctx.dp(10), ctx.dp(14), ctx.dp(30)) }
    private val status = label(ctx, "", 13f, pal.sub).apply { setTextIsSelectable(true) }
    private var busy = false

    init {
        isVerticalScrollBarEnabled = false
        addView(col)
        render()
    }

    fun render() {
        val ctx = context
        col.removeAllViews()
        val prefs = host.prefs
        val token = prefs.githubToken

        // account
        val acc = card(ctx)
        acc.addView(label(ctx, T.s("git_account"), 16f, pal.text, true))
        if (token.isEmpty()) {
            val f = field(ctx, T.s("git_token_hint"), password = true, mono = true)
            acc.addView(label(ctx, T.s("git_token_help"), 12.5f, pal.sub), lp(MATCH, WRAP, t = ctx.dp(6), b = ctx.dp(8)))
            acc.addView(f, lp(MATCH, WRAP))
            acc.addView(pill(ctx, T.s("git_verify")) { verify(f.text.toString().trim()) }, lp(WRAP, WRAP, t = ctx.dp(10)))
        } else {
            acc.addView(label(ctx, T.f("git_signed_in", prefs.githubUser.ifEmpty { "GitHub" }), 14f, pal.good), lp(MATCH, WRAP, t = ctx.dp(6), b = ctx.dp(8)))
            acc.addView(pill(ctx, T.s("git_signout"), false) { prefs.githubToken = ""; prefs.githubUser = ""; render() }, lp(WRAP, WRAP))
        }
        col.addView(acc, lp(MATCH, WRAP, b = ctx.dp(12)))

        // project link
        val proj = host.currentProject
        val pc = card(ctx)
        pc.addView(label(ctx, proj ?: T.s("no_project"), 16f, pal.text, true))
        val link = proj?.let { GitLink.load(host.projects.meta(it)) }
        if (proj == null) {
            pc.addView(label(ctx, T.s("git_need_project"), 13f, pal.sub), lp(MATCH, WRAP, t = ctx.dp(6)))
        } else if (link == null) {
            pc.addView(label(ctx, T.s("git_not_linked"), 13f, pal.sub), lp(MATCH, WRAP, t = ctx.dp(6), b = ctx.dp(8)))
            val repo = field(ctx, T.s("git_repo_hint"), mono = true)
            val branch = field(ctx, T.s("git_branch") + " (main)", mono = true)
            pc.addView(repo, lp(MATCH, WRAP))
            pc.addView(branch, lp(MATCH, WRAP, t = ctx.dp(8)))
            val row = LinearLayout(ctx)
            row.addView(pill(ctx, T.s("git_pick_repo"), false) { pickRepo { repo.setText(it) } }, lp(WRAP, WRAP, r = ctx.dp(8)))
            row.addView(pill(ctx, T.s("git_link")) {
                val p = GitLink.parse(repo.text.toString())
                if (p == null) host.toast(T.s("git_repo_hint")) else {
                    GitLink(p.first, p.second, branch.text.toString().trim(), emptyMap(), "").save(host.projects.meta(proj))
                    render()
                }
            }, lp(WRAP, WRAP))
            pc.addView(row, lp(WRAP, WRAP, t = ctx.dp(10)))
        } else {
            pc.addView(label(ctx, T.f("git_linked_to", link.full, link.branch.ifEmpty { "default" }), 13.5f, pal.accent), lp(MATCH, WRAP, t = ctx.dp(6), b = ctx.dp(8)))
            val msg = field(ctx, T.s("git_message")).apply { setText(T.s("git_default_msg")) }
            pc.addView(msg, lp(MATCH, WRAP))
            val r1 = LinearLayout(ctx)
            r1.addView(pill(ctx, T.s("git_import"), false) { run { gh, sync -> sync.pull(proj, link) { p -> post(p) } } }, lp(WRAP, WRAP, r = ctx.dp(8)))
            r1.addView(pill(ctx, T.s("git_push")) { run { gh, sync -> sync.push(proj, link, msg.text.toString().ifBlank { T.s("git_default_msg") }) { p -> post(p) } } }, lp(WRAP, WRAP))
            pc.addView(r1, lp(WRAP, WRAP, t = ctx.dp(10)))
            val r2 = LinearLayout(ctx)
            r2.addView(pill(ctx, T.s("git_status"), false) { run { gh, sync -> GitSync.Result(sync.status(proj, link)) } }, lp(WRAP, WRAP, r = ctx.dp(8)))
            r2.addView(pill(ctx, T.s("git_unlink"), false) { host.projects.meta(proj).delete(); status.text = ""; render() }, lp(WRAP, WRAP))
            pc.addView(r2, lp(WRAP, WRAP, t = ctx.dp(8)))
        }
        col.addView(pc, lp(MATCH, WRAP, b = ctx.dp(12)))

        // clone
        val cc = card(ctx)
        cc.addView(label(ctx, T.s("git_clone"), 15f, pal.text, true))
        val cf = field(ctx, T.s("git_repo_hint"), mono = true)
        cc.addView(cf, lp(MATCH, WRAP, t = ctx.dp(8)))
        val cr = LinearLayout(ctx)
        cr.addView(pill(ctx, T.s("git_pick_repo"), false) { pickRepo { cf.setText(it) } }, lp(WRAP, WRAP, r = ctx.dp(8)))
        cr.addView(pill(ctx, T.s("git_clone")) { clone(cf.text.toString()) }, lp(WRAP, WRAP))
        cc.addView(cr, lp(WRAP, WRAP, t = ctx.dp(10)))
        col.addView(cc, lp(MATCH, WRAP, b = ctx.dp(12)))

        col.addView(status, lp(MATCH, WRAP, t = ctx.dp(4)))
    }

    private fun post(s: String) = main.post { status.text = s }

    private fun requireToken(): GitHub? {
        val t = host.prefs.githubToken
        if (t.isEmpty()) { host.toast(T.s("git_no_token")); return null }
        return GitHub(t)
    }

    private fun verify(token: String) {
        if (token.isEmpty() || busy) return
        busy = true
        status.text = T.s("git_working")
        io.execute {
            try {
                val login = GitHub(token).user()
                main.post { host.prefs.githubToken = token; host.prefs.githubUser = login; busy = false; status.text = ""; render() }
            } catch (e: Exception) {
                main.post { busy = false; status.text = T.f("git_error", e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    private fun pickRepo(onPick: (String) -> Unit) {
        val gh = requireToken() ?: return
        status.text = T.s("git_working")
        io.execute {
            try {
                val l = gh.repos()
                main.post { status.text = ""; Dialogs.choose(context, T.s("git_pick_repo"), l) { onPick(l[it]) } }
            } catch (e: Exception) { main.post { status.text = T.f("git_error", e.message ?: "") } }
        }
    }

    /** Runs a sync action off the main thread, then shows the result (and refreshes files if something changed). */
    private fun run(action: (GitHub, GitSync) -> GitSync.Result) {
        val gh = requireToken() ?: return
        if (busy) return
        busy = true
        host.flushOpenFiles()
        status.text = T.s("git_working")
        io.execute {
            try {
                val r = action(gh, GitSync(gh, host.projects))
                main.post {
                    busy = false
                    status.text = r.message + if (r.conflicts.isNotEmpty() && !r.message.contains(r.conflicts.first())) "\n" + T.f("git_conflicts", r.conflicts.joinToString("\n")) else ""
                    if (r.changed > 0) host.onProjectFilesChanged()
                    render()
                }
            } catch (e: Exception) {
                main.post { busy = false; status.text = T.f("git_error", e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    private fun clone(text: String) {
        val p = GitLink.parse(text)
        if (p == null) { host.toast(T.s("git_repo_hint")); return }
        val gh = requireToken() ?: return
        if (busy) return
        var name = p.second
        var n = 2
        while (host.projects.dir(name).exists()) { name = "${p.second}-$n"; n++ }
        val dir = host.projects.create(name)
        if (dir == null) { host.toast(T.s("bad_name")); return }
        busy = true
        status.text = T.s("git_working")
        io.execute {
            try {
                val link = GitLink(p.first, p.second, "", emptyMap(), "")
                val r = GitSync(gh, host.projects).pull(name, link) { s -> post(s) }
                main.post { busy = false; status.text = r.message; host.openProject(name); render() }
            } catch (e: Exception) {
                host.projects.delete(name)
                main.post { busy = false; status.text = T.f("git_error", e.message ?: e.javaClass.simpleName) }
            }
        }
    }
}
