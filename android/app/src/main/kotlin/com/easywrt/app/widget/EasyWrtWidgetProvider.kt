package com.easywrt.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import com.easywrt.app.R
import com.easywrt.app.data.DashboardSnapshot
import com.easywrt.app.data.fmtRate

class EasyWrtWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val prefs = context.getSharedPreferences("easywrt_widget", Context.MODE_PRIVATE)
        val host = prefs.getString("host", "EasyWRT") ?: "EasyWRT"
        val down = prefs.getString("down", "0 bps") ?: "0 bps"
        val up = prefs.getString("up", "0 bps") ?: "0 bps"
        val clients = prefs.getString("clients", "0 online") ?: "0 online"
        val blocked = prefs.getString("blocked", "—") ?: "—"
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_easywrt).apply {
                setTextViewText(R.id.w_host, host)
                setTextViewText(R.id.w_down, "↓ $down")
                setTextViewText(R.id.w_up, "↑ $up")
                setTextViewText(R.id.w_clients, clients)
                setTextViewText(R.id.w_blocked, "Blocked: $blocked")
            }
            manager.updateAppWidget(id, views)
        }
    }

    companion object {
        fun pushSnapshot(context: Context, snap: DashboardSnapshot) {
            if (snap.updatedAtMs == 0L) return
            val down = fmtRate(snap.clients.sumOf { it.downBps })
            val up = fmtRate(snap.clients.sumOf { it.upBps })
            val online = snap.clients.count { it.online }
            val blocked = if (snap.adblock.running) "${snap.adblock.blockedPct}%" else "Off"
            context.getSharedPreferences("easywrt_widget", Context.MODE_PRIVATE).edit()
                .putString("host", snap.board.hostname)
                .putString("down", down)
                .putString("up", up)
                .putString("clients", "$online online")
                .putString("blocked", blocked)
                .apply()

            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, EasyWrtWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                EasyWrtWidgetProvider().onUpdate(context, mgr, ids)
            }
        }
    }
}
