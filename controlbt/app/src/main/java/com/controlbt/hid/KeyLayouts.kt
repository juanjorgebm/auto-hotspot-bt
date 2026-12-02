package com.controlbt.hid

import java.text.Normalizer

/**
 * Distribuciones de teclado. El aparato que recibe (tablet, TV, PC) debe tener configurada la misma
 * distribución para su teclado físico; así salen bien la ñ, las tildes, ¿, ¡ y @.
 */
object KeyLayouts {
    const val US = "us"
    const val LATAM = "latam"
    const val ES = "es"

    val names = listOf(US to "Inglés (EE. UU.)", LATAM to "Español (Latinoamérica)", ES to "Español (España)")

    private const val S = KeyMap.MOD_SHIFT
    private const val G = 0x40   // AltGr (Alt derecho)

    private const val K_MINUS = 0x2D
    private const val K_EQUAL = 0x2E
    private const val K_LBRACKET = 0x2F
    private const val K_RBRACKET = 0x30
    private const val K_BACKSLASH = 0x31
    private const val K_SEMICOLON = 0x33
    private const val K_QUOTE = 0x34
    private const val K_GRAVE = 0x35
    private const val K_COMMA = 0x36
    private const val K_DOT = 0x37
    private const val K_SLASH = 0x38
    private const val K_102ND = 0x64   // tecla < > junto a la Z (teclados ISO)

    private fun digit(n: Int) = if (n == 0) 0x27 else 0x1E + n - 1
    private fun letter(c: Char) = 0x04 + (c.lowercaseChar() - 'a')

    private val latam: Map<Char, Pair<Int, Int>> = buildMap {
        put('!', S to digit(1)); put('"', S to digit(2)); put('#', S to digit(3)); put('$', S to digit(4))
        put('%', S to digit(5)); put('&', S to digit(6)); put('/', S to digit(7)); put('(', S to digit(8))
        put(')', S to digit(9)); put('=', S to digit(0))
        put('@', G to letter('q'))
        put('\'', 0 to K_MINUS); put('?', S to K_MINUS); put('\\', G to K_MINUS)
        put('¿', 0 to K_EQUAL); put('¡', S to K_EQUAL)
        put('+', 0 to K_RBRACKET); put('*', S to K_RBRACKET); put('~', G to K_RBRACKET)
        put('ñ', 0 to K_SEMICOLON); put('Ñ', S to K_SEMICOLON)
        put('{', 0 to K_QUOTE); put('[', S to K_QUOTE); put('^', G to K_QUOTE)
        put('}', 0 to K_BACKSLASH); put(']', S to K_BACKSLASH); put('`', G to K_BACKSLASH)
        put('|', 0 to K_GRAVE); put('°', S to K_GRAVE); put('¬', G to K_GRAVE)
        put(',', 0 to K_COMMA); put(';', S to K_COMMA)
        put('.', 0 to K_DOT); put(':', S to K_DOT)
        put('-', 0 to K_SLASH); put('_', S to K_SLASH)
        put('<', 0 to K_102ND); put('>', S to K_102ND)
    }
    // Tecla muerta para tildes en Latinoamérica: ´ (sin Shift) y ¨ (con Shift) en la tecla [.
    private val latamAcute = 0 to K_LBRACKET
    private val latamDiaeresis = S to K_LBRACKET

    private val es: Map<Char, Pair<Int, Int>> = buildMap {
        put('!', S to digit(1)); put('"', S to digit(2)); put('·', S to digit(3)); put('$', S to digit(4))
        put('%', S to digit(5)); put('&', S to digit(6)); put('/', S to digit(7)); put('(', S to digit(8))
        put(')', S to digit(9)); put('=', S to digit(0))
        put('|', G to digit(1)); put('@', G to digit(2)); put('#', G to digit(3)); put('~', G to digit(4)); put('€', G to letter('e'))
        put('\'', 0 to K_MINUS); put('?', S to K_MINUS)
        put('¡', 0 to K_EQUAL); put('¿', S to K_EQUAL)
        put('[', G to K_LBRACKET)
        put('+', 0 to K_RBRACKET); put('*', S to K_RBRACKET); put(']', G to K_RBRACKET)
        put('ñ', 0 to K_SEMICOLON); put('Ñ', S to K_SEMICOLON)
        put('{', G to K_QUOTE)
        put('ç', 0 to K_BACKSLASH); put('Ç', S to K_BACKSLASH); put('}', G to K_BACKSLASH)
        put('º', 0 to K_GRAVE); put('ª', S to K_GRAVE); put('\\', G to K_GRAVE)
        put(',', 0 to K_COMMA); put(';', S to K_COMMA)
        put('.', 0 to K_DOT); put(':', S to K_DOT)
        put('-', 0 to K_SLASH); put('_', S to K_SLASH)
        put('<', 0 to K_102ND); put('>', S to K_102ND)
    }
    // España: ´ y ¨ en la tecla ' (junto a la ñ); ` y ^ en la tecla [.
    private val esAcute = 0 to K_QUOTE
    private val esDiaeresis = S to K_QUOTE

    /** Teclas a pulsar (en orden) para escribir el carácter, o lista vacía si no se puede. */
    fun taps(c: Char, layout: String): List<Pair<Int, Int>> {
        if (layout == US) return listOfNotNull(KeyMap.forChar(c))
        // Comunes a ambas distribuciones en español
        when (c) {
            in 'a'..'z' -> return listOf(0 to letter(c))
            in 'A'..'Z' -> return listOf(S to letter(c))
            in '0'..'9' -> return listOf(0 to digit(c - '0'))
            ' ' -> return listOf(0 to KeyMap.SPACE)
            '\n' -> return listOf(0 to KeyMap.ENTER)
            '\t' -> return listOf(0 to KeyMap.TAB)
        }
        val table = if (layout == ES) es else latam
        table[c]?.let { return listOf(it) }
        // Vocales con tilde o diéresis: tecla muerta + vocal
        val nfd = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
        if (nfd.length == 2 && nfd[0] in "aeiouAEIOU") {
            val base = nfd[0]
            val vowel = (if (base.isUpperCase()) S else 0) to letter(base)
            val dead = when (nfd[1]) {
                '́' -> if (layout == ES) esAcute else latamAcute
                '̈' -> if (layout == ES) esDiaeresis else latamDiaeresis
                else -> null
            }
            return if (dead != null) listOf(dead, vowel) else listOf(vowel)
        }
        // Si no está en la tabla, quitamos acentos y probamos otra vez.
        val plain = nfd.firstOrNull { it.code < 128 } ?: return emptyList()
        return if (plain != c) taps(plain, layout) else emptyList()
    }
}
