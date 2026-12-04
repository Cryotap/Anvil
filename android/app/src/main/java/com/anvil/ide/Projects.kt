package com.anvil.ide

import android.content.Context
import java.io.File

/** Projects are plain folders in the app's private storage: files/projects/<name>/. */
class Projects(ctx: Context) {
    val root: File = File(ctx.applicationContext.filesDir, "projects").apply { mkdirs() }
    /** Sync bookkeeping (linked repo, last synced tree) kept outside the project so it never gets pushed. */
    val metaDir: File = File(ctx.applicationContext.filesDir, "meta").apply { mkdirs() }

    fun list(): List<String> =
        (root.listFiles() ?: emptyArray()).filter { it.isDirectory }.map { it.name }.sortedBy { it.lowercase() }

    fun dir(name: String): File = File(root, name)
    fun meta(name: String): File = File(metaDir, "$name.json")

    fun validName(n: String): Boolean =
        n.isNotBlank() && n.length <= 60 && !n.startsWith(".") && n.none { it in "/\\:*?\"<>|\u0000" } && n != ".." && n != "."

    fun create(name: String): File? {
        if (!validName(name)) return null
        val d = dir(name)
        if (d.exists()) return null
        d.mkdirs()
        return d
    }

    fun delete(name: String) { dir(name).deleteRecursively(); meta(name).delete() }

    fun rename(old: String, new: String): Boolean {
        if (!validName(new) || dir(new).exists()) return false
        val ok = dir(old).renameTo(dir(new))
        if (ok && meta(old).exists()) meta(old).renameTo(meta(new))
        return ok
    }

    /** "index.html" or "index.php" when the project root has one (html wins), otherwise null. */
    fun webEntry(name: String): String? {
        val d = dir(name)
        return listOf("index.html", "index.htm", "index.php").firstOrNull { File(d, it).isFile }
    }

    fun rel(base: File, f: File): String = f.relativeTo(base).path.replace(File.separatorChar, '/')

    /** All syncable files below the project: relative path to file. Skips ignored folders. */
    fun scan(name: String): List<Pair<String, File>> {
        val base = dir(name)
        val out = ArrayList<Pair<String, File>>()
        fun walk(d: File) {
            for (f in (d.listFiles() ?: return)) {
                val r = rel(base, f)
                if (Native.isIgnored(r)) continue
                if (f.isDirectory) walk(f) else if (f.isFile) out.add(r to f)
            }
        }
        walk(base)
        return out.sortedBy { it.first }
    }

    companion object {
        const val MAX_EDIT_BYTES = 2_000_000L

        fun looksBinary(f: File): Boolean = try {
            f.inputStream().use { s ->
                val b = ByteArray(4096)
                val n = s.read(b)
                (0 until maxOf(n, 0)).any { b[it].toInt() == 0 }
            }
        } catch (e: Exception) { false }
    }
}
