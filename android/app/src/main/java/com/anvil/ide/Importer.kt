package com.anvil.ide

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.File

/** Copies files and folders picked with the system file picker into a project. */
object Importer {
    class Stats { var files = 0; var skipped = 0 }

    private fun clean(n: String): String = n.replace('/', '_').replace('\\', '_').ifBlank { "file" }

    private fun free(dir: File, name: String): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        var i = 1
        while (f.exists()) { f = File(dir, name.substring(0, dot) + " ($i)" + name.substring(dot)); i++ }
        return f
    }

    private fun displayName(cr: ContentResolver, uri: Uri): String {
        try {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) return it.getString(0) ?: "" }
        } catch (e: Exception) { }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "file"
    }

    private fun copy(cr: ContentResolver, uri: Uri, dest: File, st: Stats) {
        try {
            dest.parentFile?.mkdirs()
            cr.openInputStream(uri)?.use { i -> dest.outputStream().use { o -> i.copyTo(o) } } ?: run { st.skipped++; return }
            st.files++
        } catch (e: Exception) { dest.delete(); st.skipped++ }
    }

    /** Single files go into [dir]; a name that is taken gets " (1)" added. */
    fun files(ctx: Context, uris: List<Uri>, dir: File): Stats {
        val st = Stats()
        dir.mkdirs()
        for (u in uris) copy(ctx.contentResolver, u, free(dir, clean(displayName(ctx.contentResolver, u))), st)
        return st
    }

    fun treeName(ctx: Context, tree: Uri): String {
        val id = DocumentsContract.getTreeDocumentId(tree)
        return id.substringAfterLast(':').substringAfterLast('/').ifBlank { "Imported" }
    }

    /** Copies everything below the picked folder into [dest]. Ignored folders (.git, node_modules, ...) are left out. */
    fun tree(ctx: Context, tree: Uri, dest: File): Stats {
        val st = Stats()
        dest.mkdirs()
        fun walk(docId: String, out: File, rel: String, depth: Int) {
            if (depth > 40) return
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            val rows = ArrayList<Triple<String, String, String>>()
            try {
                ctx.contentResolver.query(
                    children,
                    arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
                    null, null, null
                )?.use { c -> while (c.moveToNext()) rows.add(Triple(c.getString(0), c.getString(1) ?: "", c.getString(2) ?: "")) }
            } catch (e: Exception) { st.skipped++; return }
            for ((id, rawName, mime) in rows) {
                val name = clean(rawName)
                if (name == "." || name == "..") continue
                val r = if (rel.isEmpty()) name else "$rel/$name"
                if (Native.isIgnored(r)) continue
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) walk(id, File(out, name), r, depth + 1)
                else copy(ctx.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, id), File(out, name), st)
            }
        }
        walk(DocumentsContract.getTreeDocumentId(tree), dest, "", 0)
        return st
    }
}
