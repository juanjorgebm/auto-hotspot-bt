package com.controlbt.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.controlbt.BuildConfig
import com.controlbt.data.Profiles
import com.controlbt.data.Settings
import com.controlbt.hid.HidManager
import com.controlbt.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

/** Estado del actualizador, compartido entre el aviso al abrir la app y la pantalla de Configuración. */
class UpdateUi {
    var release by mutableStateOf<Updater.Release?>(null)
    var status by mutableStateOf<String?>(null)
    var progress by mutableIntStateOf(-2)   // -2 = sin descarga
    var busy by mutableStateOf(false)
    var showDialog by mutableStateOf(false)
    private var downloaded: File? = null

    fun check(scope: CoroutineScope, silent: Boolean) {
        if (busy) return
        busy = true
        if (!silent) status = "Buscando actualización…"
        scope.launch {
            try {
                val r = Updater.check()
                release = r
                if (r.isNewer) {
                    status = "Hay una versión nueva: ${r.versionName}"
                    showDialog = silent
                } else if (!silent) status = "Ya tienes la versión más reciente."
            } catch (e: Exception) {
                if (!silent) status = "No se pudo revisar: ${e.message ?: "sin conexión"}"
            } finally { busy = false }
        }
    }

    fun update(context: Context, scope: CoroutineScope) {
        val r = release ?: return
        downloaded?.let { if (it.exists()) { Updater.install(context, it); return } }
        if (busy) return
        busy = true
        status = "Descargando ${r.versionName}…"
        progress = 0
        scope.launch {
            try {
                val f = Updater.download(context, r) { progress = it }
                downloaded = f
                status = "Descargada. Toca Instalar en la ventana de Android."
                if (!Updater.install(context, f)) {
                    status = "Permite \"Instalar apps desconocidas\" para Control BT y vuelve a tocar Actualizar."
                }
            } catch (e: Exception) {
                status = "Falló la descarga: ${e.message ?: "sin conexión"}"
            } finally { busy = false; progress = -2 }
        }
    }
}

@Composable
fun UpdateDialog(ui: UpdateUi) {
    val r = ui.release ?: return
    if (!ui.showDialog) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { ui.showDialog = false },
        title = { Text("Hay una versión nueva") },
        text = {
            Text("Control BT ${r.versionName} está disponible (tienes la ${BuildConfig.VERSION_NAME})." +
                if (r.notes.isNotBlank()) "\n\nNovedades: ${r.notes}" else "")
        },
        confirmButton = { Button(onClick = { ui.showDialog = false; ui.update(ctx, scope) }) { Text("Actualizar") } },
        dismissButton = { TextButton(onClick = { ui.showDialog = false }) { Text("Después") } },
    )
}

@Composable
fun SettingsScreen(ui: UpdateUi) {
    val profile by Settings.profile.collectAsState()
    val rename by Settings.renameBt.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Configuración", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Section("Modo del control") {
            val pc by Settings.pcMode.collectAsState()
            for ((value, title, desc) in listOf(
                Triple(false, "Completo", "Control de TV, teclado, mouse y gamepad. Ideal para Chromecast, Android TV y juegos."),
                Triple(true, "Computadora y escritorio remoto", "Solo teclado, mouse y teclas multimedia, sin gamepad. Úsalo con el Escritorio remoto de Chrome, navegadores y computadoras."),
            )) {
                Row(
                    Modifier.fillMaxWidth().clickable { if (pc != value) { Settings.setPcMode(value); HidManager.applyProfile() } },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = pc == value, onClick = { if (pc != value) { Settings.setPcMode(value); HidManager.applyProfile() } })
                    Column {
                        Text(title)
                        Text(desc, style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6))
                    }
                }
            }
            Text(
                "Cada aparato recuerda su modo: al elegirlo en el menú de arriba, la app cambia de modo sola. " +
                    "Solo la primera vez que cambies el modo de un aparato, en ese aparato ve a Bluetooth, toca \"Olvidar\" sobre este teléfono y vuelve a emparejarlo.",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFB300),
            )
        }

        Section("Tipo de control (gamepad)") {
            Text(
                "Cambia los nombres de los botones y el nombre con el que la TV ve tu control.",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6),
            )
            for (p in Profiles.all) {
                Row(
                    Modifier.fillMaxWidth().clickable {
                        Settings.setProfile(p.id); HidManager.applyProfile()
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = profile.id == p.id, onClick = { Settings.setProfile(p.id); HidManager.applyProfile() })
                    Column {
                        Text(p.title)
                        Text(
                            p.face.joinToString(" ") + "  ·  " + listOf(p.l1, p.r1, p.l2, p.r2).joinToString(" "),
                            style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6),
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Usar el nombre Bluetooth del control")
                    Text(
                        "Cambia el nombre Bluetooth del teléfono a \"${profile.btName ?: "su nombre original"}\" " +
                            "para que la TV lo muestre así. Al volver a Genérico o apagar esto se restaura el nombre original. " +
                            "Si ya estaba emparejado, puede que tengas que olvidarlo y emparejar de nuevo para que la TV vea el nombre nuevo.",
                        style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6),
                    )
                }
                Switch(checked = rename, onCheckedChange = { Settings.setRenameBt(it); HidManager.applyProfile() })
            }
            Text(
                "Nota: Android no permite que una app cambie la identidad de fábrica (fabricante y modelo) que lleva el Bluetooth, " +
                    "así que la TV y los juegos lo reconocen como un gamepad estándar con la distribución de Xbox, " +
                    "que es la que entienden prácticamente todos los juegos de Android.",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6),
            )
        }

        Section("Teclado") {
            val kl by Settings.keyLayout.collectAsState()
            Text(
                "Elige la misma distribución que tiene configurada el aparato que recibe (en Android: Ajustes › Teclado físico; en Windows: Idioma y región). Así salen bien la ñ, las tildes, ¿, ¡ y @.",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6),
            )
            for ((id, name) in com.controlbt.hid.KeyLayouts.names) {
                Row(Modifier.fillMaxWidth().clickable { Settings.setKeyLayout(id) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = kl == id, onClick = { Settings.setKeyLayout(id) })
                    Text(name)
                }
            }
        }

        Section("Vibración") {
            val vib by Settings.vibrate.collectAsState()
            val lvl by Settings.vibrateLevel.collectAsState()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Vibrar al tocar los botones (control de TV, teclado, mouse y gamepad)", Modifier.weight(1f))
                Switch(checked = vib, onCheckedChange = { Settings.setVibrate(it) })
            }
            if (vib) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((n, name) in listOf(1 to "Suave", 2 to "Media", 3 to "Fuerte")) {
                        androidx.compose.material3.FilterChip(
                            selected = lvl == n,
                            onClick = { Settings.setVibrateLevel(n); com.controlbt.data.Haptics.tap() },
                            label = { Text(name) },
                        )
                    }
                }
            }
        }

        Section("Gatillos y volante") {
            val analog by Settings.analogTriggers.collectAsState()
            val angle by Settings.steerAngle.collectAsState()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Gatillos L2/R2 progresivos")
                    Text("Toca más abajo en el botón (o desliza el dedo hacia abajo) para apretar más fuerte.",
                        style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6))
                }
                Switch(checked = analog, onCheckedChange = { Settings.setAnalogTriggers(it) })
            }
            Text("Volante: cuánto hay que girar el teléfono para doblar al máximo", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((a, name) in listOf(20 to "Poco (20°)", 35 to "Medio (35°)", 50 to "Mucho (50°)")) {
                    androidx.compose.material3.FilterChip(selected = angle == a, onClick = { Settings.setSteerAngle(a) }, label = { Text(name) })
                }
            }
            Text("El volante se enciende en la pestaña Gamepad (abajo, \"Volante\") y mueve la palanca izquierda.",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6))
        }

        Section("Botones del gamepad") {
            Text("En la pestaña Gamepad toca \"Editar\" para moverlos y cambiarles el tamaño. Con el nombre de la distribución (abajo a la izquierda) puedes crear una para cada juego y cambiar entre ellas.", style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { Settings.resetLayout() }) { Text("Volver la distribución actual a la de fábrica") }
        }

        Section("Actualizaciones") {
            Text("Versión instalada: ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
            ui.status?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
            if (ui.progress >= 0) LinearProgressIndicator(progress = { ui.progress / 100f }, modifier = Modifier.fillMaxWidth())
            else if (ui.progress == -1) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { ui.check(scope, silent = false) }, enabled = !ui.busy) { Text("Buscar actualización") }
                if (ui.release?.isNewer == true) {
                    Button(onClick = { ui.update(ctx, scope) }, enabled = !ui.busy) { Text("Actualizar a ${ui.release?.versionName}") }
                }
            }
            Text(
                "Las actualizaciones se instalan encima de la app: no hace falta borrarla y no pierdes tu configuración.",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A97A6),
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "Control BT ${BuildConfig.VERSION_NAME}\nDesarrollado por Geek Nativo",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFB8C4D0),
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}
