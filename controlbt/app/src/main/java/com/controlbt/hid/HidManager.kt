package com.controlbt.hid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import com.controlbt.data.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import kotlin.math.roundToInt

data class BtDevice(val address: String, val name: String, val bonded: Boolean)

data class HidState(
    val bluetoothOn: Boolean = false,
    val supported: Boolean = true,
    val registered: Boolean = false,
    val connecting: String? = null,
    val connected: BtDevice? = null,
    val message: String? = null,
)

/**
 * Hace que el teléfono se comporte como un dispositivo Bluetooth HID (teclado + mouse +
 * control remoto + gamepad) usando BluetoothHidDevice (Android 9+).
 */
@SuppressLint("MissingPermission")
object HidManager {
    private const val TAG = "ControlBT"
    private const val PREFS = "controlbt"
    private const val KEY_LAST = "last_device"

    private val _state = MutableStateFlow(HidState())
    val state: StateFlow<HidState> = _state.asStateFlow()

    private val _found = MutableStateFlow<List<BtDevice>>(emptyList())
    val found: StateFlow<List<BtDevice>> = _found.asStateFlow()

    /** Intensidad de señal (dBm) de los dispositivos vistos en la última búsqueda. */
    private val _rssi = MutableStateFlow<Map<String, Int>>(emptyMap())
    val rssi: StateFlow<Map<String, Int>> = _rssi.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val sender = Executors.newSingleThreadExecutor()
    private val callbackExecutor = Executors.newSingleThreadExecutor()

    private var appContext: Context? = null
    private var adapter: BluetoothAdapter? = null
    private var hid: BluetoothHidDevice? = null
    private var host: BluetoothDevice? = null
    private var started = false
    private var pendingBondConnect: String? = null
    @Volatile private var reRegister = false
    @Volatile private var connectAfterRegister: String? = null

    private fun update(f: (HidState) -> HidState) { _state.value = f(_state.value) }

    fun start(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        val a = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        adapter = a
        if (a == null) {
            update { it.copy(supported = false, message = "Este teléfono no tiene Bluetooth") }
            return
        }
        update { it.copy(bluetoothOn = a.isEnabled) }
        if (!started) {
            started = true
            val filter = IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            else ctx.registerReceiver(receiver, filter)
        }
        if (a.isEnabled && hid == null) openProxy()
    }

    private fun openProxy() {
        val ctx = appContext ?: return
        val ok = adapter?.getProfileProxy(ctx, proxyListener, BluetoothProfile.HID_DEVICE) ?: false
        if (!ok) update { it.copy(supported = false, message = "Este teléfono no permite el modo de control Bluetooth (HID)") }
    }

    private val proxyListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            val h = proxy as BluetoothHidDevice
            hid = h
            register(h)
        }

        override fun onServiceDisconnected(profile: Int) {
            hid = null
            host = null
            update { it.copy(registered = false, connected = null, connecting = null) }
        }
    }

    private fun register(h: BluetoothHidDevice) {
        val sdp = BluetoothHidDeviceAppSdpSettings(
            Settings.profile.value.btName ?: "Control BT",
            "Control remoto, teclado, mouse y gamepad",
            "ControlBT",
            BluetoothHidDevice.SUBCLASS1_COMBO,
            HidDescriptor.descriptor(withGamepad = !Settings.pcMode.value),
        )
        val ok = try {
            h.registerApp(sdp, null, null, callbackExecutor, hidCallback)
        } catch (e: Exception) {
            Log.e(TAG, "registerApp", e); false
        }
        if (!ok) update { it.copy(message = "No se pudo activar el modo control. Cierra otras apps de teclado/mouse Bluetooth y vuelve a abrir esta.") }
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            Log.i(TAG, "registered=$registered plugged=${pluggedDevice?.address}")
            update { it.copy(registered = registered, message = if (registered) null else it.message) }
            if (!registered && reRegister) {
                reRegister = false
                hid?.let { register(it) }
                return
            }
            if (registered) {
                val after = connectAfterRegister
                connectAfterRegister = null
                if (after != null) { main.postDelayed({ connect(after) }, 300); return }
                val target = pluggedDevice ?: lastDevice()
                if (target != null && host == null) connect(target.address)
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            Log.i(TAG, "conn ${device.address} state=$state")
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    val wanted = pendingSwitch
                    if (wanted != null && wanted != device.address) {
                        // El dispositivo anterior se volvió a conectar solo mientras cambiábamos: lo soltamos.
                        hid?.disconnect(device)
                        return
                    }
                    host = device
                    saveLast(device.address)
                    Settings.rememberMode(device.address, Settings.pcMode.value)
                    Settings.addRecent(device.address, device.safeName())
                    update { it.copy(connected = device.toBt(), connecting = null, message = null) }
                    appContext?.let { com.controlbt.widget.RecentWidget.refresh(it) }
                }
                BluetoothProfile.STATE_CONNECTING -> update { it.copy(connecting = device.safeName()) }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (host?.address == device.address) host = null
                    appContext?.let { com.controlbt.widget.RecentWidget.refresh(it) }
                    update {
                        it.copy(
                            connected = if (it.connected?.address == device.address) null else it.connected,
                            connecting = if (pendingSwitch != null) it.connecting else null,
                        )
                    }
                    if (pendingSwitch != null && pendingSwitch != device.address) main.post { finishSwitch() }
                }
            }
        }

        override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            val size = when (id.toInt()) {
                HidDescriptor.ID_KEYBOARD -> 8
                HidDescriptor.ID_MOUSE -> 5
                HidDescriptor.ID_CONSUMER -> 2
                HidDescriptor.ID_GAMEPAD -> 9
                else -> 0
            }
            if (size == 0) hid?.reportError(device, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID)
            else hid?.replyReport(device, type, id, ByteArray(size).also {
                if (id.toInt() == HidDescriptor.ID_GAMEPAD) it[2] = 0x08 // cruceta en reposo
            })
        }

        override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray?) {
            hid?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
        }
    }

    // ---------- Conexión ----------

    fun bondedDevices(): List<BtDevice> = try {
        adapter?.bondedDevices.orEmpty().map { it.toBt() }.sortedWith(
            compareByDescending<BtDevice> { it.address == lastAddress() }.thenBy { it.name.lowercase() }
        )
    } catch (e: SecurityException) { emptyList() }

    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile private var pendingSwitch: String? = null

    private fun connectedHosts(): List<BluetoothDevice> = try {
        (hid?.connectedDevices.orEmpty() + listOfNotNull(host)).distinctBy { it.address }
    } catch (_: Exception) { listOfNotNull(host) }

    /** Conecta con un dispositivo. Si hay otro conectado, primero lo desconecta (el modo HID solo admite uno a la vez). */
    fun connect(address: String) {
        val a = adapter ?: return
        val h = hid ?: run { update { it.copy(message = "El modo control todavía no está listo") }; return }
        val dev = a.getRemoteDevice(address)
        stopScan()
        if (dev.bondState != BluetoothDevice.BOND_BONDED) {
            connectedHosts().forEach { h.disconnect(it) }
            pendingBondConnect = address
            update { it.copy(connecting = dev.safeName(), message = "Acepta el emparejamiento en la TV y en el teléfono") }
            dev.createBond()
            return
        }
        val others = connectedHosts().filter { it.address != address }
        if (connectedHosts().any { it.address == address }) return
        // Cada aparato recuerda su modo (completo o computadora). Si es otro, cambiamos el modo antes de conectar.
        val wantPc = Settings.modeFor(address)
        if (wantPc != null && wantPc != Settings.pcMode.value && _state.value.registered) {
            update { it.copy(connecting = dev.safeName(), message = null) }
            others.forEach { h.disconnect(it) }
            Settings.setPcMode(wantPc)
            connectAfterRegister = address
            reRegister = true
            try { h.unregisterApp() } catch (e: Exception) { reRegister = false; connectAfterRegister = null }
            return
        }
        update { it.copy(connecting = dev.safeName(), message = null) }
        if (others.isNotEmpty()) {
            pendingSwitch = address
            others.forEach { h.disconnect(it) }
            // Por si el aviso de desconexión no llega, intentamos igual después de un rato.
            main.postDelayed({ pendingSwitch?.let { if (it == address) finishSwitch() } }, 3000)
            return
        }
        doConnect(dev)
    }

    private fun finishSwitch() {
        val addr = pendingSwitch ?: return
        pendingSwitch = null
        val dev = adapter?.getRemoteDevice(addr) ?: return
        main.postDelayed({ doConnect(dev) }, 400)
    }

    private fun doConnect(dev: BluetoothDevice) {
        val h = hid ?: return
        if (!h.connect(dev)) update { it.copy(connecting = null, message = "No se pudo conectar con ${dev.safeName()}. Revisa que esté encendido y cerca.") }
    }

    /** Conecta en cuanto el modo control esté listo (por ejemplo, al abrir la app desde el widget). */
    fun connectWhenReady(address: String) {
        if (_state.value.registered && hid != null) connect(address)
        else connectAfterRegister = address
    }

    fun disconnect() {
        val h = hid ?: return
        pendingSwitch = null
        connectedHosts().forEach { h.disconnect(it) }
    }

    fun forget(address: String) {
        if (address == lastAddress()) saveLast(null)
        try {
            val dev = adapter?.getRemoteDevice(address) ?: return
            dev.javaClass.getMethod("removeBond").invoke(dev)
        } catch (e: Exception) { Log.w(TAG, "removeBond", e) }
    }

    fun startScan() {
        val a = adapter ?: return
        _found.value = emptyList()
        _rssi.value = emptyMap()
        if (a.isDiscovering) a.cancelDiscovery()
        _scanning.value = a.startDiscovery()
    }

    fun stopScan() {
        try { adapter?.cancelDiscovery() } catch (_: SecurityException) {}
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val on = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_ON
                    update { it.copy(bluetoothOn = on) }
                    if (on && hid == null) openProxy()
                    if (!on) { host = null; update { it.copy(connected = null, registered = false) } }
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> _scanning.value = true
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> _scanning.value = false
                BluetoothDevice.ACTION_FOUND -> {
                    val dev = intent.device() ?: return
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                    if (rssi != Short.MIN_VALUE.toInt()) _rssi.value = _rssi.value + (dev.address to rssi)
                    if (dev.name.isNullOrBlank()) return
                    val major = dev.bluetoothClass?.majorDeviceClass
                    // Ocultamos audífonos, relojes y periféricos: buscamos TVs, teléfonos, PCs…
                    if (major == BluetoothClass.Device.Major.AUDIO_VIDEO &&
                        dev.bluetoothClass?.deviceClass?.let { it == BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET || it == BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES } == true
                    ) return
                    val bt = dev.toBt()
                    if (_found.value.none { it.address == bt.address }) _found.value = _found.value + bt
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    val dev = intent.device() ?: return
                    val st = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1)
                    if (dev.address == pendingBondConnect) {
                        if (st == BluetoothDevice.BOND_BONDED) {
                            pendingBondConnect = null
                            update { it.copy(message = null) }
                            hid?.connect(dev)
                        } else if (st == BluetoothDevice.BOND_NONE) {
                            pendingBondConnect = null
                            update { it.copy(connecting = null, message = "No se emparejó con ${dev.safeName()}") }
                        }
                    }
                }
            }
        }
    }

    /** Aplica el perfil de gamepad: nombre Bluetooth del teléfono (si se permite) y nombre del servicio HID. */
    fun applyProfile() {
        val a = adapter ?: return
        val p = Settings.profile.value
        try {
            if (Settings.renameBt.value && p.btName != null) {
                if (Settings.originalBtName == null) Settings.originalBtName = a.name
                a.setName(p.btName)
            } else {
                Settings.originalBtName?.let { a.setName(it); Settings.originalBtName = null }
            }
        } catch (e: SecurityException) { Log.w(TAG, "setName", e) }
        val h = hid ?: return
        if (_state.value.registered) {
            reRegister = true
            try { h.unregisterApp() } catch (e: Exception) { reRegister = false }
        }
    }

    fun clearMessage() = update { it.copy(message = null) }

    fun release() {
        try { hid?.let { h -> host?.let { h.disconnect(it) }; h.unregisterApp() } } catch (_: Exception) {}
        try { hid?.let { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, it) } } catch (_: Exception) {}
        hid = null; host = null
        update { it.copy(registered = false, connected = null, connecting = null) }
    }

    // ---------- Envío de reportes ----------

    private fun send(id: Int, data: ByteArray) {
        val h = hid ?: return
        val d = host ?: return
        try { h.sendReport(d, id, data) } catch (e: Exception) { Log.w(TAG, "sendReport", e) }
    }

    private fun pause(ms: Long) = try { Thread.sleep(ms) } catch (_: InterruptedException) {}

    // Teclado
    fun keyTap(modifier: Int, key: Int) = sender.execute {
        send(HidDescriptor.ID_KEYBOARD, byteArrayOf(modifier.toByte(), 0, key.toByte(), 0, 0, 0, 0, 0))
        pause(18)
        send(HidDescriptor.ID_KEYBOARD, ByteArray(8))
        pause(8)
    }

    fun typeText(text: String, extraMod: Int = 0) {
        var first = true
        for (ch in text) {
            for ((mod, key) in KeyLayouts.taps(ch, Settings.keyLayout.value)) {
                keyTap(mod or (if (first) extraMod else 0), key)
            }
            first = false
        }
    }

    // Control remoto
    fun consumerDown(usage: Int) = sender.execute {
        send(HidDescriptor.ID_CONSUMER, byteArrayOf((usage and 0xFF).toByte(), (usage shr 8 and 0xFF).toByte()))
    }

    fun consumerUp() = sender.execute { send(HidDescriptor.ID_CONSUMER, byteArrayOf(0, 0)) }

    fun keyDown(key: Int) = sender.execute {
        send(HidDescriptor.ID_KEYBOARD, byteArrayOf(0, 0, key.toByte(), 0, 0, 0, 0, 0))
    }

    fun keyUp() = sender.execute { send(HidDescriptor.ID_KEYBOARD, ByteArray(8)) }

    // Mouse
    private var mouseButtons = 0
    private var accX = 0f
    private var accY = 0f
    private var accWheel = 0f
    private var accPan = 0f
    private var mouseQueued = false
    private val mouseLock = Any()

    fun mouseMove(dx: Float, dy: Float) = queueMouse { accX += dx; accY += dy }
    fun mouseScroll(vertical: Float, horizontal: Float) = queueMouse { accWheel += vertical; accPan += horizontal }

    fun mouseButton(button: Int, down: Boolean) = queueMouse {
        val bit = 1 shl button
        mouseButtons = if (down) mouseButtons or bit else mouseButtons and bit.inv()
    }

    fun mouseClick(button: Int) = sender.execute {
        val base = synchronized(mouseLock) { mouseButtons }
        send(HidDescriptor.ID_MOUSE, byteArrayOf((base or (1 shl button)).toByte(), 0, 0, 0, 0))
        pause(30)
        send(HidDescriptor.ID_MOUSE, byteArrayOf(base.toByte(), 0, 0, 0, 0))
    }

    private fun queueMouse(change: () -> Unit) {
        synchronized(mouseLock) {
            change()
            if (mouseQueued) return
            mouseQueued = true
        }
        sender.execute { flushMouse() }
    }

    private fun take(v: Float): Int = v.roundToInt().coerceIn(-127, 127)

    private fun flushMouse() {
        while (true) {
            val report: ByteArray
            synchronized(mouseLock) {
                val x = take(accX); val y = take(accY)
                val w = take(accWheel); val p = take(accPan)
                accX -= x; accY -= y; accWheel -= w; accPan -= p
                report = byteArrayOf(mouseButtons.toByte(), x.toByte(), y.toByte(), w.toByte(), p.toByte())
                val more = take(accX) != 0 || take(accY) != 0 || take(accWheel) != 0 || take(accPan) != 0
                if (!more) mouseQueued = false
            }
            send(HidDescriptor.ID_MOUSE, report)
            synchronized(mouseLock) { if (!mouseQueued) return }
            pause(8)
        }
    }

    // Gamepad
    private var padButtons = 0
    private var padHat = 8
    private val axes = IntArray(4)      // LX, LY, RX, RY  (-127..127)
    private val triggers = IntArray(2)  // L2, R2 (0..255)
    private var padQueued = false
    private val padLock = Any()

    fun padButton(button: Int, down: Boolean) = queuePad {
        padButtons = if (down) padButtons or (1 shl button) else padButtons and (1 shl button).inv()
        if (button == Pad.L2) triggers[0] = if (down) 255 else 0
        if (button == Pad.R2) triggers[1] = if (down) 255 else 0
    }

    /** dir: 0 arriba, 2 derecha, 4 abajo, 6 izquierda (impares = diagonales), 8 = suelta. */
    fun padHat(dir: Int) = queuePad { padHat = dir }

    /** Si el volante (giroscopio) está activo, manda en el eje X de la palanca izquierda. */
    @Volatile private var steer: Float? = null

    fun padStick(right: Boolean, x: Float, y: Float) = queuePad {
        val o = if (right) 2 else 0
        val sx = if (!right) steer ?: x else x
        axes[o] = (sx * 127).roundToInt().coerceIn(-127, 127)
        axes[o + 1] = (y * 127).roundToInt().coerceIn(-127, 127)
    }

    /** Volante: value entre -1 (izquierda) y 1 (derecha); null lo apaga. */
    fun padSteer(value: Float?) = queuePad {
        steer = value
        axes[0] = ((value ?: 0f) * 127).roundToInt().coerceIn(-127, 127)
    }

    /** Gatillo analógico L2/R2: value entre 0 y 1. */
    fun padTrigger(right: Boolean, value: Float) = queuePad {
        val i = if (right) 1 else 0
        triggers[i] = (value * 255).roundToInt().coerceIn(0, 255)
        val bit = 1 shl (if (right) Pad.R2 else Pad.L2)
        padButtons = if (value > 0.35f) padButtons or bit else padButtons and bit.inv()
    }

    fun padReset() = queuePad {
        steer = null
        padButtons = 0; padHat = 8; axes.fill(0); triggers.fill(0)
    }

    private fun queuePad(change: () -> Unit) {
        synchronized(padLock) {
            change()
            if (padQueued) return
            padQueued = true
        }
        sender.execute {
            val r: ByteArray
            synchronized(padLock) {
                padQueued = false
                r = byteArrayOf(
                    (padButtons and 0xFF).toByte(), (padButtons shr 8 and 0xFF).toByte(),
                    padHat.toByte(),
                    axes[0].toByte(), axes[1].toByte(), axes[2].toByte(), axes[3].toByte(),
                    triggers[0].toByte(), triggers[1].toByte(),
                )
            }
            send(HidDescriptor.ID_GAMEPAD, r)
        }
    }

    // ---------- utilidades ----------

    private fun prefs() = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun lastAddress(): String? = prefs()?.getString(KEY_LAST, null)
    private fun saveLast(a: String?) { prefs()?.edit()?.putString(KEY_LAST, a)?.apply() }
    private fun lastDevice(): BluetoothDevice? {
        val addr = lastAddress() ?: return null
        val d = adapter?.getRemoteDevice(addr) ?: return null
        return if (d.bondState == BluetoothDevice.BOND_BONDED) d else null
    }

    private fun BluetoothDevice.safeName(): String = try { name ?: address } catch (_: SecurityException) { address }
    private fun BluetoothDevice.toBt() = BtDevice(address, safeName(), bondState == BluetoothDevice.BOND_BONDED)

    @Suppress("DEPRECATION")
    private fun Intent.device(): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        else getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
}
