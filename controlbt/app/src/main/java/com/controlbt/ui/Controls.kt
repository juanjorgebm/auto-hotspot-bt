package com.controlbt.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.controlbt.data.Haptics
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

val Pressed = Color(0xFF4FC3F7)
val Idle = Color(0xFF242C36)

/** Botón que avisa cuando se presiona y cuando se suelta (permite mantener apretado). */
@Composable
fun HoldButton(
    modifier: Modifier = Modifier,
    label: String? = null,
    icon: ImageVector? = null,
    shape: Shape = RoundedCornerShape(16.dp),
    color: Color = Idle,
    fontSize: Int = 16,
    vibrate: Boolean = false,
    onDown: () -> Unit,
    onUp: () -> Unit = {},
) {
    var pressed by remember { mutableStateOf(false) }
    val down by rememberUpdatedState(onDown)
    val up by rememberUpdatedState(onUp)
    val haptic = LocalHapticFeedback.current
    Box(
        modifier
            .clip(shape)
            .background(if (pressed) Pressed else color)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false).consume()
                    pressed = true
                    if (vibrate) Haptics.tap() else haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    down()
                    do {
                        val ev = awaitPointerEvent()
                        ev.changes.forEach { it.consume() }
                    } while (ev.changes.any { it.pressed })
                    pressed = false
                    if (vibrate) Haptics.tap(strong = false)
                    up()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val fg = if (pressed) Color(0xFF00141F) else MaterialTheme.colorScheme.onSurface
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (icon != null) Icon(icon, contentDescription = label, tint = fg)
            if (label != null && (icon == null || label.length <= 12)) {
                Text(
                    label, color = fg, fontSize = if (icon != null) 11.sp else fontSize.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
        }
    }
}

/** Palanca analógica: entrega x, y entre -1 y 1 (y positivo = abajo). */
@Composable
fun Joystick(modifier: Modifier, vibrate: Boolean = false, onMove: (Float, Float) -> Unit) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    val move by rememberUpdatedState(onMove)
    Box(
        modifier
            .clip(CircleShape)
            .background(Idle)
            .pointerInput(Unit) {
                var lastZone = Int.MIN_VALUE
                fun apply(p: Offset) {
                    val r = min(this.size.width, this.size.height) / 2f
                    val c = Offset(this.size.width / 2f, this.size.height / 2f)
                    var d = p - c
                    val len = hypot(d.x, d.y)
                    if (len > r) d = d * (r / len)
                    knob = d / r
                    if (vibrate) {
                        // Vibra al cambiar de dirección (8 sectores) o de distancia (centro / medio / borde).
                        val mag = hypot(knob.x, knob.y)
                        val ring = when { mag < 0.25f -> 0; mag < 0.92f -> 1; else -> 2 }
                        var ang = Math.toDegrees(atan2(knob.x.toDouble(), -knob.y.toDouble()))
                        if (ang < 0) ang += 360.0
                        val sector = if (ring == 0) -1 else ((ang / 45.0).roundToInt() % 8)
                        val zone = ring * 10 + sector
                        if (zone != lastZone) {
                            if (lastZone != Int.MIN_VALUE) Haptics.tap(strong = ring == 2)
                            lastZone = zone
                        }
                    }
                    move(knob.x, knob.y)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val id = down.id
                    lastZone = Int.MIN_VALUE
                    if (vibrate) Haptics.tap(strong = false)
                    apply(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == id } ?: break
                        ch.consume()
                        if (!ch.pressed) break
                        apply(ch.position)
                    }
                    knob = Offset.Zero
                    move(0f, 0f)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            drawCircle(Color(0xFF34404D), radius = r * 0.92f, style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
            drawCircle(Pressed, radius = r * 0.38f, center = center + knob * (r * 0.6f))
        }
    }
}

/**
 * Cruceta de 8 direcciones. Entrega 0 arriba, 1 arriba-derecha, 2 derecha … 7 arriba-izquierda, 8 suelta.
 */
@Composable
fun DPad(modifier: Modifier, diagonals: Boolean = true, vibrate: Boolean = false, onDir: (Int) -> Unit) {
    var dir by remember { mutableIntStateOf(8) }
    val emit by rememberUpdatedState(onDir)
    val haptic = LocalHapticFeedback.current
    Box(
        modifier
            .pointerInput(diagonals) {
                fun dirFor(p: Offset): Int {
                    val c = Offset(this.size.width / 2f, this.size.height / 2f)
                    val dead = this.size.width * 0.12f
                    val d = p - c
                    if (hypot(d.x, d.y) < dead) return dir
                    // ángulo 0 = arriba, sentido horario
                    var a = Math.toDegrees(atan2(d.x.toDouble(), -d.y.toDouble()))
                    if (a < 0) a += 360.0
                    return if (diagonals) ((a / 45.0).roundToInt() % 8)
                    else ((a / 90.0).roundToInt() % 4) * 2
                }
                fun set(n: Int) {
                    if (n != dir) {
                        dir = n
                        if (n != 8) { if (vibrate) Haptics.tap() else haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        emit(n)
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val id = down.id
                    set(dirFor(down.position).let { if (it == 8) 0 else it })
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == id } ?: break
                        ch.consume()
                        if (!ch.pressed) break
                        set(dirFor(ch.position))
                    }
                    set(8)
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val arm = w / 3f
            val active = dir
            fun armColor(vararg dirs: Int) = if (active in dirs) Pressed else Idle
            val corner = androidx.compose.ui.geometry.CornerRadius(14f, 14f)
            drawRoundRect(armColor(7, 0, 1), topLeft = Offset(arm, 0f), size = androidx.compose.ui.geometry.Size(arm, arm + 2), cornerRadius = corner)
            drawRoundRect(armColor(3, 4, 5), topLeft = Offset(arm, 2 * arm - 2), size = androidx.compose.ui.geometry.Size(arm, arm + 2), cornerRadius = corner)
            drawRoundRect(armColor(5, 6, 7), topLeft = Offset(0f, arm), size = androidx.compose.ui.geometry.Size(arm + 2, arm), cornerRadius = corner)
            drawRoundRect(armColor(1, 2, 3), topLeft = Offset(2 * arm - 2, arm), size = androidx.compose.ui.geometry.Size(arm + 2, arm), cornerRadius = corner)
            drawRect(Idle, topLeft = Offset(arm, arm), size = androidx.compose.ui.geometry.Size(arm, arm))
            val tri = Color(0xFF8A97A6)
            val m = arm / 2
            fun triangle(cx: Float, cy: Float, rot: Int) {
                val path = androidx.compose.ui.graphics.Path()
                val s = arm * 0.18f
                when (rot) {
                    0 -> { path.moveTo(cx, cy - s); path.lineTo(cx + s, cy + s); path.lineTo(cx - s, cy + s) }
                    2 -> { path.moveTo(cx + s, cy); path.lineTo(cx - s, cy + s); path.lineTo(cx - s, cy - s) }
                    4 -> { path.moveTo(cx, cy + s); path.lineTo(cx + s, cy - s); path.lineTo(cx - s, cy - s) }
                    else -> { path.moveTo(cx - s, cy); path.lineTo(cx + s, cy + s); path.lineTo(cx + s, cy - s) }
                }
                path.close()
                drawPath(path, tri)
            }
            triangle(arm + m, m, 0)
            triangle(2 * arm + m, arm + m, 2)
            triangle(arm + m, 2 * arm + m, 4)
            triangle(m, arm + m, 6)
        }
    }
}

/**
 * Gatillo analógico (L2/R2): cuanto más abajo tocas o deslizas el dedo dentro del botón, más fuerte.
 * Entrega un valor entre 0 y 1; 0 al soltar.
 */
@Composable
fun AnalogTrigger(modifier: Modifier, label: String, vibrate: Boolean = true, onValue: (Float) -> Unit) {
    var value by remember { mutableStateOf(0f) }
    val emit by rememberUpdatedState(onValue)
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Idle)
            .pointerInput(Unit) {
                fun valueAt(y: Float) = (0.2f + 0.8f * (y / this.size.height)).coerceIn(0.2f, 1f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val id = down.id
                    if (vibrate) Haptics.tap()
                    value = valueAt(down.position.y); emit(value)
                    var full = value >= 0.98f
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == id } ?: break
                        ch.consume()
                        if (!ch.pressed) break
                        val v = valueAt(ch.position.y)
                        if (v != value) { value = v; emit(v) }
                        val nowFull = v >= 0.98f
                        if (vibrate && nowFull && !full) Haptics.tap(strong = false)
                        full = nowFull
                    }
                    value = 0f; emit(0f)
                    if (vibrate) Haptics.tap(strong = false)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize().drawFill(value))
        Text(
            if (value > 0f) "$label ${(value * 100).roundToInt()}%" else label,
            color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
        )
    }
}

private fun Modifier.drawFill(v: Float) = this.then(
    Modifier.drawBehind {
        if (v > 0f) drawRect(Pressed.copy(alpha = 0.55f), size = androidx.compose.ui.geometry.Size(size.width, size.height * v))
    }
)
