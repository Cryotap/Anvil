package com.anvil.ide

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.widget.EditText

/** Undo/redo stacks, kept per open file. */
class History {
    class Edit(val start: Int, val removed: String, val added: String)
    val undo = ArrayList<Edit>()
    val redo = ArrayList<Edit>()
}

/**
 * A code editor: monospace text with a fixed line-number gutter, current-line highlight,
 * syntax colours from the Rust core, auto-indent, auto-closing brackets, undo/redo.
 */
class CodeEditor(ctx: Context) : EditText(ctx) {
    private class SynSpan(color: Int) : ForegroundColorSpan(color)

    var lang: String = "plaintext"
        set(v) { field = v; scheduleHighlight(0) }
    var tabUnit: String = "    "
    var onEdited: (() -> Unit)? = null
    var onCursor: (() -> Unit)? = null
    var history = History()

    private val main = Handler(Looper.getMainLooper())
    private val hlRun = Runnable { applyHighlight() }
    private var loading = false
    private var applyingHistory = false
    private var pendingRemoved = ""
    private var lastSpans: IntArray = IntArray(0)

    // keys typed by the filter that need the cursor moved afterwards
    private var moveAfter = 0

    private val numPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gutterPaint = Paint()
    private val linePaint = Paint()
    private val dividerPaint = Paint()
    private var lineStarts = IntArray(1)
    private var startsDirty = true
    private var gutterDigits = 0

    init {
        typeface = Typeface.MONOSPACE
        gravity = Gravity.TOP or Gravity.START
        background = null
        setBackgroundColor(pal.edBg)
        setTextColor(pal.syn[0])
        highlightColor = pal.edSel
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        isVerticalScrollBarEnabled = true
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        setLineSpacing(0f, 1.1f)
        setTextCursorDrawable(GradientDrawable().apply { setColor(pal.edCaret); setSize(context.dp(2), -1) })
        numPaint.typeface = Typeface.MONOSPACE
        numPaint.color = pal.edGutterText
        numPaint.textAlign = Paint.Align.RIGHT
        gutterPaint.color = pal.edGutter
        linePaint.color = pal.edLine
        dividerPaint.color = pal.hair
        setHorizontallyScrolling(true)
        applyFontSize(14)

        filters = arrayOf(InputFilter { source, start, end, dest, dstart, dend -> smartInput(source, start, end, dest, dstart, dend) })

        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {
                if (!applyingHistory && !loading) pendingRemoved = s.subSequence(start, start + count).toString()
            }
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {
                if (!applyingHistory && !loading) record(History.Edit(start, pendingRemoved, s.subSequence(start, start + count).toString()))
            }
            override fun afterTextChanged(e: Editable) {
                if (loading) return
                startsDirty = true
                updateGutter()
                scheduleHighlight(120)
                onEdited?.invoke()
                if (moveAfter != 0) {
                    val d = moveAfter
                    moveAfter = 0
                    post { setSelection((selectionStart + d).coerceIn(0, length())) }
                }
            }
        })
    }

    fun applyFontSize(sp: Int) {
        textSize = sp.toFloat()
        numPaint.textSize = textSize
        updateGutter(true)
    }

    fun setWrap(wrap: Boolean) {
        setHorizontallyScrolling(!wrap)
    }

    /** Loads a file's text without recording history or marking it edited. */
    fun load(text: String, language: String, h: History) {
        loading = true
        history = h
        setText(text)
        loading = false
        startsDirty = true
        lastSpans = IntArray(0)
        lang = language
        updateGutter(true)
        setSelection(0)
    }

    fun currentText(): String = text.toString()

    // ---- history --------------------------------------------------------------------------------
    private fun record(e: History.Edit) {
        val u = history.undo
        val last = u.lastOrNull()
        if (last != null && e.removed.isEmpty() && last.removed.isEmpty() && e.start == last.start + last.added.length &&
            !e.added.contains('\n') && last.added.length < 40 && e.added.length <= 2
        ) {
            u[u.size - 1] = History.Edit(last.start, "", last.added + e.added)
        } else {
            u.add(e)
            if (u.size > 400) u.removeAt(0)
        }
        history.redo.clear()
    }

    fun undo(): Boolean {
        val e = history.undo.removeLastOrNull() ?: return false
        applyingHistory = true
        text.replace(e.start, (e.start + e.added.length).coerceAtMost(length()), e.removed)
        applyingHistory = false
        setSelection((e.start + e.removed.length).coerceIn(0, length()))
        history.redo.add(e)
        return true
    }

    fun redo(): Boolean {
        val e = history.redo.removeLastOrNull() ?: return false
        applyingHistory = true
        text.replace(e.start, (e.start + e.removed.length).coerceAtMost(length()), e.added)
        applyingHistory = false
        setSelection((e.start + e.added.length).coerceIn(0, length()))
        history.undo.add(e)
        return true
    }

    // ---- typing helpers ---------------------------------------------------------------------------
    private fun lineIndent(dest: CharSequence, pos: Int): String {
        var s = pos
        while (s > 0 && dest[s - 1] != '\n') s--
        var e = s
        while (e < dest.length && (dest[e] == ' ' || dest[e] == '\t')) e++
        return dest.subSequence(s, minOf(e, pos)).toString()
    }

    private fun smartInput(source: CharSequence, start: Int, end: Int, dest: Spanned, dstart: Int, dend: Int): CharSequence? {
        if (loading || applyingHistory || end - start != 1) return null
        val ch = source[start]
        val before = if (dstart > 0) dest[dstart - 1] else '\u0000'
        val after = if (dend < dest.length) dest[dend] else '\u0000'
        if (ch == '\n') {
            val ind = lineIndent(dest, dstart)
            val opener = before == '{' || before == '(' || before == '[' || (before == ':' && lang == "python")
            val closer = (before == '{' && after == '}') || (before == '(' && after == ')') || (before == '[' && after == ']')
            if (opener && closer && dstart == dend) {
                moveAfter = -(1 + ind.length)
                return "\n$ind$tabUnit\n$ind"
            }
            if (opener) return "\n$ind$tabUnit"
            return "\n$ind"
        }
        if (dstart != dend) return null
        val pairs = "(){}[]\"\"''``"
        val openIdx = pairs.indexOf(ch)
        if (ch == ')' || ch == '}' || ch == ']' || ((ch == '"' || ch == '\'' || ch == '`') && after == ch)) {
            if (after == ch) {
                moveAfter = 1
                return ""
            }
            return null
        }
        if (openIdx in listOf(0, 2, 4) || ch == '"' || ch == '\'' || ch == '`') {
            val closing = when (ch) { '(' -> ')'; '{' -> '}'; '[' -> ']'; else -> ch }
            val isQuote = ch == '"' || ch == '\'' || ch == '`'
            // don't pair when typing next to a word character (apostrophes, closing quotes) or before text
            if (isQuote && (before.isLetterOrDigit() || before == '\\')) return null
            if (after.isLetterOrDigit() && !(after == '\u0000')) return null
            moveAfter = -1
            return "$ch$closing"
        }
        return null
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        onCursor?.invoke()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_TAB) {
            if (selectionStart != selectionEnd) indentSelection(event.isShiftPressed) else insertText(tabUnit)
            return true
        }
        if (event.isCtrlPressed && keyCode == KeyEvent.KEYCODE_Z) { if (event.isShiftPressed) redo() else undo(); return true }
        if (event.isCtrlPressed && keyCode == KeyEvent.KEYCODE_Y) { redo(); return true }
        return super.onKeyDown(keyCode, event)
    }

    fun insertText(s: String) {
        val a = selectionStart.coerceAtLeast(0)
        val b = selectionEnd.coerceAtLeast(0)
        text.replace(minOf(a, b), maxOf(a, b), s)
    }

    private fun lineBounds(): Pair<Int, Int> {
        val t = text
        var a = minOf(selectionStart, selectionEnd).coerceAtLeast(0)
        var b = maxOf(selectionStart, selectionEnd).coerceAtLeast(0)
        while (a > 0 && t[a - 1] != '\n') a--
        if (b > a && t[b - 1] == '\n') b-- // selection ending at the start of a line does not include it
        while (b < t.length && t[b] != '\n') b++
        return a to b
    }

    fun indentSelection(outdent: Boolean) {
        val (a, b) = lineBounds()
        val lines = text.substring(a, b).split('\n')
        val out = lines.joinToString("\n") { l ->
            if (!outdent) { if (l.isBlank()) l else tabUnit + l }
            else when {
                l.startsWith(tabUnit) -> l.substring(tabUnit.length)
                l.startsWith("\t") -> l.substring(1)
                else -> l.trimStart(' ').let { stripped -> val k = l.length - stripped.length; l.substring(minOf(k, tabUnit.length)) }
            }
        }
        text.replace(a, b, out)
        setSelection(a, a + out.length)
    }

    fun toggleComment(token: String): Boolean {
        if (token.isEmpty()) return false
        val (a, b) = lineBounds()
        val lines = text.substring(a, b).split('\n')
        val nonBlank = lines.filter { it.isNotBlank() }
        val allCommented = nonBlank.isNotEmpty() && nonBlank.all { it.trimStart().startsWith(token) }
        val minInd = nonBlank.minOfOrNull { it.length - it.trimStart().length } ?: 0
        val out = lines.joinToString("\n") { l ->
            if (l.isBlank()) l
            else if (allCommented) {
                val i = l.indexOf(token)
                val rest = l.substring(i + token.length)
                l.substring(0, i) + (if (rest.startsWith(" ")) rest.substring(1) else rest)
            } else l.substring(0, minInd) + token + " " + l.substring(minInd)
        }
        text.replace(a, b, out)
        setSelection(a, a + out.length)
        return true
    }

    /** Replaces everything (Reformat) keeping the cursor on the same line and column. */
    fun replaceAllText(newText: String) {
        val t = text
        val pos = selectionStart.coerceIn(0, t.length)
        val line = t.substring(0, pos).count { it == '\n' }
        val col = pos - (t.lastIndexOf('\n', pos - 1) + 1)
        val sy = scrollY
        t.replace(0, t.length, newText)
        var p = 0
        var l = 0
        while (l < line) {
            val n = newText.indexOf('\n', p)
            if (n < 0) break
            p = n + 1
            l++
        }
        var e = newText.indexOf('\n', p)
        if (e < 0) e = newText.length
        setSelection((p + col).coerceIn(p, e))
        post { scrollTo(scrollX, sy) }
    }

    fun find(q: String, forward: Boolean = true): Boolean {
        if (q.isEmpty()) return false
        val s = text.toString()
        val from = if (forward) maxOf(selectionStart, selectionEnd) else minOf(selectionStart, selectionEnd) - 1
        var i = if (forward) s.indexOf(q, from.coerceAtLeast(0), true) else s.lastIndexOf(q, from.coerceAtLeast(0), true)
        if (i < 0) i = if (forward) s.indexOf(q, 0, true) else s.lastIndexOf(q, s.length, true)
        if (i < 0) return false
        setSelection(i, i + q.length)
        scrollToOffset(i)
        return true
    }

    fun replaceAll(q: String, r: String): Int {
        if (q.isEmpty()) return 0
        val s = text.toString()
        var n = 0
        var i = s.indexOf(q, 0, true)
        while (i >= 0) { n++; i = s.indexOf(q, i + q.length, true) }
        if (n > 0) replaceAllText(s.replace(q, r, true))
        return n
    }

    private val conflictRe = Regex("(?m)^<<<<<<< [^\\n]*\\n([\\s\\S]*?)^=======\\n([\\s\\S]*?)^>>>>>>> [^\\n]*(?:\\n|\\z)")

    fun conflictCount(): Int = conflictRe.findAll(text.toString()).count()

    fun nextConflict(): Boolean {
        val s = text.toString()
        val m = conflictRe.find(s, maxOf(selectionEnd, 0).coerceAtMost(s.length)) ?: conflictRe.find(s, 0) ?: return false
        setSelection(m.range.first, m.range.last + 1)
        scrollToOffset(m.range.first)
        return true
    }

    /** mode 0 = keep mine, 1 = keep theirs, 2 = keep both. Works on the block at the cursor (or the next one). */
    fun resolveConflict(mode: Int): Boolean {
        val s = text.toString()
        val pos = selectionStart.coerceIn(0, s.length)
        val m = conflictRe.findAll(s).firstOrNull { pos >= it.range.first && pos <= it.range.last + 1 }
            ?: conflictRe.find(s, pos) ?: conflictRe.find(s, 0) ?: return false
        val mine = m.groupValues[1]
        val theirs = m.groupValues[2]
        text.replace(m.range.first, m.range.last + 1, when (mode) { 0 -> mine; 1 -> theirs; else -> mine + theirs })
        setSelection(m.range.first.coerceAtMost(length()))
        return true
    }

    fun gotoLine(n: Int) {
        val s = text
        var p = 0
        var l = 1
        while (l < n) {
            val k = s.indexOf('\n', p)
            if (k < 0) break
            p = k + 1
            l++
        }
        setSelection(p)
        scrollToOffset(p)
    }

    fun cursorLine(): Int = text.substring(0, selectionStart.coerceIn(0, length())).count { it == '\n' } + 1
    fun cursorCol(): Int = selectionStart.coerceIn(0, length()) - (text.lastIndexOf('\n', selectionStart - 1) + 1) + 1

    // ---- highlighting -----------------------------------------------------------------------------
    private fun scheduleHighlight(delay: Long) {
        main.removeCallbacks(hlRun)
        main.postDelayed(hlRun, delay)
    }

    private fun applyHighlight() {
        val ed = text ?: return
        if (ed.length > 300_000 || lang == "plaintext") {
            if (lastSpans.isNotEmpty()) clearSyn(ed)
            lastSpans = IntArray(0)
            return
        }
        val arr = try { Native.highlight(lang, ed.toString()) } catch (e: Throwable) { return }
        if (arr.contentEquals(lastSpans)) return
        lastSpans = arr
        loading = true
        beginBatchEdit()
        try {
            clearSyn(ed)
            var i = 0
            while (i + 2 < arr.size) {
                val s = arr[i]
                val e = minOf(arr[i + 1], ed.length)
                val k = arr[i + 2]
                if (k in 1..14 && s in 0 until e) ed.setSpan(SynSpan(pal.syn[k]), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                i += 3
            }
        } finally {
            endBatchEdit()
            loading = false
        }
    }

    private fun clearSyn(ed: Editable) {
        for (s in ed.getSpans(0, ed.length, SynSpan::class.java)) ed.removeSpan(s)
    }

    // ---- gutter -----------------------------------------------------------------------------------
    private fun computeStarts() {
        val t = text
        var n = 1
        for (i in 0 until t.length) if (t[i] == '\n') n++
        val a = IntArray(n)
        var k = 1
        for (i in 0 until t.length) if (t[i] == '\n') a[k++] = i + 1
        lineStarts = a
        startsDirty = false
    }

    private fun updateGutter(force: Boolean = false) {
        val lines = text.count { it == '\n' } + 1
        val digits = maxOf(2, lines.toString().length)
        if (digits != gutterDigits || force) {
            gutterDigits = digits
            val gw = (numPaint.measureText("0") * digits).toInt() + context.dp(14)
            setPadding(gw + context.dp(8), context.dp(6), context.dp(14), context.dp(40))
        }
    }

    private fun gutterWidth(): Float = (numPaint.measureText("0") * gutterDigits) + context.dpf(14f)

    override fun onDraw(c: Canvas) {
        val l = layout
        if (l != null && selectionStart >= 0 && selectionStart == selectionEnd) {
            val line = l.getLineForOffset(selectionStart.coerceAtMost(length()))
            val top = (l.getLineTop(line) + compoundPaddingTop).toFloat()
            c.drawRect(scrollX.toFloat(), top, (scrollX + width).toFloat(), (l.getLineBottom(line) + compoundPaddingTop).toFloat(), linePaint)
        }
        super.onDraw(c)
        if (l == null) return
        if (startsDirty) computeStarts()
        val gw = gutterWidth()
        c.drawRect(scrollX.toFloat(), scrollY.toFloat(), scrollX + gw, (scrollY + height).toFloat(), gutterPaint)
        c.drawRect(scrollX + gw, scrollY.toFloat(), scrollX + gw + 1f, (scrollY + height).toFloat(), dividerPaint)
        val first = l.getLineForVertical(scrollY)
        val last = l.getLineForVertical(scrollY + height)
        val t = text
        for (i in first..last) {
            val st = l.getLineStart(i)
            if (st == 0 || (st <= t.length && t[st - 1] == '\n')) {
                var idx = java.util.Arrays.binarySearch(lineStarts, st)
                if (idx < 0) idx = -idx - 2
                c.drawText((idx + 1).toString(), scrollX + gw - context.dpf(6f), (l.getLineBaseline(i) + compoundPaddingTop).toFloat(), numPaint)
            }
        }
    }

    private fun scrollToOffset(off: Int) {
        val l = layout ?: return
        val line = l.getLineForOffset(off)
        val y = l.getLineTop(line)
        if (y < scrollY || y > scrollY + height - lineHeight * 2) scrollTo(scrollX, (y - height / 3).coerceAtLeast(0))
    }
}
