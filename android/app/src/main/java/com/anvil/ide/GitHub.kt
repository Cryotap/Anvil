package com.anvil.ide

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** Minimal GitHub REST client (no libraries): everything a project needs to import from and push to a repo. */
class GitHub(private val token: String) {
    class ApiError(val code: Int, message: String) : IOException(message)
    class Head(val commit: String, val tree: String)

    private fun open(method: String, url: String, body: ByteArray? = null): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 20_000
        c.readTimeout = 90_000
        c.setRequestProperty("Authorization", "Bearer $token")
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        c.setRequestProperty("User-Agent", "Anvil-IDE")
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body) }
        }
        return c
    }

    private fun fail(c: HttpURLConnection): Nothing {
        val code = c.responseCode
        val text = try { (c.errorStream ?: c.inputStream).bufferedReader().readText() } catch (e: Exception) { "" }
        val msg = try { JSONObject(text).optString("message", text) } catch (e: Exception) { text }
        throw ApiError(code, if (msg.isBlank()) "HTTP $code" else msg)
    }

    private fun call(method: String, path: String, body: JSONObject? = null): String {
        val url = if (path.startsWith("http")) path else "https://api.github.com$path"
        val c = open(method, url, body?.toString()?.toByteArray())
        try {
            if (c.responseCode !in 200..299) fail(c)
            return c.inputStream.bufferedReader().readText()
        } finally { c.disconnect() }
    }

    fun user(): String = JSONObject(call("GET", "/user")).getString("login")

    /** "owner/name" of the repos this token can see, most recently pushed first. */
    fun repos(): List<String> {
        val a = JSONArray(call("GET", "/user/repos?per_page=100&sort=pushed&affiliation=owner,collaborator,organization_member"))
        return (0 until a.length()).map { a.getJSONObject(it).getString("full_name") }
    }

    fun defaultBranch(owner: String, repo: String): String =
        JSONObject(call("GET", "/repos/$owner/$repo")).optString("default_branch", "main")

    /** Latest commit and tree of a branch, or null if the branch does not exist / the repo is empty. */
    fun head(owner: String, repo: String, branch: String): Head? {
        val url = "https://api.github.com/repos/$owner/$repo/git/ref/heads/${branch.replace(" ", "%20")}"
        val c = open("GET", url)
        try {
            val code = c.responseCode
            if (code == 404 || code == 409) return null
            if (code !in 200..299) fail(c)
            val sha = JSONObject(c.inputStream.bufferedReader().readText()).getJSONObject("object").getString("sha")
            val commit = JSONObject(call("GET", "/repos/$owner/$repo/git/commits/$sha"))
            return Head(sha, commit.getJSONObject("tree").getString("sha"))
        } finally { c.disconnect() }
    }

    /** path -> blob sha for every regular file in a tree. */
    fun tree(owner: String, repo: String, treeSha: String): Map<String, String> {
        val j = JSONObject(call("GET", "/repos/$owner/$repo/git/trees/$treeSha?recursive=1"))
        if (j.optBoolean("truncated")) throw IOException("This repository is too large for simple sync (GitHub truncated the file list).")
        val a = j.getJSONArray("tree")
        val m = LinkedHashMap<String, String>()
        for (i in 0 until a.length()) {
            val e = a.getJSONObject(i)
            val mode = e.optString("mode")
            if (e.getString("type") == "blob" && (mode == "100644" || mode == "100755")) m[e.getString("path")] = e.getString("sha")
        }
        return m
    }

    fun downloadZip(owner: String, repo: String, ref: String, dest: File) {
        val c = open("GET", "https://api.github.com/repos/$owner/$repo/zipball/$ref")
        try {
            if (c.responseCode !in 200..299) fail(c)
            c.inputStream.use { i -> dest.outputStream().use { o -> i.copyTo(o) } }
        } finally { c.disconnect() }
    }

    fun blob(owner: String, repo: String, sha: String): ByteArray {
        val j = JSONObject(call("GET", "/repos/$owner/$repo/git/blobs/$sha"))
        return Base64.decode(j.getString("content").replace("\n", ""), Base64.DEFAULT)
    }

    fun createBlob(owner: String, repo: String, data: ByteArray): String {
        val b = JSONObject().put("content", Base64.encodeToString(data, Base64.NO_WRAP)).put("encoding", "base64")
        return JSONObject(call("POST", "/repos/$owner/$repo/git/blobs", b)).getString("sha")
    }

    /** entries: path to blob sha, or null to delete the path. */
    fun createTree(owner: String, repo: String, base: String?, entries: List<Pair<String, String?>>): String {
        val arr = JSONArray()
        for ((p, sha) in entries) {
            val o = JSONObject().put("path", p).put("mode", "100644").put("type", "blob")
            o.put("sha", sha ?: JSONObject.NULL)
            arr.put(o)
        }
        val b = JSONObject().put("tree", arr)
        if (base != null) b.put("base_tree", base)
        return JSONObject(call("POST", "/repos/$owner/$repo/git/trees", b)).getString("sha")
    }

    fun createCommit(owner: String, repo: String, message: String, tree: String, parent: String?): String {
        val b = JSONObject().put("message", message).put("tree", tree).put("parents", JSONArray().apply { if (parent != null) put(parent) })
        return JSONObject(call("POST", "/repos/$owner/$repo/git/commits", b)).getString("sha")
    }

    fun updateRef(owner: String, repo: String, branch: String, sha: String) {
        call("PATCH", "/repos/$owner/$repo/git/refs/heads/$branch", JSONObject().put("sha", sha).put("force", false))
    }

    fun createRef(owner: String, repo: String, branch: String, sha: String) {
        call("POST", "/repos/$owner/$repo/git/refs", JSONObject().put("ref", "refs/heads/$branch").put("sha", sha))
    }

    /** Creates a file through the Contents API; this also creates the very first commit of an empty repo. */
    fun putFile(owner: String, repo: String, path: String, data: ByteArray, message: String, branch: String) {
        val enc = path.split('/').joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        val b = JSONObject().put("message", message).put("content", Base64.encodeToString(data, Base64.NO_WRAP)).put("branch", branch)
        call("PUT", "/repos/$owner/$repo/contents/$enc", b)
    }
}

/** What is remembered about a project's link to a repository. */
class GitLink(val owner: String, val repo: String, var branch: String, var base: Map<String, String>, var baseCommit: String) {
    val full: String get() = "$owner/$repo"

    fun save(f: File) {
        val b = JSONObject()
        base.forEach { (k, v) -> b.put(k, v) }
        f.writeText(JSONObject().put("owner", owner).put("repo", repo).put("branch", branch).put("commit", baseCommit).put("base", b).toString())
    }

    companion object {
        fun load(f: File): GitLink? = try {
            val j = JSONObject(f.readText())
            val b = j.optJSONObject("base") ?: JSONObject()
            val m = LinkedHashMap<String, String>()
            for (k in b.keys()) m[k] = b.getString(k)
            GitLink(j.getString("owner"), j.getString("repo"), j.optString("branch", ""), m, j.optString("commit", ""))
        } catch (e: Exception) { null }

        fun parse(s: String): Pair<String, String>? {
            val t = s.trim().removePrefix("https://github.com/").removePrefix("http://github.com/").removeSuffix(".git").trim('/')
            val p = t.split('/')
            return if (p.size == 2 && p.all { it.isNotBlank() && it.all { c -> c.isLetterOrDigit() || c in "-_." } }) p[0] to p[1] else null
        }
    }
}

/** Import (pull), push and status. Heavy: call from a background thread. */
class GitSync(private val gh: GitHub, private val projects: Projects) {
    class Result(val message: String, val conflicts: List<String> = emptyList(), val changed: Int = 0)

    private fun treeText(m: Map<String, String>) = m.entries.joinToString("\n") { "${it.key}\t${it.value}" }

    private fun localShas(project: String): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        for ((rel, f) in projects.scan(project)) {
            if (f.length() > 50_000_000L) continue
            m[rel] = Native.blobSha(f.readBytes())
        }
        return m
    }

    private fun ops(plan: String): List<Pair<String, String>> =
        plan.lines().filter { it.contains('\t') }.map { it.substringBefore('\t') to it.substringAfter('\t') }

    private fun inSync(local: Map<String, String>, remote: Map<String, String>): Map<String, String> =
        local.filter { remote[it.key] == it.value }

    class Conflict(val path: String, val localSha: String?, val remoteSha: String?, val baseSha: String?)
    class MergePreview(val conflict: Conflict, val remoteBytes: ByteArray?, val merged: String?, val sections: Int)

    /** Files changed on both sides since the last sync. */
    fun conflicts(project: String, link: GitLink): List<Conflict> {
        val head = gh.head(link.owner, link.repo, branchOf(link))
        val remote = head?.let { gh.tree(link.owner, link.repo, it.tree) } ?: emptyMap()
        val local = localShas(project)
        val b = treeText(link.base); val l = treeText(local); val r = treeText(remote)
        val paths = (ops(Native.planPush(b, l, r)) + ops(Native.planPull(b, l, r))).filter { it.first == "conflict" }.map { it.second }.toSortedSet()
        return paths.map { Conflict(it, local[it], remote[it], link.base[it]) }
    }

    private fun asText(b: ByteArray?): String? {
        if (b == null || b.take(4096).any { it.toInt() == 0 }) return null
        return String(b, Charsets.UTF_8)
    }

    /** Downloads the other side and prepares an automatic three-way merge when both sides are text. */
    fun preview(project: String, link: GitLink, c: Conflict): MergePreview {
        val f = File(projects.dir(project), c.path)
        val local = if (c.localSha != null && f.isFile) f.readBytes() else null
        val remote = c.remoteSha?.let { gh.blob(link.owner, link.repo, it) }
        val base = c.baseSha?.let { try { gh.blob(link.owner, link.repo, it) } catch (e: Exception) { null } }
        val lt = asText(local)
        val rt = asText(remote)
        if (lt != null && rt != null) {
            val res = Native.merge3(asText(base) ?: "", lt, rt)
            if (res != "-1") return MergePreview(c, remote, res.substringAfter('\n'), res.substringBefore('\n').toIntOrNull() ?: 0)
        }
        return MergePreview(c, remote, null, 0)
    }

    /** choice: "mine", "theirs" or "merge". Marks the remote version as seen, so a push then sends the result. */
    fun resolve(project: String, link: GitLink, p: MergePreview, choice: String) {
        val c = p.conflict
        val f = File(projects.dir(project), c.path)
        when (choice) {
            "theirs" -> if (p.remoteBytes != null) { f.parentFile?.mkdirs(); f.writeBytes(p.remoteBytes) } else f.delete()
            "merge" -> { f.parentFile?.mkdirs(); f.writeText(p.merged ?: return) }
        }
        val base = LinkedHashMap(link.base)
        if (c.remoteSha != null) base[c.path] = c.remoteSha else base.remove(c.path)
        link.base = base
        link.save(projects.meta(project))
    }

    private fun hasMarkers(f: File): Boolean {
        if (!f.isFile || f.length() > 2_000_000) return false
        val t = try { f.readText() } catch (e: Exception) { return false }
        return Regex("(?m)^<<<<<<< ").containsMatchIn(t) && Regex("(?m)^>>>>>>> ").containsMatchIn(t)
    }

    fun status(project: String, link: GitLink): String {
        val branch = branchOf(link)
        val head = gh.head(link.owner, link.repo, branch)
        val remote = head?.let { gh.tree(link.owner, link.repo, it.tree) } ?: emptyMap()
        val local = localShas(project)
        val push = ops(Native.planPush(treeText(link.base), treeText(local), treeText(remote)))
        val pull = ops(Native.planPull(treeText(link.base), treeText(local), treeText(remote)))
        val conflicts = (push + pull).filter { it.first == "conflict" }.map { it.second }.toSet()
        val toPush = push.count { it.first != "conflict" }
        val toPull = pull.count { it.first != "conflict" }
        return T.f("git_changes", toPush, toPull, conflicts.size) + if (conflicts.isNotEmpty()) "\n" + conflicts.joinToString("\n") else ""
    }

    private fun branchOf(link: GitLink): String {
        if (link.branch.isBlank()) link.branch = gh.defaultBranch(link.owner, link.repo)
        return link.branch
    }

    fun pull(project: String, link: GitLink, progress: (String) -> Unit): Result {
        val branch = branchOf(link)
        progress("GitHub: $branch…")
        val head = gh.head(link.owner, link.repo, branch) ?: return Result(T.s("git_empty_repo"))
        val remote = gh.tree(link.owner, link.repo, head.tree)
        val dir = projects.dir(project)
        val local = localShas(project)
        val plan = ops(Native.planPull(treeText(link.base), treeText(local), treeText(remote)))
        val conflicts = plan.filter { it.first == "conflict" }.map { it.second }
        val wanted = plan.filter { it.first == "add" || it.first == "mod" }.map { it.second }.toHashSet()
        var changed = 0
        if (wanted.isNotEmpty()) {
            progress("…")
            val zip = File.createTempFile("repo", ".zip", dir.parentFile)
            try {
                gh.downloadZip(link.owner, link.repo, head.commit, zip)
                ZipInputStream(zip.inputStream().buffered()).use { z ->
                    var e = z.nextEntry
                    while (e != null) {
                        if (!e.isDirectory) {
                            val rel = Native.safePath(e.name.substringAfter('/', ""))
                            if (rel.isNotEmpty() && rel in wanted && !Native.isIgnored(rel)) {
                                val out = File(dir, rel)
                                if (out.canonicalPath.startsWith(dir.canonicalPath + File.separator)) {
                                    out.parentFile?.mkdirs()
                                    out.outputStream().use { z.copyTo(it) }
                                    changed++
                                }
                            }
                        }
                        e = z.nextEntry
                    }
                }
            } finally { zip.delete() }
        }
        for ((op, path) in plan) {
            if (op == "del") {
                val f = File(dir, path)
                if (f.canonicalPath.startsWith(dir.canonicalPath + File.separator) && f.delete()) changed++
                var p = f.parentFile
                while (p != null && p != dir && p.isDirectory && (p.list()?.isEmpty() == true)) { p.delete(); p = p.parentFile }
            }
        }
        val after = localShas(project)
        link.base = inSync(after, remote)
        link.baseCommit = head.commit
        link.save(projects.meta(project))
        val msg = if (changed == 0 && conflicts.isEmpty()) T.s("git_up_to_date") else T.f("git_imported", changed, link.full)
        return Result(msg, conflicts, changed)
    }

    fun push(project: String, link: GitLink, message: String, progress: (String) -> Unit): Result {
        val branch = branchOf(link)
        val dir = projects.dir(project)
        progress("GitHub: $branch…")
        var head = gh.head(link.owner, link.repo, branch)
        var remote = head?.let { gh.tree(link.owner, link.repo, it.tree) } ?: emptyMap()
        val local = localShas(project)
        val plan = ops(Native.planPush(treeText(link.base), treeText(local), treeText(remote)))
        val conflicts = plan.filter { it.first == "conflict" }.map { it.second }
        if (conflicts.isNotEmpty()) return Result(T.f("git_conflicts", conflicts.joinToString("\n")), conflicts)
        val work = plan.filter { it.first != "conflict" }.toMutableList()
        if (work.isEmpty()) return Result(T.s("git_up_to_date"))
        val marked = work.filter { it.first != "del" && hasMarkers(File(dir, it.second)) }.map { it.second }
        if (marked.isNotEmpty()) return Result(T.f("git_markers", marked.joinToString("\n")), marked, 0)
        val total = work.size
        var parent = head?.commit
        var newBranch = false
        if (head == null) {
            val def = try { gh.defaultBranch(link.owner, link.repo) } catch (e: Exception) { branch }
            val defHead = if (def != branch) gh.head(link.owner, link.repo, def) else null
            if (defHead != null) { parent = defHead.commit; head = defHead; remote = gh.tree(link.owner, link.repo, defHead.tree); newBranch = true }
            else {
                // empty repository: the Contents API makes the first commit
                val first = work.firstOrNull { it.first == "add" || it.first == "mod" } ?: return Result(T.s("git_up_to_date"))
                progress("1/$total")
                gh.putFile(link.owner, link.repo, first.second, File(dir, first.second).readBytes(), message, branch)
                work.remove(first)
                head = gh.head(link.owner, link.repo, branch)
                parent = head?.commit
                remote = head?.let { gh.tree(link.owner, link.repo, it.tree) } ?: emptyMap()
            }
        }
        if (work.isNotEmpty()) {
            val entries = ArrayList<Pair<String, String?>>()
            var n = total - work.size
            for ((op, path) in work) {
                if (op == "del") { entries.add(path to null); continue }
                n++
                progress("$n/$total  $path")
                entries.add(path to gh.createBlob(link.owner, link.repo, File(dir, path).readBytes()))
            }
            val tree = gh.createTree(link.owner, link.repo, head?.tree, entries)
            val commit = gh.createCommit(link.owner, link.repo, message, tree, parent)
            if (newBranch) gh.createRef(link.owner, link.repo, branch, commit) else gh.updateRef(link.owner, link.repo, branch, commit)
            parent = commit
            head = GitHub.Head(commit, tree)
        }
        val newRemote = head?.let { gh.tree(link.owner, link.repo, it.tree) } ?: emptyMap()
        link.base = inSync(local, newRemote)
        link.baseCommit = parent ?: ""
        link.save(projects.meta(project))
        return Result(T.f("git_pushed", total, "${link.full}@$branch"), emptyList(), total)
    }
}
