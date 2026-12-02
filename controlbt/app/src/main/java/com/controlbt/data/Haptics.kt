package com.controlbt.data

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Vibración corta al tocar botones del gamepad. */
object Haptics {
    private var vibrator: Vibrator? = null

    fun init(context: Context) {
        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    /** strong = true para presionar; false para un toque más suave (al soltar o al deslizar). */
    fun tap(strong: Boolean = true) {
        if (!Settings.vibrate.value) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val level = Settings.vibrateLevel.value          // 1..3
        val ms = (if (strong) 14L else 8L) + level * 6L
        val amp = ((if (strong) 90 else 50) + level * 55).coerceIn(1, 255)
        try {
            if (v.hasAmplitudeControl()) v.vibrate(VibrationEffect.createOneShot(ms, amp))
            else v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }
}
