package com.controlbt.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.controlbt.hid.Consumer
import com.controlbt.hid.HidManager
import com.controlbt.hid.KeyMap

@Composable
private fun RowScopeButton(modifier: Modifier, label: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, usage: Int, color: Color = Idle) =
    HoldButton(
        modifier = modifier.height(64.dp),
        label = label, icon = icon, color = color,
        onDown = { HidManager.consumerDown(usage) },
        onUp = { HidManager.consumerUp() },
    )

@Composable
fun TvScreen() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RowScopeButton(Modifier.weight(1f), "Apagar", Icons.Filled.PowerSettingsNew, Consumer.POWER, Color(0xFF5A2630))
            RowScopeButton(Modifier.weight(1f), "Buscar", Icons.Filled.Mic, Consumer.SEARCH)
            RowScopeButton(Modifier.weight(1f), "Menú", Icons.Filled.Menu, Consumer.MENU)
        }

        // Cruceta con OK en el centro (flechas del teclado + Enter: Android TV las entiende como D-pad)
        val pad = 260.dp
        val btn = 82.dp
        Box(Modifier.size(pad)) {
            HoldButton(Modifier.size(pad).align(Alignment.Center), shape = CircleShape, color = Color(0xFF1A2129), vibrate = false, onDown = {})
            fun arrow(key: Int) = Pair({ HidManager.keyDown(key) }, { HidManager.keyUp() })
            val items = listOf(
                Triple(Alignment.TopCenter, Icons.Filled.KeyboardArrowUp, KeyMap.UP),
                Triple(Alignment.BottomCenter, Icons.Filled.KeyboardArrowDown, KeyMap.DOWN),
                Triple(Alignment.CenterStart, Icons.Filled.KeyboardArrowLeft, KeyMap.LEFT),
                Triple(Alignment.CenterEnd, Icons.Filled.KeyboardArrowRight, KeyMap.RIGHT),
            )
            for ((align, icon, key) in items) {
                val (d, u) = arrow(key)
                HoldButton(
                    Modifier.size(btn).align(align).padding(6.dp),
                    icon = icon, shape = CircleShape, onDown = d, onUp = u,
                )
            }
            HoldButton(
                Modifier.size(96.dp).align(Alignment.Center),
                label = "OK", shape = CircleShape, color = Color(0xFF2E3A47), fontSize = 20,
                onDown = { HidManager.keyDown(KeyMap.ENTER) }, onUp = { HidManager.keyUp() },
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RowScopeButton(Modifier.weight(1f), "Atrás", Icons.AutoMirrored.Filled.ArrowBack, Consumer.BACK)
            RowScopeButton(Modifier.weight(1f), "Inicio", Icons.Filled.Home, Consumer.HOME)
            RowScopeButton(Modifier.weight(1f), "Play/Pausa", Icons.Filled.PlayArrow, Consumer.PLAY_PAUSE)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RowScopeButton(Modifier.weight(1f), "Vol −", Icons.Filled.Remove, Consumer.VOL_DOWN)
            RowScopeButton(Modifier.weight(1f), "Silencio", Icons.AutoMirrored.Filled.VolumeOff, Consumer.MUTE)
            RowScopeButton(Modifier.weight(1f), "Vol +", Icons.Filled.Add, Consumer.VOL_UP)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RowScopeButton(Modifier.weight(1f), "Anterior", Icons.Filled.SkipPrevious, Consumer.PREVIOUS)
            RowScopeButton(Modifier.weight(1f), "Atrasar", Icons.Filled.FastRewind, Consumer.REWIND)
            RowScopeButton(Modifier.weight(1f), "Adelantar", Icons.Filled.FastForward, Consumer.FAST_FORWARD)
            RowScopeButton(Modifier.weight(1f), "Siguiente", Icons.Filled.SkipNext, Consumer.NEXT)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RowScopeButton(Modifier.weight(1f), "Canal −", null, Consumer.CHANNEL_DOWN)
            RowScopeButton(Modifier.weight(1f), "Canal +", null, Consumer.CHANNEL_UP)
        }
        Text("Números", style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        fun digit(n: Int) = if (n == 0) 0x27 else 0x1E + n - 1
        val keypad = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "OK"))
        for (row in keypad) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (k in row) {
                    val code = when (k) {
                        "⌫" -> KeyMap.BACKSPACE
                        "OK" -> KeyMap.ENTER
                        else -> digit(k.toInt())
                    }
                    HoldButton(
                        Modifier.weight(1f).height(60.dp), label = k, fontSize = 22,
                        color = if (k == "⌫" || k == "OK") Color(0xFF2E3A47) else Idle,
                        onDown = { HidManager.keyDown(code) }, onUp = { HidManager.keyUp() },
                    )
                }
            }
        }
        Text(
            "Mantén apretada una flecha para avanzar rápido.",
            style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6),
        )
        Spacer(Modifier.height(8.dp))
    }
}
