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
            val cid = BuildConfig.GH_CLIENT_ID.ifEmpty { prefs.oauthClientId }
            if (cid.isEmpty()) {
                acc.addView(label(ctx, T.s("git_client_help"), 12.5f, pal.sub), lp(MATCH, WRAP, t = ctx.dp(6), b = ctx.dp(8)))
                val cf = field(ctx, T.s("git_client_id"), mono = true)
                acc.addView(cf, lp(MATCH, WRAP))
                acc.addView(pill(ctx, T.s("save")) { prefs.oauthClientId = cf.text.toString(); render() }, lp(WRAP, WRAP, t = ctx.dp(10)))
            } else {
                acc.addView(pill(ctx, T.s("git_connect")) { connectOAuth(cid) }, lp(WRAP, WRAP, t = ctx.dp(10)))
                if (BuildConfig.GH_CLIENT_ID.isEmpty()) {
                    acc.addView(label(ctx, T.s("git_client_id") + ": " + cid, 11.5f, pal.sub).apply {
                        isClickable = true
                        setOnClickListener { prefs.oauthClientId = ""; render() }
                    }, lp(MATCH, WRAP, t = ctx.dp(6)))
                }
            }
            val f = field(ctx, T.s("git_token_hint"), password = true, mono = true)
            acc.addView(label(ctx, T.s("git_token_instead"), 12.5f, pal.sub), lp(MATCH, WRAP, t = ctx.dp(14), b = ctx.dp(6)))
            acc.addView(f, lp(MATCH, WRAP))
            acc.addView(pill(ctx, T.s("git_verify"), false) { verify(f.text.toString().trim()) }, lp(WRAP, WRAP, t = ctx.dp(8)))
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
            r2.addView(pill(ctx, T.s("git_resolve"), false) { resolveFlow(proj, link) }, lp(WRAP, WRAP, r = ctx.dp(8)))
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

    @Volatile private var cancelled = false

    private fun connectOAuth(clientId: String) {
        if (busy) return
        busy = true
        status.text = T.s("git_working")
        io.execute {
            try {
                val code = GitHubAuth.start(clientId)
                main.post { showCode(clientId, code) }
            } catch (e: Exception) {
                main.post { busy = false; status.text = T.f("git_error", e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    private fun showCode(clientId: String, code: GitHubAuth.Code) {
        val ctx = context
        cancelled = false
        status.text = ""
        try {
            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                .setPrimaryClip(android.content.ClipData.newPlainText("GitHub code", code.userCode))
        } catch (e: Exception) { }
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER_HORIZONTAL }
        col.addView(label(ctx, T.s("git_oauth_step"), 13.5f, pal.sub))
        col.addView(mono(ctx, code.userCode, 30f, pal.accent).apply { gravity = android.view.Gravity.CENTER; setTextIsSelectable(true); setPadding(0, ctx.dp(14), 0, ctx.dp(14)) }, lp(MATCH, WRAP))
        col.addView(pill(ctx, T.s("git_open_github")) {
            try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(code.uri)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { host.toast(code.uri) }
        }, lp(WRAP, WRAP))
        val dlg = Dialogs.custom(ctx, T.s("git_connect"), col)
        dlg.setOnDismissListener { cancelled = true; busy = false }
        io.execute {
            var interval = code.interval.coerceAtLeast(1)
            val end = System.currentTimeMillis() + code.expiresIn * 1000L
            while (!cancelled && System.currentTimeMillis() < end) {
                try { Thread.sleep(interval * 1000L) } catch (e: InterruptedException) { return@execute }
                if (cancelled) return@execute
                try {
                    val r = GitHubAuth.poll(clientId, code.deviceCode)
                    if (r == "slow") { interval += 5; continue }
                    if (r.isNotEmpty()) {
                        val login = GitHub(r).user()
                        main.post { host.prefs.githubToken = r; host.prefs.githubUser = login; dlg.dismiss(); render() }
                        return@execute
                    }
                } catch (e: Exception) {
                    main.post { dlg.dismiss(); status.text = T.f("git_error", e.message ?: e.javaClass.simpleName) }
                    return@execute
                }
            }
            main.post { if (dlg.isShowing) dlg.dismiss() }
        }
    }

    private fun resolveFlow(proj: String, link: GitLink) {
        val gh = requireToken() ?: return
        if (busy) return
        busy = true
        host.flushOpenFiles()
        status.text = T.s("git_working")
        io.execute {
            try {
                val list = GitSync(gh, host.projects).conflicts(proj, link)
                main.post {
                    busy = false
                    status.text = ""
                    if (list.isEmpty()) status.text = T.s("git_no_conflicts")
                    else Dialogs.choose(context, T.s("git_resolve") + " (" + list.size + ")", list.map { it.path }) { i -> openMerge(proj, link, list[i]) }
                }
            } catch (e: Exception) { main.post { busy = false; status.text = T.f("git_error", e.message ?: "") } }
        }
    }

    private fun openMerge(proj: String, link: GitLink, c: GitSync.Conflict) {
        val gh = requireToken() ?: return
        busy = true
        status.text = T.s("git_working")
        io.execute {
            try {
                val p = GitSync(gh, host.projects).preview(proj, link, c)
                main.post { busy = false; status.text = ""; showMerge(proj, link, p) }
            } catch (e: Exception) { main.post { busy = false; status.text = T.f("git_error", e.message ?: "") } }
        }
    }

    private fun showMerge(proj: String, link: GitLink, p: GitSync.MergePreview) {
        val ctx = context
        val c = p.conflict
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        col.addView(mono(ctx, c.path, 13f, pal.text))
        val info = when {
            c.remoteSha == null -> T.s("git_remote_deleted")
            c.localSha == null -> T.s("git_local_deleted")
            p.merged != null -> T.f("git_merge_info", p.sections)
            else -> T.s("git_binary_conflict")
        }
        col.addView(label(ctx, info, 13.5f, pal.sub), lp(MATCH, WRAP, t = ctx.dp(8)))
        fun apply(dlg: android.app.Dialog, choice: String) {
            dlg.dismiss()
            val gh = requireToken() ?: return
            busy = true
            io.execute {
                try {
                    GitSync(gh, host.projects).resolve(proj, link, p, choice)
                    main.post {
                        busy = false
                        host.onProjectFilesChanged()
                        status.text = T.s("git_resolved") + ": " + c.path
                        if (choice == "merge") {
                            host.openInEditor(c.path)
                            host.toast(T.s(if (p.sections > 0) "git_marked" else "git_merged_clean"))
                        }
                        render()
                    }
                } catch (e: Exception) { main.post { busy = false; status.text = T.f("git_error", e.message ?: "") } }
            }
        }
        val extras = ArrayList<Pair<String, (android.app.Dialog) -> Unit>>()
        extras.add(T.s("git_keep_mine") to { d: android.app.Dialog -> apply(d, "mine") })
        extras.add(T.s("git_use_theirs") to { d: android.app.Dialog -> apply(d, "theirs") })
        if (p.merged != null) extras.add(T.s("git_merge_mark") to { d: android.app.Dialog -> apply(d, "merge") })
        Dialogs.custom(ctx, T.s("git_resolve"), col, *extras.toTypedArray())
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
