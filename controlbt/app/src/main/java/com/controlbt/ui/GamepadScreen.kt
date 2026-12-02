package com.controlbt.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.controlbt.hid.HidManager
import com.controlbt.hid.Pad

@Composable
private fun PadBtn(modifier: Modifier, label: String, button: Int, color: Color = Idle, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp)) =
    HoldButton(
        modifier, label = label, color = color, shape = shape,
        onDown = { HidManager.padButton(button, true) },
        onUp = { HidManager.padButton(button, false) },
    )

@Composable
private fun FaceButtons(size: Dp) {
    val b = size * 0.34f
    Box(Modifier.size(size)) {
        PadBtn(Modifier.size(b).align(Alignment.TopCenter), "Y", Pad.Y, Color(0xFF6B5A1E), CircleShape)
        PadBtn(Modifier.size(b).align(Alignment.CenterStart), "X", Pad.X, Color(0xFF1E4A6B), CircleShape)
        PadBtn(Modifier.size(b).align(Alignment.CenterEnd), "B", Pad.B, Color(0xFF6B1E2A), CircleShape)
        PadBtn(Modifier.size(b).align(Alignment.BottomCenter), "A", Pad.A, Color(0xFF1E6B3A), CircleShape)
    }
}

@Composable
fun GamepadScreen() {
    DisposableEffect(Unit) { onDispose { HidManager.padReset() } }
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp)) {
        val unit = minOf(maxHeight * 0.42f, maxWidth * 0.2f)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween) {
            // Lado izquierdo
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PadBtn(Modifier.width(unit * 0.62f).height(40.dp), "L2", Pad.L2)
                    PadBtn(Modifier.width(unit * 0.62f).height(40.dp), "L1", Pad.L1)
                }
                Joystick(unit) { x, y -> HidManager.padStick(false, x, y) }
                DPad(unit) { HidManager.padHat(it) }
            }
            // Centro
            Column(
                Modifier.fillMaxHeight().padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PadBtn(Modifier.width(72.dp).height(36.dp), "Select", Pad.SELECT)
                    PadBtn(Modifier.width(72.dp).height(36.dp), "Start", Pad.START)
                }
                PadBtn(Modifier.size(48.dp), "⌂", Pad.MODE, shape = CircleShape)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PadBtn(Modifier.width(60.dp).height(36.dp), "L3", Pad.L3)
                    PadBtn(Modifier.width(60.dp).height(36.dp), "R3", Pad.R3)
                }
            }
            // Lado derecho
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PadBtn(Modifier.width(unit * 0.62f).height(40.dp), "R1", Pad.R1)
                    PadBtn(Modifier.width(unit * 0.62f).height(40.dp), "R2", Pad.R2)
                }
                FaceButtons(unit)
                Joystick(unit) { x, y -> HidManager.padStick(true, x, y) }
            }
        }
    }
}
