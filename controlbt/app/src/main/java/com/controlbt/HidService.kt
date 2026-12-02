package com.controlbt

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.controlbt.hid.HidManager
import com.controlbt.hid.HidState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Mantiene vivo el control Bluetooth aunque salgas de la app o se apague la pantalla.
 * Muestra una notificación con el dispositivo conectado y botones para desconectar o cerrar.
 */
class HidService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Control conectado", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
        )
        startInForeground(build(HidManager.state.value))
        scope.launch {
            HidManager.state
                .map { Triple(it.connected?.name, it.connecting, it.registered) }
                .distinctUntilChanged()
                .collect { nm.notify(ID, build(HidManager.state.value)) }
        }
    }

    private fun startInForeground(n: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            else startForeground(ID, n)
        } catch (e: Exception) {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> HidManager.disconnect()
            ACTION_STOP -> {
                HidManager.release()
                sendBroadcast(Intent(ACTION_CLOSE_APP).setPackage(packageName))
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun build(s: HidState): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        fun action(a: String, code: Int) = PendingIntent.getService(
            this, code, Intent(this, HidService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE,
        )
        val text = when {
            s.connected != null -> "Conectado a ${s.connected.name}"
            s.connecting != null -> "Conectando con ${s.connecting}…"
            else -> "Sin conectar · toca para elegir un dispositivo"
        }
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_control)
            .setContentTitle("Control BT")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
        if (s.connected != null) {
            b.addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "Desconectar", action(ACTION_DISCONNECT, 1)).build())
        }
        b.addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, "Cerrar Control BT", action(ACTION_STOP, 2)).build())
        return b.build()
    }

    companion object {
        private const val CHANNEL = "control"
        private const val ID = 7
        const val ACTION_DISCONNECT = "com.controlbt.DISCONNECT"
        const val ACTION_STOP = "com.controlbt.STOP"
        const val ACTION_CLOSE_APP = "com.controlbt.CLOSE_APP"

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, HidService::class.java))
            } catch (_: Exception) {}
        }
    }
}
