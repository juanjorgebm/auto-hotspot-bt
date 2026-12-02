package com.controlbt.hid

import java.text.Normalizer

/** Convierte caracteres a teclas HID con distribución de teclado de EE. UU. (la que usa Android TV por defecto). */
object KeyMap {
    const val MOD_CTRL = 0x01
    const val MOD_SHIFT = 0x02
    const val MOD_ALT = 0x04
    const val MOD_GUI = 0x08

    const val ENTER = 0x28
    const val ESC = 0x29
    const val BACKSPACE = 0x2A
    const val TAB = 0x2B
    const val SPACE = 0x2C
    const val DELETE = 0x4C
    const val HOME = 0x4A
    const val PAGE_UP = 0x4B
    const val END = 0x4D
    const val PAGE_DOWN = 0x4E
    const val RIGHT = 0x4F
    const val LEFT = 0x50
    const val DOWN = 0x51
    const val UP = 0x52
    fun f(n: Int) = 0x3A + (n - 1)   // F1..F12

    private val plain = "-=[]\\;'`,./"
    private val plainCodes = intArrayOf(0x2D, 0x2E, 0x2F, 0x30, 0x31, 0x33, 0x34, 0x35, 0x36, 0x37, 0x38)
    private val shifted = "_+{}|:\"~<>?"
    private val digitsShifted = ")!@#$%^&*("

    /** Devuelve (modificador, tecla) o null si no hay forma de escribirlo. */
    fun forChar(raw: Char): Pair<Int, Int>? {
        var c = raw
        if (c.code > 127) {
            if (c == '¿') c = '?' else if (c == '¡') c = '!'
            else {
                val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
                    .firstOrNull { it.code < 128 } ?: return null
                c = base
            }
        }
        return when (c) {
            in 'a'..'z' -> 0 to (0x04 + (c - 'a'))
            in 'A'..'Z' -> MOD_SHIFT to (0x04 + (c - 'A'))
            in '1'..'9' -> 0 to (0x1E + (c - '1'))
            '0' -> 0 to 0x27
            ' ' -> 0 to SPACE
            '\n' -> 0 to ENTER
            '\t' -> 0 to TAB
            else -> {
                val p = plain.indexOf(c)
                if (p >= 0) return 0 to plainCodes[p]
                val s = shifted.indexOf(c)
                if (s >= 0) return MOD_SHIFT to plainCodes[s]
                val d = digitsShifted.indexOf(c)
                if (d >= 0) return MOD_SHIFT to (if (d == 0) 0x27 else 0x1E + d - 1)
                null
            }
        }
    }
}
