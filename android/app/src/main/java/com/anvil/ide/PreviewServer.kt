package com.anvil.ide

import java.io.File
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.concurrent.Executors

/**
 * Serves the open project over http://127.0.0.1:<port>/<token>/ so the preview behaves like a real
 * website (relative links, fetch, modules). Only the project folder is served and only to this device.
 */
class PreviewServer(private val root: () -> File?) {
    private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    val token: String = ByteArray(9).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    val port: Int get() = server?.localPort ?: 0

    @Synchronized
    fun start(): Int {
        server?.let { return it.localPort }
        val s = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
        server = s
        Thread {
            while (!s.isClosed) {
                try { val c = s.accept(); pool.execute { handle(c) } } catch (e: Exception) { break }
            }
        }.apply { isDaemon = true; start() }
        return s.localPort
    }

    @Synchronized
    fun stop() { try { server?.close() } catch (e: Exception) { }; server = null }

    fun urlFor(rel: String): String = "http://127.0.0.1:${start()}/$token/${rel.trimStart('/')}"

    private fun handle(c: Socket) {
        c.use { sock ->
            sock.soTimeout = 10_000
            val out = sock.getOutputStream()
            try {
                val reader = sock.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                val first = reader.readLine() ?: return
                while (true) { val h = reader.readLine() ?: break; if (h.isEmpty()) break }
                val parts = first.split(' ')
                if (parts.size < 2 || (parts[0] != "GET" && parts[0] != "HEAD")) { respond(out, 405, "text/plain", "Method not allowed".toByteArray(), false); return }
                var path = parts[1].substringBefore('?').substringBefore('#')
                path = try { URLDecoder.decode(path.replace("+", "%2B"), "UTF-8") } catch (e: Exception) { path }
                val prefix = "/$token"
                if (path != prefix && !path.startsWith("$prefix/")) { respond(out, 403, "text/plain", "Forbidden".toByteArray(), parts[0] == "HEAD"); return }
                var rel = path.removePrefix(prefix).trimStart('/')
                val base = root() ?: run { respond(out, 404, "text/plain", "No project".toByteArray(), false); return }
                var f = File(base, rel)
                val canon = f.canonicalFile
                if (canon.path != base.canonicalPath && !canon.path.startsWith(base.canonicalPath + File.separator)) { respond(out, 403, "text/plain", "Forbidden".toByteArray(), false); return }
                if (canon.isDirectory) {
                    val idx = listOf("index.html", "index.htm", "index.php").map { File(canon, it) }.firstOrNull { it.isFile }
                    if (idx == null) { respond(out, 404, "text/html", notFound(rel), parts[0] == "HEAD"); return }
                    f = idx
                } else f = canon
                if (!f.isFile) { respond(out, 404, "text/html", notFound(rel), parts[0] == "HEAD"); return }
                var bytes = f.readBytes()
                var mime = mimeFor(f.name)
                if (f.name.endsWith(".php", true)) { bytes = stripPhp(String(bytes, Charsets.UTF_8)).toByteArray(); mime = "text/html; charset=utf-8" }
                respond(out, 200, mime, bytes, parts[0] == "HEAD")
            } catch (e: Exception) { }
        }
    }

    private fun notFound(rel: String): ByteArray =
        "<!doctype html><meta name=viewport content='width=device-width'><body style='font:16px sans-serif;padding:24px'><h3>404</h3><p>${rel.replace("<", "&lt;")} was not found in the project.</p>".toByteArray()

    private fun respond(out: OutputStream, code: Int, mime: String, body: ByteArray, head: Boolean) {
        val status = when (code) { 200 -> "OK"; 403 -> "Forbidden"; 404 -> "Not Found"; else -> "Error" }
        val h = "HTTP/1.1 $code $status\r\nContent-Type: $mime\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n"
        out.write(h.toByteArray(Charsets.ISO_8859_1))
        if (!head) out.write(body)
        out.flush()
    }

    companion object {
        /** The phone can't run PHP, so show the page without the PHP code instead of raw source. */
        fun stripPhp(s: String): String {
            val sb = StringBuilder()
            var i = 0
            while (i < s.length) {
                val o = s.indexOf("<?", i)
                if (o < 0) { sb.append(s, i, s.length); break }
                sb.append(s, i, o)
                val c = s.indexOf("?>", o + 2)
                if (c < 0) break
                i = c + 2
            }
            return sb.toString()
        }

        fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
            "html", "htm", "php" -> "text/html; charset=utf-8"
            "css" -> "text/css; charset=utf-8"
            "js", "mjs" -> "text/javascript; charset=utf-8"
            "json", "map", "webmanifest" -> "application/json; charset=utf-8"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "ico" -> "image/x-icon"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "ttf" -> "font/ttf"
            "txt", "md" -> "text/plain; charset=utf-8"
            "xml" -> "application/xml; charset=utf-8"
            "mp4" -> "video/mp4"
            "mp3" -> "audio/mpeg"
            "wasm" -> "application/wasm"
            else -> "application/octet-stream"
        }
    }
}
