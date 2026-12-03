package com.controlbt

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.controlbt.data.Settings
import com.controlbt.hid.HidManager
import com.controlbt.ui.App

class MainActivity : ComponentActivity() {

    val permissionsGranted = mutableStateOf(false)

    /** Pestaña que se pidió abrir (por ejemplo desde el widget). */
    val requestedTab = mutableStateOf<Int?>(null)

    private fun handleIntent(intent: Intent?) {
        val address = intent?.getStringExtra(com.controlbt.widget.RecentWidget.EXTRA_ADDRESS) ?: return
        intent.removeExtra(com.controlbt.widget.RecentWidget.EXTRA_ADDRESS)
        requestedTab.value = Settings.tabFor(address) ?: if (Settings.modeFor(address) == true) 2 else 0
        if (permissionsGranted.value) HidManager.connectWhenReady(address)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        checkPermissions()
    }

    private val enableBt = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        HidManager.start(this)
    }

    private val discoverable = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    private fun neededPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 31) arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
        ) + (if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray())
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun checkPermissions() {
        val connectOk = Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        permissionsGranted.value = connectOk
        if (connectOk) {
            HidManager.start(this)
            HidService.start(this)
        }
    }

    private val closeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context, i: Intent) { finishAndRemoveTask() }
    }

    fun requestPermissions() = permLauncher.launch(neededPermissions())

    fun requestEnableBluetooth() {
        try { enableBt.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } catch (_: Exception) {}
    }

    fun makeDiscoverable() {
        try {
            discoverable.launch(
                Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                    .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
            )
        } catch (_: Exception) {}
    }

    fun setLandscape(landscape: Boolean) {
        requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Settings.init(this)
        ContextCompat.registerReceiver(
            this, closeReceiver, android.content.IntentFilter(HidService.ACTION_CLOSE_APP), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        checkPermissions()
        if (!permissionsGranted.value) requestPermissions()
        handleIntent(intent)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF4FC3F7),
                    onPrimary = Color(0xFF00141F),
                    background = Color(0xFF10141A),
                    surface = Color(0xFF10141A),
                    surfaceVariant = Color(0xFF1E252E),
                    onSurface = Color(0xFFE6EAF0),
                )
            ) {
                App(this)
            }
        }
    }

    override fun onDestroy() {
        try { unregisterReceiver(closeReceiver) } catch (_: Exception) {}
        super.onDestroy()
        // La conexión sigue viva en HidService; se cierra desde la notificación.
    }
}
