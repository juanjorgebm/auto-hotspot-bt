package com.controlbt.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.controlbt.hid.HidManager
import com.controlbt.hid.KeyMap

@Composable
fun KeyboardScreen() {
    var text by remember { mutableStateOf("") }
    var mods by remember { mutableIntStateOf(0) }

    fun tap(key: Int, extraMod: Int = 0) {
        HidManager.keyTap(mods or extraMod, key)
        mods = 0
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { new ->
                // Se envía al instante: lo nuevo se escribe y lo borrado se manda como Retroceso.
                val p = text.commonPrefixWith(new).length
                repeat(text.length - p) { HidManager.keyTap(0, KeyMap.BACKSPACE) }
                val added = new.substring(p)
                if (mods != 0 && added.isNotEmpty()) {
                    HidManager.typeText(added, mods)
                    mods = 0
                } else HidManager.typeText(added)
                text = if (new.length > 300) "" else new
            },
            modifier = Modifier.fillMaxWidth().height(130.dp),
            label = { Text("Escribe aquí: se teclea en la TV") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Send, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onSend = { HidManager.keyTap(0, KeyMap.ENTER) }),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = false, onClick = { text = "" }, label = { Text("Limpiar cuadro") })
            Text(
                "Para la ñ y las tildes elige la distribución del teclado en Ajustes.",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6),
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        Text("Atajos de computadora", style = MaterialTheme.typography.labelLarge)
        ShortcutGrid()

        Text("Teclas modificadoras (se aplican a la siguiente tecla)", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((name, bit) in listOf("Ctrl" to KeyMap.MOD_CTRL, "Alt" to KeyMap.MOD_ALT, "Shift" to KeyMap.MOD_SHIFT, "Win" to KeyMap.MOD_GUI)) {
                FilterChip(selected = mods and bit != 0, onClick = { mods = mods xor bit }, label = { Text(name) })
            }
        }

        val h = Modifier.height(56.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HoldButton(h.weight(1f), label = "Esc", onDown = { tap(KeyMap.ESC) })
            HoldButton(h.weight(1f), label = "Tab", onDown = { tap(KeyMap.TAB) })
            HoldButton(h.weight(1f), label = "Borrar", icon = Icons.AutoMirrored.Filled.Backspace, onDown = { tap(KeyMap.BACKSPACE) })
            HoldButton(h.weight(1f), label = "Enter", icon = Icons.AutoMirrored.Filled.KeyboardReturn, onDown = { tap(KeyMap.ENTER) })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HoldButton(h.weight(1f), label = "Inicio", onDown = { tap(KeyMap.HOME) })
            HoldButton(h.weight(1f), icon = Icons.Filled.KeyboardArrowUp, onDown = { tap(KeyMap.UP) })
            HoldButton(h.weight(1f), label = "Fin", onDown = { tap(KeyMap.END) })
            HoldButton(h.weight(1f), label = "Supr", onDown = { tap(KeyMap.DELETE) })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HoldButton(h.weight(1f), icon = Icons.Filled.KeyboardArrowLeft, onDown = { tap(KeyMap.LEFT) })
            HoldButton(h.weight(1f), icon = Icons.Filled.KeyboardArrowDown, onDown = { tap(KeyMap.DOWN) })
            HoldButton(h.weight(1f), icon = Icons.Filled.KeyboardArrowRight, onDown = { tap(KeyMap.RIGHT) })
            HoldButton(h.weight(1f), label = "Espacio", onDown = { tap(KeyMap.SPACE) })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HoldButton(h.weight(1f), label = "Re Pág", onDown = { tap(KeyMap.PAGE_UP) })
            HoldButton(h.weight(1f), label = "Av Pág", onDown = { tap(KeyMap.PAGE_DOWN) })
        }
        for (row in 0 until 3) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 1..4) {
                    val n = row * 4 + i
                    HoldButton(Modifier.height(48.dp).weight(1f), label = "F$n", fontSize = 14, onDown = { tap(KeyMap.f(n)) })
                }
            }
        }
    }
}
