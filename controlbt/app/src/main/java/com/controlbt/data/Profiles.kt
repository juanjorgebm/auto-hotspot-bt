package com.controlbt.data

import androidx.compose.ui.graphics.Color

/**
 * Perfil del gamepad: cambia los nombres y colores de los botones y, si el usuario lo permite,
 * el nombre Bluetooth con el que la TV ve al teléfono.
 *
 * Los botones se envían siempre por posición (abajo = A de Android, derecha = B, izquierda = X,
 * arriba = Y), que es como Android TV y los juegos esperan cualquier control.
 */
data class GamepadProfile(
    val id: String,
    val title: String,
    val btName: String?,
    /** Etiquetas de los botones de la cara: abajo, derecha, izquierda, arriba. */
    val face: List<String>,
    val faceColors: List<Color>,
    val l1: String, val r1: String, val l2: String, val r2: String,
    val select: String, val start: String, val home: String,
    val l3: String = "L3", val r3: String = "R3",
)

private val xboxColors = listOf(Color(0xFF1E6B3A), Color(0xFF6B1E2A), Color(0xFF1E4A6B), Color(0xFF6B5A1E))
private val psColors = listOf(Color(0xFF27456E), Color(0xFF6B2A33), Color(0xFF5E3566), Color(0xFF256358))
private val nxColors = listOf(Color(0xFF353E49), Color(0xFF353E49), Color(0xFF353E49), Color(0xFF353E49))

object Profiles {
    val all = listOf(
        GamepadProfile("generic", "Genérico (Android)", null,
            listOf("A", "B", "X", "Y"), xboxColors, "L1", "R1", "L2", "R2", "Select", "Start", "⌂"),
        GamepadProfile("ds4", "PlayStation 4 · DualShock 4", "Wireless Controller",
            listOf("✕", "○", "□", "△"), psColors, "L1", "R1", "L2", "R2", "Share", "Options", "PS"),
        GamepadProfile("ds5", "PlayStation 5 · DualSense", "DualSense Wireless Controller",
            listOf("✕", "○", "□", "△"), psColors, "L1", "R1", "L2", "R2", "Create", "Options", "PS"),
        GamepadProfile("xone", "Xbox One", "Xbox Wireless Controller",
            listOf("A", "B", "X", "Y"), xboxColors, "LB", "RB", "LT", "RT", "View", "Menu", "Xbox", "LS", "RS"),
        GamepadProfile("xseries", "Xbox Series X|S", "Xbox Wireless Controller",
            listOf("A", "B", "X", "Y"), xboxColors, "LB", "RB", "LT", "RT", "View", "Menu", "Xbox", "LS", "RS"),
        GamepadProfile("backbone", "Backbone One", "Backbone One",
            listOf("A", "B", "X", "Y"), xboxColors, "LB", "RB", "LT", "RT", "View", "Menu", "B", "LS", "RS"),
        GamepadProfile("switch", "Nintendo Switch · Pro Controller", "Pro Controller",
            listOf("B", "A", "Y", "X"), nxColors, "L", "R", "ZL", "ZR", "−", "+", "⌂", "LS", "RS"),
        GamepadProfile("switch2", "Nintendo Switch 2 · Pro Controller", "Pro Controller",
            listOf("B", "A", "Y", "X"), nxColors, "L", "R", "ZL", "ZR", "−", "+", "⌂", "LS", "RS"),
    )

    fun byId(id: String?) = all.firstOrNull { it.id == id } ?: all[0]
}
