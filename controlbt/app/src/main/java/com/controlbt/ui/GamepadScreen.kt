package com.controlbt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.controlbt.data.CtlPos
import com.controlbt.data.DefaultLayout
import com.controlbt.data.GamepadProfile
import com.controlbt.data.Settings
import com.controlbt.hid.HidManager
import com.controlbt.hid.Pad
import kotlin.math.roundToInt

@Composable
private fun PadBtn(modifier: Modifier, label: String, button: Int, color: Color = Idle, shape: Shape = RoundedCornerShape(14.dp)) =
    HoldButton(
        modifier, label = label, color = color, shape = shape, vibrate = true,
        onDown = { HidManager.padButton(button, true) },
        onUp = { HidManager.padButton(button, false) },
    )

@Composable
private fun FaceButtons(profile: GamepadProfile, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val b = minOf(maxWidth, maxHeight) * 0.36f
        val l = profile.face
        val c = profile.faceColors
        PadBtn(Modifier.size(b).align(Alignment.BottomCenter), l[0], Pad.A, c[0], CircleShape)
        PadBtn(Modifier.size(b).align(Alignment.CenterEnd), l[1], Pad.B, c[1], CircleShape)
        PadBtn(Modifier.size(b).align(Alignment.CenterStart), l[2], Pad.X, c[2], CircleShape)
        PadBtn(Modifier.size(b).align(Alignment.TopCenter), l[3], Pad.Y, c[3], CircleShape)
    }
}

@Composable
private fun Control(id: String, p: GamepadProfile, m: Modifier, analog: Boolean) {
    when (id) {
        "l1" -> PadBtn(m, p.l1, Pad.L1)
        "r1" -> PadBtn(m, p.r1, Pad.R1)
        "l2" -> if (analog) AnalogTrigger(m, p.l2) { HidManager.padTrigger(false, it) } else PadBtn(m, p.l2, Pad.L2)
        "r2" -> if (analog) AnalogTrigger(m, p.r2) { HidManager.padTrigger(true, it) } else PadBtn(m, p.r2, Pad.R2)
        "select" -> PadBtn(m, p.select, Pad.SELECT)
        "start" -> PadBtn(m, p.start, Pad.START)
        "home" -> PadBtn(m, p.home, Pad.MODE, shape = CircleShape)
        "l3" -> PadBtn(m, p.l3, Pad.L3)
        "r3" -> PadBtn(m, p.r3, Pad.R3)
        "lstick" -> Joystick(m, vibrate = true) { x, y -> HidManager.padStick(false, x, y) }
        "rstick" -> Joystick(m, vibrate = true) { x, y -> HidManager.padStick(true, x, y) }
        "dpad" -> DPad(m, vibrate = true) { HidManager.padHat(it) }
        "face" -> FaceButtons(p, m)
    }
}

@Composable
fun GamepadScreen() {
    DisposableEffect(Unit) { onDispose { HidManager.padReset() } }
    val profile by Settings.profile.collectAsState()
    val saved by Settings.layout.collectAsState()
    var editing by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf(saved) }
    val density = LocalDensity.current
    val pcMode by Settings.pcMode.collectAsState()
    val analog by Settings.analogTriggers.collectAsState()
    val steering by Settings.steering.collectAsState()
    val steerAngle by Settings.steerAngle.collectAsState()
    val layoutName by Settings.currentLayout.collectAsState()
    val layoutNames by Settings.layoutNames.collectAsState()
    var calibrate by remember { mutableStateOf(0) }
    var layoutMenu by remember { mutableStateOf(false) }
    var askName by remember { mutableStateOf(false) }
    SteeringEffect(enabled = steering && !pcMode, maxDegrees = steerAngle, calibrateKey = calibrate)
    if (pcMode) {
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("El gamepad está apagado porque elegiste el modo \"Computadora y escritorio remoto\".",
                style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text("Cámbialo a \"Completo\" en Ajustes y vuelve a emparejar el teléfono en el otro aparato.",
                style = MaterialTheme.typography.bodyMedium, color = Color(0xFF8A97A6),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        }
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp)) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val positions = if (editing) draft else saved

        for (id in DefaultLayout.positions.keys) {
            val p = positions[id] ?: continue
            val hPx = p.size * h
            val wPx = hPx * (DefaultLayout.aspect[id] ?: 1f)
            val sizeMod = with(density) { Modifier.size(wPx.toDp(), hPx.toDp()) }
            Box(
                Modifier
                    .offset { IntOffset((p.cx * w - wPx / 2).roundToInt(), (p.cy * h - hPx / 2).roundToInt()) }
                    .then(sizeMod)
            ) {
                Control(id, profile, Modifier.fillMaxSize(), analog)
                if (editing) {
                    val sel = selected == id
                    Box(
                        Modifier.fillMaxSize()
                            .background(if (sel) Color(0x334FC3F7) else Color(0x22000000), RoundedCornerShape(10.dp))
                            .border(if (sel) 3.dp else 1.dp, if (sel) Pressed else Color(0xFF8A97A6), RoundedCornerShape(10.dp))
                            .pointerInput(id) { detectTapGestures { selected = id } }
                            .pointerInput(id, w, h) {
                                detectDragGestures(onDragStart = { selected = id }) { change, drag ->
                                    change.consume()
                                    val cur = draft[id] ?: return@detectDragGestures
                                    draft = draft + (id to cur.copy(
                                        cx = (cur.cx + drag.x / w).coerceIn(0f, 1f),
                                        cy = (cur.cy + drag.y / h).coerceIn(0f, 1f),
                                    ))
                                }
                            }
                    )
                }
            }
        }

        if (!editing) {
            Row(
                Modifier.align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val dim = Color(0xFF8A97A6)
                Box {
                    TextButton(onClick = { layoutMenu = true }) {
                        Text("$layoutName ▾", color = dim, style = MaterialTheme.typography.labelMedium)
                    }
                    androidx.compose.material3.DropdownMenu(expanded = layoutMenu, onDismissRequest = { layoutMenu = false }) {
                        for (n in layoutNames) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(if (n == layoutName) "✓ $n" else n) },
                                onClick = { Settings.selectLayout(n); layoutMenu = false },
                            )
                        }
                        androidx.compose.material3.HorizontalDivider()
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Nueva distribución (copia de esta)…") },
                            onClick = { layoutMenu = false; askName = true },
                        )
                        if (layoutNames.size > 1) androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Borrar \"$layoutName\"") },
                            onClick = { Settings.deleteLayout(layoutName); layoutMenu = false },
                        )
                    }
                }
                TextButton(onClick = { Settings.setSteering(!steering); calibrate++ }) {
                    Text(if (steering) "Volante: sí" else "Volante: no", color = if (steering) Pressed else dim, style = MaterialTheme.typography.labelMedium)
                }
                if (steering) TextButton(onClick = { calibrate++ }) {
                    Text("Centrar", color = dim, style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = { draft = saved; selected = null; editing = true }) {
                    Icon(Icons.Filled.Edit, null, Modifier.size(16.dp), tint = dim)
                    Text(" Editar", color = dim, style = MaterialTheme.typography.labelMedium)
                }
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    fun resize(f: Float) {
                        val id = selected ?: return
                        val cur = draft[id] ?: return
                        draft = draft + (id to cur.copy(size = (cur.size * f).coerceIn(0.06f, 0.8f)))
                    }
                    Text(
                        if (selected == null) "Arrastra un control" else "Tamaño:",
                        style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 6.dp),
                    )
                    OutlinedButton(onClick = { resize(1f / 1.12f) }, enabled = selected != null) { Text("−") }
                    OutlinedButton(onClick = { resize(1.12f) }, enabled = selected != null) { Text("+") }
                    TextButton(onClick = { draft = DefaultLayout.positions }) { Text("De fábrica") }
                    TextButton(onClick = { editing = false; selected = null }) { Text("Cancelar") }
                    FilledTonalButton(onClick = { Settings.setLayout(draft); editing = false; selected = null }) { Text("Guardar") }
                }
            }
        }
    }
    if (askName) {
        var name by remember { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { askName = false },
            title = { Text("Nueva distribución") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = name, onValueChange = { name = it.take(24) }, singleLine = true,
                    label = { Text("Nombre (por ejemplo, el juego)") },
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    Settings.newLayout(name); askName = false
                    draft = Settings.layout.value; selected = null; editing = true
                }) { Text("Crear y editar") }
            },
            dismissButton = { TextButton(onClick = { askName = false }) { Text("Cancelar") } },
        )
    }
}
