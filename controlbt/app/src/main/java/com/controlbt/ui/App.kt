package com.controlbt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.SignalCellularAlt1Bar
import androidx.compose.material.icons.filled.SignalCellularAlt2Bar
import androidx.compose.material.icons.filled.SignalCellularOff
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.controlbt.MainActivity
import com.controlbt.hid.BtDevice
import com.controlbt.hid.HidManager
import com.controlbt.hid.HidState

private data class Tab(val title: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("TV", Icons.Filled.SettingsRemote),
    Tab("Teclado", Icons.Filled.Keyboard),
    Tab("Mouse", Icons.Filled.Mouse),
    Tab("Gamepad", Icons.Filled.SportsEsports),
    Tab("Ajustes", Icons.Filled.Tune),
)

@Composable
fun App(activity: MainActivity) {
    val state by HidManager.state.collectAsState()
    val granted by activity.permissionsGranted
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showDevices by rememberSaveable { mutableStateOf(false) }

    val updates = remember { UpdateUi() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(Unit) { updates.check(scope, silent = true) }
    UpdateDialog(updates)

    // Abrir la pestaña pedida (desde el widget) y recordar la pestaña usada con cada aparato.
    val requested by activity.requestedTab
    LaunchedEffect(requested) {
        requested?.let { tab = it; showDevices = false; activity.requestedTab.value = null }
    }

    LaunchedEffect(tab, showDevices) { activity.setLandscape(tab == 3 && !showDevices) }
    // La primera vez sin dispositivo conectado, abrimos la pantalla de conexión.
    LaunchedEffect(state.registered) {
        if (state.registered && state.connected == null && state.connecting == null) {
            kotlinx.coroutines.delay(1500)
            if (HidManager.state.value.connected == null && HidManager.state.value.connecting == null) showDevices = true
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            when {
                !granted -> Centered("Control BT necesita permiso de Bluetooth para funcionar como control.", "Dar permiso") { activity.requestPermissions() }
                !state.supported -> Centered(state.message ?: "Este teléfono no puede funcionar como control Bluetooth.", null) {}
                !state.bluetoothOn -> Centered("Enciende el Bluetooth del teléfono.", "Encender Bluetooth") { activity.requestEnableBluetooth() }
                showDevices -> DevicesScreen(activity, state, onClose = { showDevices = false })
                else -> {
                    TopBar(state, tab, onTab = { t -> tab = t; state.connected?.let { com.controlbt.data.Settings.rememberTab(it.address, t) } }, onDevices = { showDevices = true })
                    Box(Modifier.weight(1f)) {
                        when (tab) {
                            0 -> TvScreen()
                            1 -> KeyboardScreen()
                            2 -> MouseScreen()
                            3 -> GamepadScreen()
                            else -> SettingsScreen(updates)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Centered(text: String, button: String?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Bluetooth, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (button != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onClick) { Text(button) }
        }
    }
}

@Composable
private fun TopBar(state: HidState, tab: Int, onTab: (Int) -> Unit, onDevices: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var menu by remember { mutableStateOf(false) }
        Box(Modifier.weight(1f)) {
        DeviceMenu(menu, state, onDismiss = { menu = false }, onMore = { menu = false; onDevices() })
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { menu = true }.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val (color, text) = when {
                state.connected != null -> Color(0xFF4CAF50) to state.connected.name
                state.connecting != null -> Color(0xFFFFB300) to "Conectando con ${state.connecting}…"
                !state.registered -> Color(0xFF9E9E9E) to "Preparando…"
                else -> Color(0xFFE57373) to "Sin conectar · elegir"
            }
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
            Text(text, maxLines = 1, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Icon(Icons.Filled.ArrowDropDown, null, tint = Color(0xFF8A97A6))
        }
        }
        tabs.forEachIndexed { i, t ->
            val sel = i == tab
            Column(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .background(if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onTab(i) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(t.icon, t.title, tint = if (sel) MaterialTheme.colorScheme.primary else Color(0xFF8A97A6))
                Text(t.title, style = MaterialTheme.typography.labelSmall, color = if (sel) MaterialTheme.colorScheme.primary else Color(0xFF8A97A6))
            }
        }
    }
}

@Composable
private fun DevicesScreen(activity: MainActivity, state: HidState, onClose: () -> Unit) {
    val found by HidManager.found.collectAsState()
    val scanning by HidManager.scanning.collectAsState()
    val rssi by HidManager.rssi.collectAsState()
    var bondedRaw by remember { mutableStateOf(HidManager.bondedDevices()) }
    LaunchedEffect(state.connected, scanning) { bondedRaw = HidManager.bondedDevices() }
    val bonded = sortBySignal(bondedRaw, rssi, state.connected?.address)
    // Al abrir esta pantalla buscamos para medir la señal de cada dispositivo.
    androidx.compose.runtime.DisposableEffect(Unit) {
        HidManager.startScan()
        onDispose { HidManager.stopScan() }
    }
    // Se cierra sola solo cuando se conecta a un dispositivo distinto del que había al abrirla.
    val initial = remember { state.connected?.address }
    LaunchedEffect(state.connected) {
        val c = state.connected
        if (c != null && c.address != initial) onClose()
    }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
            Text("Conectar con la TV", style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                state.message?.let {
                    Text(it, color = Color(0xFFFFB300), modifier = Modifier.padding(bottom = 8.dp))
                }
                if (state.connected != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Conectado a ${state.connected.name}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        OutlinedButton(onClick = { HidManager.disconnect() }) { Text("Desconectar") }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "El control funciona con un dispositivo a la vez. Para cambiar, toca el nombre de arriba en la pantalla principal y elige otro: se desconecta del anterior y se conecta al nuevo.",
                            style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6),
                        )
                        Text("Primera vez (emparejar)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "1. En la TV o Chromecast abre Configuración › Controles remotos y accesorios › Vincular control remoto o accesorio.\n" +
                                "2. Aquí toca \"Hacer visible\" y acepta.\n" +
                                "3. Elige este teléfono en la lista de la TV y acepta el código en ambos.\n\n" +
                                "Si la TV no lo encuentra, toca \"Buscar\" aquí y elige la TV de la lista.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { activity.makeDiscoverable() }) { Text("Hacer visible") }
                            OutlinedButton(onClick = { if (scanning) HidManager.stopScan() else HidManager.startScan() }) {
                                Text(if (scanning) "Detener búsqueda" else "Buscar")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Dispositivos emparejados (toca para conectar)", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Ordenados por señal. Algunos aparatos (como muchas TV) solo muestran su señal cuando están en modo de vincular; los demás aparecen con —.",
                    style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6),
                )
            }
            if (bonded.isEmpty()) item { Text("Ninguno todavía.", color = Color(0xFF8A97A6)) }
            items(bonded, key = { "b" + it.address }) { d -> DeviceRow(d, state, rssi[d.address]) }
            item {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Encontrados cerca", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    if (scanning) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }
            val newOnes = sortBySignal(found.filter { f -> bonded.none { it.address == f.address } }, rssi, null)
            if (newOnes.isEmpty()) item {
                Text(if (scanning) "Buscando…" else "Toca \"Buscar\" para ver dispositivos cercanos.", color = Color(0xFF8A97A6))
            }
            items(newOnes, key = { "f" + it.address }) { d -> DeviceRow(d, state, rssi[d.address]) }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun DeviceRow(d: BtDevice, state: HidState, rssi: Int?) {
    val isConnected = state.connected?.address == d.address
    Surface(
        color = if (isConnected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().clickable { HidManager.connect(d.address) },
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            SignalIcon(rssi)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.name, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        isConnected -> "Conectado"
                        state.connecting == d.name -> "Conectando…"
                        d.bonded -> "Emparejado"
                        else -> "Toca para emparejar"
                    },
                    style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6),
                )
            }
            if (d.bonded && !isConnected) TextButton(onClick = { HidManager.forget(d.address) }) { Text("Olvidar") }
        }
    }
}

/** Menú rápido: tocar un dispositivo emparejado lo conecta (y suelta el anterior). */
@Composable
private fun DeviceMenu(expanded: Boolean, state: HidState, onDismiss: () -> Unit, onMore: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        val rssi by HidManager.rssi.collectAsState()
        // Mientras el menú está abierto, buscamos para medir la señal.
        androidx.compose.runtime.DisposableEffect(Unit) {
            HidManager.startScan()
            onDispose { HidManager.stopScan() }
        }
        val raw = remember(expanded, state.connected) { HidManager.bondedDevices() }
        val devices = sortBySignal(raw, rssi, state.connected?.address)
        Text(
            "Usar el control con:", style = MaterialTheme.typography.labelMedium, color = Color(0xFF8A97A6),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        if (devices.isEmpty()) {
            Text("No hay dispositivos emparejados", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        for (d in devices) {
            val isConn = state.connected?.address == d.address
            val isConnecting = !isConn && state.connecting == d.name
            DropdownMenuItem(
                text = {
                    Column {
                        Text(d.name, fontWeight = if (isConn) FontWeight.Bold else FontWeight.Normal)
                        if (isConn || isConnecting) Text(
                            if (isConn) "Conectado" else "Conectando…",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isConn) Color(0xFF4CAF50) else Color(0xFFFFB300),
                        )
                    }
                },
                leadingIcon = {
                    if (isConn) Icon(Icons.Filled.Check, null, tint = Color(0xFF4CAF50))
                    else Icon(Icons.Filled.Bluetooth, null, tint = Color(0xFF8A97A6))
                },
                trailingIcon = { SignalIcon(rssi[d.address]) },
                onClick = { if (!isConn) HidManager.connect(d.address); onDismiss() },
            )
        }
        HorizontalDivider()
        if (state.connected != null) {
            DropdownMenuItem(text = { Text("Desconectar de ${state.connected.name}") }, onClick = { HidManager.disconnect(); onDismiss() })
        }
        DropdownMenuItem(text = { Text("Emparejar uno nuevo / más opciones…") }, onClick = onMore)
    }
}

/** Ordena: conectado primero, luego por señal (más fuerte arriba), los que no tienen señal al final. */
private fun sortBySignal(list: List<BtDevice>, rssi: Map<String, Int>, connected: String?): List<BtDevice> =
    list.sortedWith(
        compareByDescending<BtDevice> { it.address == connected }
            .thenByDescending { rssi[it.address] ?: Int.MIN_VALUE }
            .thenBy { it.name.lowercase() }
    )

@Composable
private fun SignalIcon(rssi: Int?) {
    val (icon, color) = when {
        rssi == null -> Icons.Filled.SignalCellularOff to Color(0xFF5D6B7A)
        rssi >= -65 -> Icons.Filled.SignalCellularAlt to Color(0xFF4CAF50)
        rssi >= -78 -> Icons.Filled.SignalCellularAlt2Bar to Color(0xFFFFB300)
        rssi >= -88 -> Icons.Filled.SignalCellularAlt1Bar to Color(0xFFFF7043)
        else -> Icons.Filled.SignalCellularAlt1Bar to Color(0xFFE57373)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = "Señal", tint = color, modifier = Modifier.size(22.dp))
        Text(if (rssi == null) "—" else "$rssi dBm", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A97A6))
    }
}
