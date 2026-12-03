package com.controlbt.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.controlbt.MainActivity
import com.controlbt.R
import com.controlbt.data.Settings
import com.controlbt.hid.HidManager

/**
 * Widget con los últimos aparatos a los que se conectó el control. Es una lista: mientras más alto
 * sea el widget en la pantalla de inicio, más aparatos se ven. Al tocar uno, abre la app, se conecta
 * a ese aparato y muestra la pantalla que se usó la última vez con él.
 */
class RecentWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, build(context, id))
        manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
    }

    companion object {
        const val EXTRA_ADDRESS = "com.controlbt.ADDRESS"

        private fun build(context: Context, id: Int): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_recent)
            val svc = Intent(context, RecentWidgetService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            svc.data = Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME))
            @Suppress("DEPRECATION")
            views.setRemoteAdapter(R.id.widget_list, svc)
            views.setEmptyView(R.id.widget_list, R.id.widget_empty)

            val open = PendingIntent.getActivity(
                context, 100, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_title, open)
            views.setOnClickPendingIntent(R.id.widget_empty, open)

            // Plantilla para los elementos: cada uno completa la dirección del aparato.
            val template = PendingIntent.getActivity(
                context, 101,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setPendingIntentTemplate(R.id.widget_list, template)
            return views
        }

        /** Vuelve a dibujar todos los widgets (al conectar o desconectar). */
        fun refresh(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            val ids = m.getAppWidgetIds(ComponentName(context, RecentWidget::class.java))
            if (ids.isNotEmpty()) m.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
        }
    }
}

class RecentWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(val context: Context) : RemoteViewsFactory {
        private var items: List<Settings.Recent> = emptyList()

        override fun onCreate() {}
        override fun onDataSetChanged() { items = Settings.recents(context) }
        override fun onDestroy() {}
        override fun getCount() = items.size
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = position.toLong()
        override fun hasStableIds() = false

        override fun getViewAt(position: Int): RemoteViews {
            val r = items.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_recent_item)
            val v = RemoteViews(context.packageName, R.layout.widget_recent_item)
            v.setTextViewText(R.id.item_name, r.name)
            val connected = HidManager.state.value.connected?.address == r.address
            val sub = if (connected) "Conectado" else
                "Última vez " + DateUtils.getRelativeTimeSpanString(r.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
            v.setTextViewText(R.id.item_sub, sub)
            v.setTextColor(R.id.item_sub, if (connected) 0xFF4CAF50.toInt() else 0xFF8A97A6.toInt())
            v.setOnClickFillInIntent(R.id.item_root, Intent().putExtra(RecentWidget.EXTRA_ADDRESS, r.address))
            return v
        }
    }
}
