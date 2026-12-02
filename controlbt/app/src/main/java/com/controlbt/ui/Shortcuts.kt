package com.controlbt.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.controlbt.hid.HidManager
import com.controlbt.hid.KeyMap

private const val C = KeyMap.MOD_CTRL
private const val A = KeyMap.MOD_ALT
private const val S = KeyMap.MOD_SHIFT
private const val W = KeyMap.MOD_GUI
private fun letter(c: Char) = 0x04 + (c - 'a')

/** Atajos de computadora (Windows, Mac con Ctrl, Linux y Chromebook). */
val shortcuts: List<Triple<String, Int, Int>> = listOf(
    Triple("Copiar", C, letter('c')),
    Triple("Pegar", C, letter('v')),
    Triple("Cortar", C, letter('x')),
    Triple("Deshacer", C, letter('z')),
    Triple("Rehacer", C, letter('y')),
    Triple("Todo", C, letter('a')),
    Triple("Buscar", C, letter('f')),
    Triple("Guardar", C, letter('s')),
    Triple("Alt+Tab", A, KeyMap.TAB),
    Triple("Win", W, 0),
    Triple("Escritorio", W, letter('d')),
    Triple("Alt+F4", A, KeyMap.f(4)),
    Triple("Ctrl+Alt+Supr", C or A, KeyMap.DELETE),
    Triple("Captura", W or S, letter('s')),
    Triple("Nueva pestaña", C, letter('t')),
    Triple("Cerrar pestaña", C, letter('w')),
)

@Composable
fun ShortcutGrid(items: List<Triple<String, Int, Int>> = shortcuts, perRow: Int = 4, height: Dp = 46.dp) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in items.chunked(perRow)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((label, mod, key) in row) {
                    HoldButton(Modifier.weight(1f).height(height), label = label, fontSize = 12,
                        onDown = { HidManager.keyTap(mod, key) })
                }
                repeat(perRow - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
