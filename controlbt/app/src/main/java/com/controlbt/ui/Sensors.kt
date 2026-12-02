package com.controlbt.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.controlbt.data.Haptics
import com.controlbt.hid.HidManager
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Volante: al inclinar el teléfono (como un volante) se mueve el eje X de la palanca izquierda.
 * La posición en que está el teléfono al activarlo (o al tocar "Centrar") es el centro.
 * calibrateKey: cambia su valor para volver a centrar.
 */
@Composable
fun SteeringEffect(enabled: Boolean, maxDegrees: Int, calibrateKey: Int) {
    val ctx = LocalContext.current
    val max by rememberUpdatedState(maxDegrees)
    DisposableEffect(enabled, calibrateKey) {
        if (!enabled) {
            HidManager.padSteer(null)
            return@DisposableEffect onDispose { }
        }
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var center: Double? = null
        var gx = 0f; var gy = 0f
        var lastEdge = false
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                // Filtro suave (sobre todo si solo hay acelerómetro)
                gx = gx * 0.6f + e.values[0] * 0.4f
                gy = gy * 0.6f + e.values[1] * 0.4f
                val angle = Math.toDegrees(atan2(gy.toDouble(), gx.toDouble()))
                val c = center ?: angle.also { center = it }
                var d = angle - c
                while (d > 180) d -= 360
                while (d < -180) d += 360
                // Girar el teléfono a la izquierda (antihorario) reduce el ángulo → valor negativo = izquierda
                val v = (d / max).toFloat().coerceIn(-1f, 1f)
                val dead = if (abs(v) < 0.04f) 0f else v
                HidManager.padSteer(dead)
                val edge = abs(v) >= 1f
                if (edge && !lastEdge) Haptics.tap(strong = false)
                lastEdge = edge
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            sm.unregisterListener(listener)
            HidManager.padSteer(null)
        }
    }
}

/**
 * Mouse aéreo: mueve el puntero girando el teléfono (apuntando con la parte de arriba hacia la pantalla).
 */
@Composable
fun AirMouseEffect(enabled: Boolean, speed: Float) {
    val ctx = LocalContext.current
    val sp by rememberUpdatedState(speed)
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        var lastTs = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (lastTs == 0L) { lastTs = e.timestamp; return }
                val dt = (e.timestamp - lastTs) / 1_000_000_000f
                lastTs = e.timestamp
                if (dt <= 0f || dt > 0.1f) return
                val rx = e.values[0]   // inclinar arriba/abajo
                val rz = e.values[2]   // girar izquierda/derecha
                fun dz(v: Float) = if (abs(v) < 0.03f) 0f else v
                val k = 700f * sp
                HidManager.mouseMove(-dz(rz) * dt * k, -dz(rx) * dt * k)
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (gyro != null) sm.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(listener) }
    }
}
