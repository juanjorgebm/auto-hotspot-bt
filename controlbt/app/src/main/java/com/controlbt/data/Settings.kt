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

    private val _keyLayout = MutableStateFlow("us")
    val keyLayout: StateFlow<String> = _keyLayout.asStateFlow()
    fun setKeyLayout(l: String) { _keyLayout.value = l; prefs().edit().putString("key_layout", l).apply() }

    // ---------- Historial de aparatos (para el widget) ----------
    data class Recent(val address: String, val name: String, val time: Long)

    fun recents(context: Context? = null): List<Recent> {
        val p = (context ?: ctx).getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return try {
            val arr = org.json.JSONArray(p.getString("recents", "[]"))
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Recent(o.getString("a"), o.optString("n", o.getString("a")), o.optLong("t", 0))
            }
        } catch (_: Exception) { emptyList() }
    }

    fun addRecent(address: String, name: String) {
        val list = listOf(Recent(address, name, System.currentTimeMillis())) + recents().filter { it.address != address }
        val arr = org.json.JSONArray()
        list.take(20).forEach { arr.put(JSONObject().put("a", it.address).put("n", it.name).put("t", it.time)) }
        prefs().edit().putString("recents", arr.toString()).apply()
    }

    /** Última pestaña usada con cada aparato (0 TV, 1 Teclado, 2 Mouse, 3 Gamepad). */
    fun tabFor(address: String): Int? = if (prefs().contains("tab_$address")) prefs().getInt("tab_$address", 0) else null
    fun rememberTab(address: String, tab: Int) { if (tab in 0..3) prefs().edit().putInt("tab_$address", tab).apply() }

    private val _layout = MutableStateFlow(DefaultLayout.positions)
    val layout: StateFlow<Map<String, CtlPos>> = _layout.asStateFlow()

    fun init(context: Context) {
        ctx = context.applicationContext
        val p = prefs()
        _profile.value = Profiles.byId(p.getString("profile", null))
        _renameBt.value = p.getBoolean("rename_bt", false)
        loadLayouts()
        _vibrate.value = p.getBoolean("vibrate", true)
        _pcMode.value = p.getBoolean("pc_mode", false)
        _keyLayout.value = p.getString("key_layout", "us") ?: "us"
        _steering.value = p.getBoolean("steering", false)
        _steerAngle.value = p.getInt("steer_angle", 35)
        _analogTriggers.value = p.getBoolean("analog_triggers", true)
        _airMouse.value = p.getBoolean("air_mouse", false)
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

    // ---------- Distribuciones del gamepad (varias, con nombre) ----------
    private val _layoutNames = MutableStateFlow(listOf("Principal"))
    val layoutNames: StateFlow<List<String>> = _layoutNames.asStateFlow()
    private val _currentLayout = MutableStateFlow("Principal")
    val currentLayout: StateFlow<String> = _currentLayout.asStateFlow()

    private fun toJson(map: Map<String, CtlPos>): String {
        val o = JSONObject()
        for ((k, v) in map) o.put(k, JSONObject().put("x", v.cx.toDouble()).put("y", v.cy.toDouble()).put("s", v.size.toDouble()))
        return o.toString()
    }

    private fun loadLayouts() {
        val p = prefs()
        val namesJson = p.getString("layout_names", null)
        if (namesJson == null) {
            // Migración: la distribución única de versiones anteriores pasa a llamarse "Principal".
            p.getString("layout", null)?.let { p.edit().putString("layout_Principal", it).apply() }
            p.edit().putString("layout_names", org.json.JSONArray(listOf("Principal")).toString()).apply()
        }
        val arr = org.json.JSONArray(p.getString("layout_names", "[\"Principal\"]"))
        val names = (0 until arr.length()).map { arr.getString(it) }.ifEmpty { listOf("Principal") }
        _layoutNames.value = names
        val cur = p.getString("layout_current", names[0])?.takeIf { it in names } ?: names[0]
        _currentLayout.value = cur
        _layout.value = loadLayout(p.getString("layout_$cur", null))
    }

    private fun saveNames(names: List<String>) {
        _layoutNames.value = names
        prefs().edit().putString("layout_names", org.json.JSONArray(names).toString()).apply()
    }

    fun setLayout(map: Map<String, CtlPos>) {
        _layout.value = map
        prefs().edit().putString("layout_${_currentLayout.value}", toJson(map)).apply()
    }

    fun selectLayout(name: String) {
        if (name !in _layoutNames.value) return
        _currentLayout.value = name
        prefs().edit().putString("layout_current", name).apply()
        _layout.value = loadLayout(prefs().getString("layout_$name", null))
    }

    /** Crea una distribución nueva copiando la actual y la deja seleccionada. */
    fun newLayout(rawName: String) {
        var name = rawName.trim().ifBlank { "Juego" }
        var n = 2
        val base = name
        while (name in _layoutNames.value) name = "$base ${n++}"
        prefs().edit().putString("layout_$name", toJson(_layout.value)).apply()
        saveNames(_layoutNames.value + name)
        selectLayout(name)
    }

    fun deleteLayout(name: String) {
        val names = _layoutNames.value
        if (names.size <= 1 || name !in names) return
        prefs().edit().remove("layout_$name").apply()
        val left = names - name
        saveNames(left)
        if (_currentLayout.value == name) selectLayout(left[0])
    }

    fun resetLayout() = setLayout(DefaultLayout.positions)

    // ---------- Volante y gatillos ----------
    private val _steering = MutableStateFlow(false)
    val steering: StateFlow<Boolean> = _steering.asStateFlow()
    fun setSteering(on: Boolean) { _steering.value = on; prefs().edit().putBoolean("steering", on).apply() }

    private val _steerAngle = MutableStateFlow(35)
    val steerAngle: StateFlow<Int> = _steerAngle.asStateFlow()
    fun setSteerAngle(a: Int) { _steerAngle.value = a; prefs().edit().putInt("steer_angle", a).apply() }

    private val _analogTriggers = MutableStateFlow(true)
    val analogTriggers: StateFlow<Boolean> = _analogTriggers.asStateFlow()
    fun setAnalogTriggers(on: Boolean) { _analogTriggers.value = on; prefs().edit().putBoolean("analog_triggers", on).apply() }

    // ---------- Mouse aéreo ----------
    private val _airMouse = MutableStateFlow(false)
    val airMouse: StateFlow<Boolean> = _airMouse.asStateFlow()
    fun setAirMouse(on: Boolean) { _airMouse.value = on; prefs().edit().putBoolean("air_mouse", on).apply() }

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
