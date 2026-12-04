package com.anvil.ide

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Plugins add coding languages: each is a .json file describing one or more languages (see example). */
class Plugins(ctx: Context) {
    private val dir = File(ctx.applicationContext.filesDir, "plugins").apply { mkdirs() }

    class Info(val file: String, val title: String, val langs: List<String>, val error: String?)

    fun files(): List<File> = (dir.listFiles() ?: emptyArray()).filter { it.name.endsWith(".json") }.sortedBy { it.name }

    /** Registers every installed plugin with the Rust core; returns what was found. */
    fun loadAll(): List<Info> {
        Native.pluginsClear()
        return files().map { f ->
            val text = try { f.readText() } catch (e: Exception) { "" }
            val err = Native.pluginRegister(text)
            Info(f.name, titleOf(text, f.nameWithoutExtension), langNames(text), err.ifEmpty { null })
        }
    }

    private fun titleOf(json: String, fallback: String): String = try {
        val j = JSONObject(json)
        j.optString("plugin").ifEmpty { j.optString("name", fallback) }
    } catch (e: Exception) { fallback }

    private fun langNames(json: String): List<String> = try {
        val j = JSONObject(json)
        val a = j.optJSONArray("languages")
        if (a != null) (0 until a.length()).map { a.getJSONObject(it).optString("name", a.getJSONObject(it).optString("id")) }
        else listOf(j.optString("name", j.optString("id")))
    } catch (e: Exception) { emptyList() }

    /** Validates then saves. Returns "" when installed, otherwise the problem in plain words. */
    fun install(json: String, suggestedName: String): String {
        val err = Native.pluginRegister(json)
        if (err.isNotEmpty()) { loadAll(); return err }
        val base = suggestedName.substringBeforeLast('.').lowercase().map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '-' }.joinToString("").trim('-').ifEmpty { "plugin" }
        // the same name replaces the old file
        File(dir, "$base.json").writeText(json)
        return ""
    }

    fun remove(file: String) { File(dir, file).delete(); loadAll() }

    fun download(url: String): String {
        require(url.startsWith("https://")) { "Use an https:// link" }
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "Anvil-IDE")
        try {
            if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
            val bytes = c.inputStream.use { it.readNBytesCompat(1_000_001) }
            if (bytes.size > 1_000_000) throw java.io.IOException("The plugin file is larger than 1 MB")
            return String(bytes, Charsets.UTF_8)
        } finally { c.disconnect() }
    }

    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < max) {
            val n = read(buf, 0, minOf(buf.size, max - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    companion object {
        const val EXAMPLE_NAME = "anvil-plugin-example.json"
        val EXAMPLE = """{
  "plugin": "Elixir support (example)",
  "version": "1.0",
  "languages": [
    {
      "id": "elixir",
      "name": "Elixir",
      "extensions": ["ex", "exs"],
      "filenames": [],
      "lineComment": "#",
      "blockComment": null,
      "strings": ["\"", "'"],
      "keywords": ["def", "defp", "defmodule", "do", "end", "if", "else", "case", "cond", "fn", "when", "import", "use", "alias", "require", "with"],
      "types": ["String", "Integer", "List", "Map", "Enum"],
      "builtins": ["true", "false", "nil", "IO"],
      "annotations": true,
      "pascalCaseTypes": true,
      "formatter": "basic",
      "run": "elixir {file}"
    }
  ]
}
"""
    }
}
