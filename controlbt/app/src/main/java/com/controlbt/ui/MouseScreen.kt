package com.controlbt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.controlbt.data.Settings
import com.controlbt.hid.HidManager
import com.controlbt.hid.KeyMap
import kotlin.math.abs

@Composable
fun MouseScreen() {
    var speed by remember { mutableFloatStateOf(1.6f) }
    val sp by rememberUpdatedState(speed)
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Touchpad: 1 dedo mueve, toque = clic, 2 dedos desplazan, toque con 2 dedos = clic derecho
            Box(
                Modifier.weight(1f).fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF1A2129))
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val first = awaitFirstDown(requireUnconsumed = false)
                            val start = first.uptimeMillis
                            var moved = 0f
                            var maxFingers = 1
                            var last: Offset? = first.position
                            var lastCount = 1
                            var end = start
                            while (true) {
                                val ev = awaitPointerEvent()
                                ev.changes.firstOrNull()?.let { end = it.uptimeMillis }
                                val down = ev.changes.filter { it.pressed }
                                if (down.isEmpty()) break
                                maxFingers = maxOf(maxFingers, down.size)
                                val center = Offset(down.map { it.position.x }.average().toFloat(), down.map { it.position.y }.average().toFloat())
                                if (down.size != lastCount) { last = center; lastCount = down.size }
                                val d = center - (last ?: center)
                                last = center
                                moved += abs(d.x) + abs(d.y)
                                if (down.size == 1) HidManager.mouseMove(d.x * sp, d.y * sp)
                                else HidManager.mouseScroll(-d.y / 18f, d.x / 18f)
                                ev.changes.forEach { it.consume() }
                            }
                            val elapsed = end - start
                            if (moved < 24f && elapsed < 300) { com.controlbt.data.Haptics.tap(); HidManager.mouseClick(if (maxFingers >= 2) 1 else 0) }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Touchpad\n\n1 dedo: mover · toque: clic\n2 dedos: desplazar · toque con 2: clic derecho",
                    color = Color(0xFF5D6B7A), style = MaterialTheme.typography.bodyMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            // Franja de desplazamiento
            Box(
                Modifier.width(48.dp).fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Idle)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val f = awaitFirstDown(requireUnconsumed = false)
                            var y = f.position.y
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == f.id } ?: break
                                if (!ch.pressed) break
                                HidManager.mouseScroll(-(ch.position.y - y) / 14f, 0f)
                                y = ch.position.y
                                ch.consume()
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { Text("⇕", color = Color(0xFF8A97A6)) }
        }
        Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HoldButton(Modifier.weight(2f).fillMaxHeight(), label = "Clic izq.",
                onDown = { HidManager.mouseButton(0, true) }, onUp = { HidManager.mouseButton(0, false) })
            HoldButton(Modifier.weight(1f).fillMaxHeight(), label = "Medio",
                onDown = { HidManager.mouseButton(2, true) }, onUp = { HidManager.mouseButton(2, false) })
            HoldButton(Modifier.weight(2f).fillMaxHeight(), label = "Clic der.",
                onDown = { HidManager.mouseButton(1, true) }, onUp = { HidManager.mouseButton(1, false) })
        }
        val air by Settings.airMouse.collectAsState()
        AirMouseEffect(air, speed / 1.6f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Mouse aéreo", style = MaterialTheme.typography.labelLarge)
                Text("Apunta con la parte de arriba del teléfono y gíralo para mover el puntero.",
                    style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6))
            }
            androidx.compose.material3.Switch(checked = air, onCheckedChange = { Settings.setAirMouse(it) })
        }
        QuickTyping()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Velocidad", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 8.dp))
            Slider(value = speed, onValueChange = { speed = it }, valueRange = 0.5f..4f, modifier = Modifier.weight(1f))
        }
    }
}

/** Escribir mientras se usa el mouse: cada letra se envía como una tecla física. */
@Composable
private fun QuickTyping() {
    var text by remember { mutableStateOf("") }
    androidx.compose.material3.OutlinedTextField(
        value = text,
        onValueChange = { new ->
            val p = text.commonPrefixWith(new).length
            repeat(text.length - p) { HidManager.keyTap(0, KeyMap.BACKSPACE) }
            HidManager.typeText(new.substring(p))
            text = if (new.length > 200) "" else new
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Toca aquí para escribir") },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            imeAction = androidx.compose.ui.text.input.ImeAction.Send, autoCorrectEnabled = false,
        ),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { HidManager.keyTap(0, KeyMap.ENTER); text = "" }),
    )
    val h = Modifier.height(44.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((label, key) in listOf("Esc" to KeyMap.ESC, "Tab" to KeyMap.TAB, "⌫" to KeyMap.BACKSPACE, "Enter" to KeyMap.ENTER,
            "←" to KeyMap.LEFT, "↑" to KeyMap.UP, "↓" to KeyMap.DOWN, "→" to KeyMap.RIGHT)) {
            HoldButton(h.weight(1f), label = label, fontSize = 13, onDown = { HidManager.keyTap(0, key) })
        }
    }
    ShortcutGrid(shortcuts.filter { it.first in setOf("Copiar", "Pegar", "Alt+Tab", "Win", "Deshacer", "Todo") }, perRow = 6, height = 40.dp)
}
