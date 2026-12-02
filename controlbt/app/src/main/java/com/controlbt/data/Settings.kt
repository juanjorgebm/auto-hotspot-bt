package com.controlbt.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** Posición (centro) y tamaño de un control del gamepad, en fracciones del área del gamepad. */
data class CtlPos(val cx: Float, val cy: Float, val size: Float)

object Settings {
    private const val PREFS = "controlbt"

    private lateinit var ctx: Context
    private fun prefs() = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _profile = MutableStateFlow(Profiles.all[0])
    val profile: StateFlow<GamepadProfile> = _profile.asStateFlow()

    private val _renameBt = MutableStateFlow(false)
    val renameBt: StateFlow<Boolean> = _renameBt.asStateFlow()

    private val _vibrate = MutableStateFlow(true)
    val vibrate: StateFlow<Boolean> = _vibrate.asStateFlow()

    private val _vibrateLevel = MutableStateFlow(2)
    val vibrateLevel: StateFlow<Int> = _vibrateLevel.asStateFlow()

    fun setVibrate(on: Boolean) { _vibrate.value = on; prefs().edit().putBoolean("vibrate", on).apply() }
    fun setVibrateLevel(l: Int) { _vibrateLevel.value = l; prefs().edit().putInt("vibrate_level", l).apply() }

    /** true = solo teclado, mouse y control multimedia (para computadoras / Escritorio remoto). */
    private val _pcMode = MutableStateFlow(false)
    val pcMode: StateFlow<Boolean> = _pcMode.asStateFlow()
    fun setPcMode(on: Boolean) { _pcMode.value = on; prefs().edit().putBoolean("pc_mode", on).apply() }

    /** Modo recordado de cada aparato (dirección Bluetooth → true si es modo computadora). */
    fun modeFor(address: String): Boolean? =
        if (prefs().contains("mode_$address")) prefs().getBoolean("mode_$address", false) else null
    fun rememberMode(address: String, pc: Boolean) { prefs().edit().putBoolean("mode_$address", pc).apply() }

    private val _layout = MutableStateFlow(DefaultLayout.positions)
    val layout: StateFlow<Map<String, CtlPos>> = _layout.asStateFlow()

    fun init(context: Context) {
        ctx = context.applicationContext
        val p = prefs()
        _profile.value = Profiles.byId(p.getString("profile", null))
        _renameBt.value = p.getBoolean("rename_bt", false)
        _layout.value = loadLayout(p.getString("layout", null))
        _vibrate.value = p.getBoolean("vibrate", true)
        _pcMode.value = p.getBoolean("pc_mode", false)
        _vibrateLevel.value = p.getInt("vibrate_level", 2)
        Haptics.init(ctx)
    }

    fun setProfile(id: String) {
        _profile.value = Profiles.byId(id)
        prefs().edit().putString("profile", id).apply()
    }

    fun setRenameBt(on: Boolean) {
        _renameBt.value = on
        prefs().edit().putBoolean("rename_bt", on).apply()
    }

    var originalBtName: String?
        get() = prefs().getString("original_bt_name", null)
        set(v) { prefs().edit().putString("original_bt_name", v).apply() }

    fun setLayout(map: Map<String, CtlPos>) {
        _layout.value = map
        val o = JSONObject()
        for ((k, v) in map) o.put(k, JSONObject().put("x", v.cx.toDouble()).put("y", v.cy.toDouble()).put("s", v.size.toDouble()))
        prefs().edit().putString("layout", o.toString()).apply()
    }

    fun resetLayout() = setLayout(DefaultLayout.positions)

    private fun loadLayout(json: String?): Map<String, CtlPos> {
        val base = DefaultLayout.positions.toMutableMap()
        if (json == null) return base
        try {
            val o = JSONObject(json)
            for (k in base.keys) {
                val e = o.optJSONObject(k) ?: continue
                base[k] = CtlPos(e.getDouble("x").toFloat(), e.getDouble("y").toFloat(), e.getDouble("s").toFloat())
            }
        } catch (_: Exception) {}
        return base
    }
}

/** Distribución de fábrica del gamepad (pantalla horizontal). */
object DefaultLayout {
    /** Relación ancho/alto de cada control. */
    val aspect = mapOf(
        "l2" to 1.9f, "l1" to 1.9f, "r1" to 1.9f, "r2" to 1.9f,
        "select" to 2.0f, "start" to 2.0f, "home" to 1f, "l3" to 1.5f, "r3" to 1.5f,
        "lstick" to 1f, "rstick" to 1f, "dpad" to 1f, "face" to 1f,
    )

    val positions = mapOf(
        "l2" to CtlPos(0.07f, 0.09f, 0.14f),
        "l1" to CtlPos(0.21f, 0.09f, 0.14f),
        "r1" to CtlPos(0.79f, 0.09f, 0.14f),
        "r2" to CtlPos(0.93f, 0.09f, 0.14f),
        "lstick" to CtlPos(0.14f, 0.46f, 0.40f),
        "dpad" to CtlPos(0.31f, 0.78f, 0.38f),
        "face" to CtlPos(0.86f, 0.46f, 0.44f),
        "rstick" to CtlPos(0.69f, 0.78f, 0.38f),
        "select" to CtlPos(0.41f, 0.12f, 0.11f),
        "start" to CtlPos(0.59f, 0.12f, 0.11f),
        "home" to CtlPos(0.50f, 0.32f, 0.14f),
        "l3" to CtlPos(0.43f, 0.52f, 0.11f),
        "r3" to CtlPos(0.57f, 0.52f, 0.11f),
    )
}
