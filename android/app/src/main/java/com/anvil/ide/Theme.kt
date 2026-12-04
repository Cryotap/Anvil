package com.anvil.ide

import android.graphics.Color

/** Colours for the whole app. Dark is the default. Changing the theme recreates the activity. */
class Palette(
    val dark: Boolean,
    val bg: Int, val panel: Int, val panel2: Int, val text: Int, val sub: Int,
    val accent: Int, val accent2: Int, val good: Int, val warn: Int, val bad: Int, val hair: Int,
    val edBg: Int, val edGutter: Int, val edGutterText: Int, val edLine: Int, val edSel: Int, val edCaret: Int,
    /** Index = token kind from the Rust core (1 keyword, 2 type, 3 string, 4 number, 5 comment, 6 function,
     *  7 property, 8 tag, 9 attribute, 10 meta/annotation, 11 constant/builtin, 12 variable, 13 heading, 14 emphasis). */
    val syn: IntArray,
)

object Theme {
    private fun c(v: Long) = v.toInt()

    val DARK = Palette(
        true,
        bg = c(0xFF0D1117), panel = c(0xFF161B22), panel2 = c(0xFF1F2630), text = c(0xFFE6EDF3), sub = c(0xFF8B949E),
        accent = c(0xFFFF8A3D), accent2 = c(0xFFFF5E62), good = c(0xFF3FB950), warn = c(0xFFD29922), bad = c(0xFFF85149),
        hair = 0x24FFFFFF,
        edBg = c(0xFF0D1117), edGutter = c(0xFF0D1117), edGutterText = c(0xFF4C5563), edLine = 0x14FFFFFF,
        edSel = 0x554C9AFF, edCaret = c(0xFFFF8A3D),
        syn = intArrayOf(
            c(0xFFE6EDF3), c(0xFFFF7B72), c(0xFFFFA657), c(0xFFA5D6FF), c(0xFF79C0FF), c(0xFF8B949E),
            c(0xFFD2A8FF), c(0xFF7EE787), c(0xFF7EE787), c(0xFF79C0FF), c(0xFFE3B341), c(0xFF79C0FF),
            c(0xFFFFA657), c(0xFF58A6FF), c(0xFFE3B341),
        ),
    )

    val LIGHT = Palette(
        false,
        bg = c(0xFFFFFFFF), panel = c(0xFFF6F8FA), panel2 = c(0xFFEAEEF2), text = c(0xFF1F2328), sub = c(0xFF656D76),
        accent = c(0xFFE8590C), accent2 = c(0xFFD6336C), good = c(0xFF1A7F37), warn = c(0xFF9A6700), bad = c(0xFFCF222E),
        hair = 0x24000000,
        edBg = c(0xFFFFFFFF), edGutter = c(0xFFFFFFFF), edGutterText = c(0xFF9AA4AF), edLine = 0x0F000000,
        edSel = 0x550969DA, edCaret = c(0xFFE8590C),
        syn = intArrayOf(
            c(0xFF1F2328), c(0xFFCF222E), c(0xFF953800), c(0xFF0A3069), c(0xFF0550AE), c(0xFF6E7781),
            c(0xFF8250DF), c(0xFF116329), c(0xFF116329), c(0xFF0550AE), c(0xFF9A6700), c(0xFF0550AE),
            c(0xFF953800), c(0xFF0550AE), c(0xFF9A6700),
        ),
    )

    var cur: Palette = DARK
        private set

    fun set(name: String) { cur = if (name == "light") LIGHT else DARK }

    fun alpha(color: Int, a: Int): Int = Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
}
