package com.anvil.ide

import android.app.Dialog
import android.content.Context
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

val pal: Palette get() = Theme.cur

fun roundRect(ctx: Context, color: Int, radiusDp: Int, stroke: Int = 0): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = ctx.dpf(radiusDp.toFloat())
        if (stroke != 0) setStroke(ctx.dp(1), stroke)
    }

fun gradientRect(ctx: Context, c1: Int, c2: Int, radiusDp: Int): GradientDrawable =
    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2)).apply {
        cornerRadius = ctx.dpf(radiusDp.toFloat())
    }

fun label(ctx: Context, s: String, sp: Float = 14f, color: Int = pal.text, medium: Boolean = false): TextView =
    TextView(ctx).apply {
        text = s
        textSize = sp
        setTextColor(color)
        if (medium) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

fun mono(ctx: Context, s: String = "", sp: Float = 13f, color: Int = pal.text): TextView =
    TextView(ctx).apply {
        text = s
        textSize = sp
        setTextColor(color)
        typeface = Typeface.MONOSPACE
    }

/** Filled (accent) or soft button. */
fun pill(ctx: Context, text: String, filled: Boolean = true, onClick: () -> Unit): TextView =
    TextView(ctx).apply {
        this.text = text
        gravity = Gravity.CENTER
        textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(if (filled) Color.WHITE else pal.accent)
        setPadding(ctx.dp(16), ctx.dp(10), ctx.dp(16), ctx.dp(10))
        background = if (filled) gradientRect(ctx, pal.accent, pal.accent2, 12) else roundRect(ctx, Theme.alpha(pal.accent, 0x2A), 12)
        isClickable = true
        setOnClickListener { onClick() }
        pressFx()
    }

fun field(ctx: Context, hintText: String, password: Boolean = false, mono: Boolean = false): EditText =
    EditText(ctx).apply {
        hint = hintText
        setHintTextColor(pal.sub)
        setTextColor(pal.text)
        textSize = 15f
        if (mono) typeface = Typeface.MONOSPACE
        background = roundRect(ctx, pal.panel2, 10, pal.hair)
        setPadding(ctx.dp(12), ctx.dp(10), ctx.dp(12), ctx.dp(10))
        setSingleLine(true)
        inputType = if (password) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    }

fun card(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
    orientation = LinearLayout.VERTICAL
    background = roundRect(ctx, pal.panel, 14, pal.hair)
    setPadding(ctx.dp(14), ctx.dp(12), ctx.dp(14), ctx.dp(14))
}

fun lp(w: Int, h: Int, weight: Float = 0f, l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0): LinearLayout.LayoutParams =
    LinearLayout.LayoutParams(w, h, weight).apply { setMargins(l, t, r, b) }

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun View.pressFx() {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(80).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
        }
        false
    }
}

fun View.hideKeyboard() {
    try { context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0) } catch (e: Exception) { }
}

fun View.showKeyboard() {
    try { context.getSystemService(InputMethodManager::class.java)?.showSoftInput(this, 0) } catch (e: Exception) { }
}

/** Reports the system bar / keyboard space left around the content, so the UI can pad itself. */
fun View.watchInsets(cb: (Int, Int, Int, Int) -> Unit) {
    setOnApplyWindowInsetsListener { _, ins ->
        if (Build.VERSION.SDK_INT >= 30) {
            val b = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
            cb(b.left, b.top, b.right, b.bottom)
        } else {
            @Suppress("DEPRECATION")
            cb(ins.systemWindowInsetLeft, ins.systemWindowInsetTop, ins.systemWindowInsetRight, ins.systemWindowInsetBottom)
        }
        ins
    }
    requestApplyInsets()
}

/** Small line icons drawn with the canvas (no image files). */
object Ic {
    const val FOLDER = 1; const val CODE = 2; const val TERMINAL = 3; const val GLOBE = 4; const val BRANCH = 5
    const val GEAR = 6; const val PLAY = 7; const val FORMAT = 8; const val SAVE = 9; const val PLUS = 10
    const val MORE = 11; const val CLOSE = 12; const val REFRESH = 13; const val FILE = 14; const val CHEVRON_R = 15
    const val CHEVRON_D = 16; const val UPLOAD = 17; const val DOWNLOAD = 18; const val TRASH = 19; const val SPLIT = 20
    const val BACK = 21; const val UNDO = 22; const val REDO = 23; const val SEARCH = 24; const val LINK = 25
    const val CHECK = 26; const val PUZZLE = 27; const val FOLDER_OPEN = 28
}

class IconView(ctx: Context, var kind: Int, var tint: Int = pal.sub, private val sizeDp: Int = 22) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    fun set(kind: Int, tint: Int) { this.kind = kind; this.tint = tint; invalidate() }

    override fun onMeasure(w: Int, h: Int) {
        val s = context.dp(sizeDp)
        setMeasuredDimension(s, s)
    }

    override fun onDraw(c: Canvas) {
        val s = minOf(width, height) / 24f
        p.color = tint
        p.strokeWidth = 2f * s
        p.style = Paint.Style.STROKE
        c.save()
        c.translate((width - 24 * s) / 2f, (height - 24 * s) / 2f)
        c.scale(s, s)
        p.strokeWidth = 2f
        path.reset()
        when (kind) {
            Ic.FOLDER, Ic.FOLDER_OPEN -> {
                path.moveTo(3f, 7f); path.lineTo(3f, 18f); path.quadTo(3f, 19f, 4f, 19f); path.lineTo(20f, 19f)
                path.quadTo(21f, 19f, 21f, 18f); path.lineTo(21f, 9f); path.quadTo(21f, 8f, 20f, 8f)
                path.lineTo(12f, 8f); path.lineTo(10f, 5.5f); path.lineTo(4f, 5.5f); path.quadTo(3f, 5.5f, 3f, 6.5f); path.close()
                c.drawPath(path, p)
            }
            Ic.CODE -> {
                path.moveTo(8f, 7f); path.lineTo(3f, 12f); path.lineTo(8f, 17f)
                path.moveTo(16f, 7f); path.lineTo(21f, 12f); path.lineTo(16f, 17f)
                path.moveTo(13.5f, 5f); path.lineTo(10.5f, 19f)
                c.drawPath(path, p)
            }
            Ic.TERMINAL -> {
                c.drawRoundRect(3f, 4f, 21f, 20f, 3f, 3f, p)
                path.moveTo(7f, 9f); path.lineTo(11f, 12f); path.lineTo(7f, 15f)
                path.moveTo(13f, 15f); path.lineTo(17f, 15f)
                c.drawPath(path, p)
            }
            Ic.GLOBE -> {
                c.drawCircle(12f, 12f, 9f, p)
                c.drawLine(3f, 12f, 21f, 12f, p)
                c.drawOval(7.5f, 3f, 16.5f, 21f, p)
            }
            Ic.BRANCH -> {
                c.drawCircle(6f, 5.5f, 2.2f, p); c.drawCircle(6f, 18.5f, 2.2f, p); c.drawCircle(18f, 8f, 2.2f, p)
                c.drawLine(6f, 7.7f, 6f, 16.3f, p)
                path.moveTo(18f, 10.2f); path.quadTo(18f, 14f, 12f, 14f); path.quadTo(6f, 14f, 6f, 16.3f)
                c.drawPath(path, p)
            }
            Ic.GEAR -> {
                c.drawCircle(12f, 12f, 3.2f, p)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val x1 = (12 + Math.cos(a) * 6.2).toFloat(); val y1 = (12 + Math.sin(a) * 6.2).toFloat()
                    val x2 = (12 + Math.cos(a) * 9).toFloat(); val y2 = (12 + Math.sin(a) * 9).toFloat()
                    c.drawLine(x1, y1, x2, y2, p)
                }
                c.drawCircle(12f, 12f, 6.2f, p)
            }
            Ic.PLAY -> {
                p.style = Paint.Style.FILL
                path.moveTo(7f, 4.5f); path.lineTo(19f, 12f); path.lineTo(7f, 19.5f); path.close()
                c.drawPath(path, p)
            }
            Ic.FORMAT -> {
                c.drawLine(4f, 6f, 20f, 6f, p); c.drawLine(4f, 11f, 14f, 11f, p)
                c.drawLine(4f, 16f, 20f, 16f, p); c.drawLine(4f, 21f, 12f, 21f, p)
            }
            Ic.SAVE -> {
                path.moveTo(5f, 4f); path.lineTo(16f, 4f); path.lineTo(20f, 8f); path.lineTo(20f, 19f)
                path.quadTo(20f, 20f, 19f, 20f); path.lineTo(5f, 20f); path.quadTo(4f, 20f, 4f, 19f); path.lineTo(4f, 5f)
                path.quadTo(4f, 4f, 5f, 4f); path.close()
                c.drawPath(path, p)
                c.drawRect(8f, 4f, 15f, 9f, p); c.drawRect(8f, 14f, 16f, 20f, p)
            }
            Ic.PLUS -> { c.drawLine(12f, 5f, 12f, 19f, p); c.drawLine(5f, 12f, 19f, 12f, p) }
            Ic.MORE -> {
                p.style = Paint.Style.FILL
                c.drawCircle(12f, 5f, 2f, p); c.drawCircle(12f, 12f, 2f, p); c.drawCircle(12f, 19f, 2f, p)
            }
            Ic.CLOSE -> { c.drawLine(6f, 6f, 18f, 18f, p); c.drawLine(18f, 6f, 6f, 18f, p) }
            Ic.REFRESH -> {
                c.drawArc(5f, 5f, 19f, 19f, -40f, 290f, false, p)
                path.moveTo(15.5f, 3.5f); path.lineTo(19f, 6.5f); path.lineTo(15f, 8.5f)
                c.drawPath(path, p)
            }
            Ic.FILE -> {
                path.moveTo(6f, 3f); path.lineTo(14f, 3f); path.lineTo(19f, 8f); path.lineTo(19f, 20f)
                path.quadTo(19f, 21f, 18f, 21f); path.lineTo(6f, 21f); path.quadTo(5f, 21f, 5f, 20f); path.lineTo(5f, 4f)
                path.quadTo(5f, 3f, 6f, 3f); path.close()
                c.drawPath(path, p)
                path.reset(); path.moveTo(14f, 3f); path.lineTo(14f, 8f); path.lineTo(19f, 8f)
                c.drawPath(path, p)
            }
            Ic.CHEVRON_R -> { path.moveTo(9f, 5f); path.lineTo(16f, 12f); path.lineTo(9f, 19f); c.drawPath(path, p) }
            Ic.CHEVRON_D -> { path.moveTo(5f, 9f); path.lineTo(12f, 16f); path.lineTo(19f, 9f); c.drawPath(path, p) }
            Ic.UPLOAD -> {
                c.drawLine(12f, 16f, 12f, 4f, p)
                path.moveTo(6.5f, 9f); path.lineTo(12f, 3.5f); path.lineTo(17.5f, 9f); c.drawPath(path, p)
                path.reset(); path.moveTo(4f, 15f); path.lineTo(4f, 20f); path.lineTo(20f, 20f); path.lineTo(20f, 15f); c.drawPath(path, p)
            }
            Ic.DOWNLOAD -> {
                c.drawLine(12f, 3f, 12f, 15f, p)
                path.moveTo(6.5f, 10f); path.lineTo(12f, 15.5f); path.lineTo(17.5f, 10f); c.drawPath(path, p)
                path.reset(); path.moveTo(4f, 15f); path.lineTo(4f, 20f); path.lineTo(20f, 20f); path.lineTo(20f, 15f); c.drawPath(path, p)
            }
            Ic.TRASH -> {
                c.drawLine(4f, 7f, 20f, 7f, p)
                path.moveTo(6f, 7f); path.lineTo(7f, 20f); path.lineTo(17f, 20f); path.lineTo(18f, 7f); c.drawPath(path, p)
                path.reset(); path.moveTo(9f, 7f); path.lineTo(9f, 4f); path.lineTo(15f, 4f); path.lineTo(15f, 7f); c.drawPath(path, p)
            }
            Ic.SPLIT -> {
                c.drawRoundRect(3f, 4f, 21f, 20f, 3f, 3f, p); c.drawLine(3f, 12f, 21f, 12f, p)
            }
            Ic.BACK -> { path.moveTo(15f, 5f); path.lineTo(8f, 12f); path.lineTo(15f, 19f); c.drawPath(path, p) }
            Ic.UNDO -> {
                path.moveTo(9f, 6f); path.lineTo(4f, 11f); path.lineTo(9f, 16f); c.drawPath(path, p)
                path.reset(); path.moveTo(4f, 11f); path.lineTo(14f, 11f); path.quadTo(20f, 11f, 20f, 17f); c.drawPath(path, p)
            }
            Ic.REDO -> {
                path.moveTo(15f, 6f); path.lineTo(20f, 11f); path.lineTo(15f, 16f); c.drawPath(path, p)
                path.reset(); path.moveTo(20f, 11f); path.lineTo(10f, 11f); path.quadTo(4f, 11f, 4f, 17f); c.drawPath(path, p)
            }
            Ic.SEARCH -> { c.drawCircle(10.5f, 10.5f, 6f, p); c.drawLine(15f, 15f, 20f, 20f, p) }
            Ic.LINK -> {
                c.drawRoundRect(3f, 9f, 13f, 15f, 3f, 3f, p); c.drawRoundRect(11f, 9f, 21f, 15f, 3f, 3f, p)
            }
            Ic.CHECK -> { path.moveTo(5f, 12.5f); path.lineTo(10f, 17.5f); path.lineTo(19f, 7f); c.drawPath(path, p) }
            Ic.PUZZLE -> {
                path.moveTo(4f, 8f); path.lineTo(9f, 8f); path.quadTo(9f, 4f, 12f, 4f); path.quadTo(15f, 4f, 15f, 8f)
                path.lineTo(20f, 8f); path.lineTo(20f, 20f); path.lineTo(4f, 20f); path.close()
                c.drawPath(path, p)
            }
        }
        c.restore()
    }
}

fun iconBtn(ctx: Context, kind: Int, tint: Int = pal.text, sizeDp: Int = 22, padDp: Int = 10, onClick: () -> Unit): IconView =
    IconView(ctx, kind, tint, sizeDp).apply {
        setPadding(ctx.dp(padDp), ctx.dp(padDp), ctx.dp(padDp), ctx.dp(padDp))
        isClickable = true
        setOnClickListener { onClick() }
        pressFx()
    }

/** Themed dialogs (no system dialog look). */
object Dialogs {
    private fun base(ctx: Context, title: String, content: View, buttons: List<View>): Dialog {
        val d = Dialog(ctx)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = roundRect(ctx, pal.panel, 18, pal.hair)
            setPadding(ctx.dp(18), ctx.dp(16), ctx.dp(18), ctx.dp(14))
        }
        if (title.isNotEmpty()) box.addView(label(ctx, title, 17f, pal.text, true), lp(MATCH, WRAP, b = ctx.dp(10)))
        box.addView(content, lp(MATCH, WRAP))
        if (buttons.isNotEmpty()) {
            val row = LinearLayout(ctx).apply { gravity = Gravity.END }
            buttons.forEach { row.addView(it, lp(WRAP, WRAP, l = ctx.dp(8))) }
            box.addView(row, lp(MATCH, WRAP, t = ctx.dp(14)))
        }
        d.setContentView(box)
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout((ctx.resources.displayMetrics.widthPixels * 0.9f).toInt().coerceAtMost(ctx.dp(520)), WRAP)
            setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        return d
    }

    fun message(ctx: Context, title: String, body: String, okText: String = T.s("ok")) {
        lateinit var d: Dialog
        val tv = label(ctx, body, 14f, pal.sub).apply { setTextIsSelectable(true) }
        val sv = ScrollView(ctx).apply { addView(tv) }
        d = base(ctx, title, sv, listOf(pill(ctx, okText) { d.dismiss() }))
        d.show()
    }

    fun confirm(ctx: Context, title: String, body: String, okText: String = T.s("ok"), danger: Boolean = false, onOk: () -> Unit) {
        lateinit var d: Dialog
        val ok = pill(ctx, okText) { d.dismiss(); onOk() }
        if (danger) ok.background = roundRect(ctx, pal.bad, 12)
        d = base(ctx, title, label(ctx, body, 14f, pal.sub), listOf(pill(ctx, T.s("cancel"), false) { d.dismiss() }, ok))
        d.show()
    }

    fun prompt(ctx: Context, title: String, hint: String, initial: String = "", okText: String = T.s("ok"), password: Boolean = false, onOk: (String) -> Unit) {
        lateinit var d: Dialog
        val f = field(ctx, hint, password).apply { setText(initial); setSelection(initial.length) }
        val go = { val v = f.text.toString().trim(); d.dismiss(); if (v.isNotEmpty()) onOk(v) }
        f.setOnEditorActionListener { _, _, _ -> go(); true }
        d = base(ctx, title, f, listOf(pill(ctx, T.s("cancel"), false) { d.dismiss() }, pill(ctx, okText) { go() }))
        d.show()
        f.requestFocus()
    }

    /** A list of choices; [selected] gets an accent mark. */
    fun choose(ctx: Context, title: String, items: List<String>, selected: Int = -1, onPick: (Int) -> Unit) {
        lateinit var d: Dialog
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        items.forEachIndexed { i, s ->
            val row = label(ctx, s, 15f, if (i == selected) pal.accent else pal.text, i == selected).apply {
                setPadding(ctx.dp(8), ctx.dp(12), ctx.dp(8), ctx.dp(12))
                isClickable = true
                setOnClickListener { d.dismiss(); onPick(i) }
            }
            col.addView(row, lp(MATCH, WRAP))
        }
        val sv = ScrollView(ctx).apply { addView(col) }
        d = base(ctx, title, sv, listOf(pill(ctx, T.s("cancel"), false) { d.dismiss() }))
        d.show()
    }

    /** Free-form content with a single close button. */
    fun custom(ctx: Context, title: String, content: View, vararg extra: Pair<String, (Dialog) -> Unit>): Dialog {
        lateinit var d: Dialog
        val btns = ArrayList<View>()
        btns.add(pill(ctx, T.s("close"), false) { d.dismiss() })
        extra.forEach { (t, f) -> btns.add(pill(ctx, t) { f(d) }) }
        d = base(ctx, title, content, btns)
        d.show()
        return d
    }
}
