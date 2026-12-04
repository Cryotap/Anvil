package com.anvil.ide

import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * A terminal backed by the phone's own shell (/system/bin/sh). It is a pipe, not a full PTY:
 * line based commands work, full-screen programs (vim, top) do not.
 */
class TerminalView(ctx: Context, private val prefs: Prefs) : LinearLayout(ctx) {
    private val main = Handler(Looper.getMainLooper())
    private val out = SpannableStringBuilder()
    private val outView = mono(ctx, "", 12.5f, pal.text).apply { setTextIsSelectable(true); setPadding(ctx.dp(12), ctx.dp(8), ctx.dp(12), ctx.dp(8)) }
    private val scroll = ScrollView(ctx)
    private lateinit var input: EditText
    private var proc: Process? = null
    private var stdin: OutputStream? = null
    private var workDir: File = ctx.filesDir
    private val history = ArrayList<String>()
    private var histPos = 0
    private val ansi = Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]")

    init {
        orientation = VERTICAL
        setBackgroundColor(pal.bg)
        scroll.addView(outView)
        scroll.isVerticalScrollBarEnabled = false
        addView(scroll, lp(MATCH, 0, 1f))

        val keys = LinearLayout(ctx).apply { setPadding(ctx.dp(6), ctx.dp(2), ctx.dp(6), ctx.dp(2)) }
        fun key(t: String, f: () -> Unit) {
            keys.addView(label(ctx, t, 13f, pal.text, true).apply {
                gravity = Gravity.CENTER
                setPadding(ctx.dp(14), ctx.dp(8), ctx.dp(14), ctx.dp(8))
                background = roundRect(ctx, pal.panel2, 8)
                isClickable = true
                setOnClickListener { f() }
                pressFx()
            }, lp(WRAP, WRAP, r = ctx.dp(6)))
        }
        key("↑") { recall(-1) }
        key("↓") { recall(1) }
        key("Tab") { input.text.insert(input.selectionStart.coerceAtLeast(0), "  ") }
        key("^C") { interrupt() }
        key(T.s("term_clear")) { clear() }
        addView(keys, lp(MATCH, WRAP))

        val row = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(ctx.dp(8), ctx.dp(4), ctx.dp(8), ctx.dp(8)) }
        row.addView(mono(ctx, "$", 15f, pal.accent).apply { setPadding(ctx.dp(6), 0, ctx.dp(8), 0) })
        input = EditText(ctx).apply {
            hint = T.s("term_hint")
            setHintTextColor(pal.sub)
            setTextColor(pal.text)
            typeface = Typeface.MONOSPACE
            textSize = 14f
            background = roundRect(ctx, pal.panel2, 10, pal.hair)
            setPadding(ctx.dp(12), ctx.dp(9), ctx.dp(12), ctx.dp(9))
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEND
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setOnEditorActionListener { _, _, _ -> submit(); true }
            setOnKeyListener { _, code, ev -> if (code == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_DOWN) { submit(); true } else false }
        }
        row.addView(input, lp(0, WRAP, 1f))
        row.addView(pill(ctx, T.s("run")) { submit() }, lp(WRAP, WRAP, l = ctx.dp(8)))
        addView(row, lp(MATCH, WRAP))
        print(T.s("term_note") + "\n", pal.sub)
    }

    fun setWorkDir(dir: File) {
        if (dir.absolutePath == workDir.absolutePath && proc != null) return
        workDir = dir
        if (proc != null) send("cd '${dir.absolutePath.replace("'", "'\\''")}'")
        else print(T.f("term_started", dir.name) + "\n", pal.sub)
    }

    fun print(s: String, color: Int = pal.text) {
        val start = out.length
        out.append(s)
        out.setSpan(ForegroundColorSpan(color), start, out.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (out.length > 200_000) out.delete(0, out.length - 150_000)
        outView.text = out
        scroll.post { scroll.fullScroll(FOCUS_DOWN) }
    }

    fun clear() { out.clear(); outView.text = "" }

    /** Types and runs a command, as if the person had entered it. */
    fun runCommand(cmd: String) {
        print("$ $cmd\n", pal.accent)
        history.add(cmd); histPos = history.size
        if (handleBuiltin(cmd)) return
        send(cmd)
    }

    private fun handleBuiltin(cmd: String): Boolean {
        when (cmd.trim()) {
            "clear", "cls" -> { clear(); return true }
            "help" -> {
                print("clear   clear the screen\nhelp    this text\n^C      restart the shell (stops a running program)\nAnything else goes to the phone's shell (ls, cat, grep, cp, mv, mkdir, sh script.sh …).\n", pal.sub)
                return true
            }
        }
        return false
    }

    private fun submit() {
        val c = input.text.toString()
        input.setText("")
        if (c.isBlank() && proc != null) { print("\n"); return }
        runCommand(c)
    }

    private fun recall(d: Int) {
        if (history.isEmpty()) return
        histPos = (histPos + d).coerceIn(0, history.size)
        input.setText(if (histPos < history.size) history[histPos] else "")
        input.setSelection(input.text.length)
    }

    private fun interrupt() {
        print("^C\n", pal.warn)
        stop()
    }

    private fun send(cmd: String) {
        ensureShell()
        try {
            stdin?.write((cmd + "\n").toByteArray())
            stdin?.flush()
        } catch (e: Exception) {
            print(T.s("term_exit") + "\n", pal.warn)
            stop()
        }
    }

    private fun ensureShell() {
        if (proc?.isAlive == true) return
        try {
            val pb = ProcessBuilder("/system/bin/sh")
            pb.directory(workDir)
            pb.redirectErrorStream(true)
            val env = pb.environment()
            env["HOME"] = workDir.absolutePath
            env["TERM"] = "dumb"
            env["PATH"] = "/system/bin:/system/xbin:/vendor/bin:" + (env["PATH"] ?: "")
            env["PS1"] = ""
            val p = pb.start()
            proc = p
            stdin = p.outputStream
            Thread { pump(p.inputStream, p) }.apply { isDaemon = true; start() }
        } catch (e: Exception) {
            print("Could not start the shell: ${e.message}\n", pal.bad)
        }
    }

    private fun pump(s: InputStream, p: Process) {
        val buf = ByteArray(4096)
        try {
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                val text = ansi.replace(String(buf, 0, n), "").replace("\r\n", "\n").replace("\r", "")
                if (text.isNotEmpty()) main.post { print(text) }
            }
        } catch (e: Exception) { }
        main.post { if (proc === p) { print(T.s("term_exit") + "\n", pal.warn); proc = null; stdin = null } }
    }

    fun stop() {
        try { proc?.destroy() } catch (e: Exception) { }
        proc = null
        stdin = null
    }

    fun destroy() = stop()
}
