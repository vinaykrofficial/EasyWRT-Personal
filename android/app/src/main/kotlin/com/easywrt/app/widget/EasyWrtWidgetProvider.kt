package com.easywrt.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.easywrt.app.MainActivity
import com.easywrt.app.R
import com.easywrt.app.data.DashboardSnapshot
import com.easywrt.app.data.EasyWrtStore
import com.easywrt.app.data.UbusClient
import com.easywrt.app.data.fmtBytes
import com.easywrt.app.data.fmtRate
import com.easywrt.app.data.fmtUptime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class EasyWrtWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetLiveService.start(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetLiveService.stop(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH, ACTION_TOGGLE_ADBLOCK -> {
                WidgetLiveService.start(context)
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching {
                        val cfg = EasyWrtStore(context).loadConfig()
                        if (cfg.host.isNotBlank() && cfg.password.isNotBlank()) {
                            val client = UbusClient(cfg)
                            if (client.login().isSuccess) {
                                if (intent.action == ACTION_TOGGLE_ADBLOCK) {
                                    val prefs = context.getSharedPreferences("easywrt_widget", Context.MODE_PRIVATE)
                                    val active = prefs.getBoolean("ab_active", false)
                                    client.runAdblockAction(if (active) "pause" else "resume")
                                }
                                val snap = client.fetchSnapshot()
                                val pingObj = client.call("cortex.isp", "status")
                                val pingMs = pingObj?.optDouble("ping_ms", -1.0)?.takeIf { it > 0.0 }
                                pushSnapshot(context, snap, pingMs)
                            }
                        }
                    }
                    pending.finish()
                }
            }
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isNotEmpty()) {
            WidgetLiveService.start(context)
        }
        renderWidgets(context, manager, ids)
    }

    companion object {
        const val ACTION_REFRESH = "com.easywrt.app.widget.ACTION_REFRESH"
        const val ACTION_TOGGLE_ADBLOCK = "com.easywrt.app.widget.ACTION_TOGGLE_ADBLOCK"
        private const val ACTIVE_THRESHOLD_BPS = 5_000.0

        private fun fmtEntries(n: Long): String = when {
            n >= 1_000_000L -> String.format(Locale.US, "%.1fM", n / 1_000_000.0)
            n >= 1_000L -> String.format(Locale.US, "%dK", n / 1_000L)
            else -> "$n"
        }

        fun renderWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val prefs = context.getSharedPreferences("easywrt_widget", Context.MODE_PRIVATE)
            val host = prefs.getString("host", "EasyWRT") ?: "EasyWRT"
            val uptime = prefs.getString("uptime", "").orEmpty()
            val ping = prefs.getString("ping", "").orEmpty()
            val updated = prefs.getString("updated", "").orEmpty()
            val down = prefs.getString("down", "0 bps") ?: "0 bps"
            val up = prefs.getString("up", "0 bps") ?: "0 bps"
            val downActive = prefs.getBoolean("down_active", false)
            val upActive = prefs.getBoolean("up_active", false)
            val flashPhase = prefs.getBoolean("flash_phase", false)
            val clients = prefs.getString("clients", "0 online") ?: "0 online"
            val clientsSub = prefs.getString("clients_sub", "").orEmpty()
            val abActive = prefs.getBoolean("ab_active", false)
            val abInstalled = prefs.getBoolean("ab_installed", false)
            val abPct = prefs.getInt("ab_pct", 0)
            val abBlockedLabel = prefs.getString("blocked", "—") ?: "—"
            val abDetail = prefs.getString("ab_detail", "Open app to sync stats") ?: "Open app to sync stats"
            val ram = prefs.getString("ram", "—") ?: "—"
            val load = prefs.getString("load", "").orEmpty()
            val dataTotal = prefs.getString("data_total", "—") ?: "—"
            val dataSplit = prefs.getString("data_split", "↓ — · ↑ —") ?: "↓ — · ↑ —"
            val wanIp = prefs.getString("wan_ip", "—") ?: "—"
            val isp = prefs.getString("isp", "").orEmpty()

            val downBg = if (downActive && flashPhase) R.drawable.widget_flash_down else R.drawable.widget_flash_idle
            val upBg = if (upActive && flashPhase) R.drawable.widget_flash_up else R.drawable.widget_flash_idle
            val downColor = context.getColor(if (downActive) R.color.w_down else R.color.w_text1)
            val upColor = context.getColor(if (upActive) R.color.w_up else R.color.w_text1)

            val openAppIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val refreshIntent = PendingIntent.getBroadcast(
                context,
                1,
                Intent(context, EasyWrtWidgetProvider::class.java).apply { action = ACTION_REFRESH },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val toggleAbIntent = PendingIntent.getBroadcast(
                context,
                2,
                Intent(context, EasyWrtWidgetProvider::class.java).apply { action = ACTION_TOGGLE_ADBLOCK },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_easywrt).apply {
                    setTextViewText(R.id.w_host, host)
                    setTextViewText(R.id.w_uptime, uptime)
                    if (ping.isNotBlank()) {
                        setViewVisibility(R.id.w_ping, View.VISIBLE)
                        setTextViewText(R.id.w_ping, ping)
                    } else {
                        setViewVisibility(R.id.w_ping, View.GONE)
                    }
                    setTextViewText(R.id.w_updated, updated)
                    setInt(R.id.w_down_box, "setBackgroundResource", downBg)
                    setInt(R.id.w_up_box, "setBackgroundResource", upBg)
                    setTextViewText(R.id.w_down, down)
                    setTextColor(R.id.w_down, downColor)
                    setTextViewText(R.id.w_up, up)
                    setTextColor(R.id.w_up, upColor)
                    setTextViewText(R.id.w_blocked, abBlockedLabel)
                    setTextColor(
                        R.id.w_blocked,
                        context.getColor(if (abActive) R.color.w_accent else R.color.w_warn)
                    )
                    setViewVisibility(R.id.w_ab_toggle, if (abInstalled) View.VISIBLE else View.GONE)
                    setTextViewText(R.id.w_ab_toggle, if (abActive) "Pause" else "Resume")
                    setProgressBar(R.id.w_ab_bar, 100, abPct.coerceIn(0, 100), false)
                    setTextViewText(R.id.w_ab_detail, abDetail)
                    setTextViewText(R.id.w_data_total, dataTotal)
                    setTextViewText(R.id.w_data_split, dataSplit)
                    setTextViewText(R.id.w_clients, clients)
                    setTextViewText(R.id.w_clients_sub, clientsSub)
                    setTextViewText(R.id.w_ram, ram)
                    setTextViewText(R.id.w_load, load)
                    setTextViewText(R.id.w_wan_ip, wanIp)
                    setTextViewText(R.id.w_isp, isp)
                    setOnClickPendingIntent(R.id.w_root, openAppIntent)
                    setOnClickPendingIntent(R.id.w_refresh, refreshIntent)
                    setOnClickPendingIntent(R.id.w_ab_toggle, toggleAbIntent)
                }
                manager.updateAppWidget(id, views)
            }
        }

        fun pushSnapshot(context: Context, snap: DashboardSnapshot, pingMs: Double? = null) {
            if (snap.updatedAtMs == 0L) return
            val prefs = context.getSharedPreferences("easywrt_widget", Context.MODE_PRIVATE)
            val wanPort = snap.ports.firstOrNull { it.device.startsWith("wan", ignoreCase = true) || it.label.equals("wan", ignoreCase = true) }
                ?: snap.ports.maxByOrNull { it.rxBytes + it.txBytes }
            val rxBytes = wanPort?.rxBytes ?: 0L
            val txBytes = wanPort?.txBytes ?: 0L
            val totalBytes = rxBytes + txBytes

            // Compute live speed from WAN byte deltas, falling back to sum of client rates.
            val nowMs = System.currentTimeMillis()
            val prevTs = prefs.getLong("prev_wan_ts", 0L)
            val prevRx = prefs.getLong("prev_wan_rx", 0L)
            val prevTx = prefs.getLong("prev_wan_tx", 0L)
            val dtSec = if (prevTs > 0L) (nowMs - prevTs) / 1000.0 else 0.0
            val clientDown = snap.clients.sumOf { it.downBps }
            val clientUp = snap.clients.sumOf { it.upBps }
            val downBps = if (dtSec >= 0.5 && rxBytes >= prevRx && prevRx > 0L) ((rxBytes - prevRx) * 8.0 / dtSec) else clientDown
            val upBps = if (dtSec >= 0.5 && txBytes >= prevTx && prevTx > 0L) ((txBytes - prevTx) * 8.0 / dtSec) else clientUp

            val downActive = downBps > ACTIVE_THRESHOLD_BPS
            val upActive = upBps > ACTIVE_THRESHOLD_BPS
            val nextFlash = !prefs.getBoolean("flash_phase", false)

            val onlineList = snap.clients.filter { it.online }
            val wifiCnt = onlineList.count { it.wireless }
            val wiredCnt = onlineList.size - wifiCnt
            val ab = snap.adblock
            val abBlockedLabel = if (ab.running) "${ab.blockedPct}% blocked" else "Stopped"
            val abDetail = if (ab.installed) {
                buildString {
                    append("%,d / %,d queries".format(ab.blockedQueries, ab.totalQueries))
                    if (ab.blocklistEntries > 0) append(" · ${fmtEntries(ab.blocklistEntries)} rules")
                }
            } else {
                "adblock-lean-plus not installed"
            }
            val memUsed = (snap.board.memTotal - snap.board.memFree).coerceAtLeast(0L)
            val memPct = if (snap.board.memTotal > 0L) "${((memUsed * 100) / snap.board.memTotal)}%" else "—"
            val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            val dataTotal = if (totalBytes > 0L) fmtBytes(totalBytes) else "—"
            val dataSplit = if (totalBytes > 0L) "↓ ${fmtBytes(rxBytes)} · ↑ ${fmtBytes(txBytes)}" else "↓ — · ↑ —"
            val pingStr = pingMs?.let { if (it < 10.0) String.format(Locale.US, "%.1f ms", it) else "${it.toInt()} ms" }
                ?: prefs.getString("ping", "").orEmpty()

            prefs.edit()
                .putString("host", snap.board.hostname)
                .putString("uptime", fmtUptime(snap.board.uptimeSec))
                .putString("ping", pingStr)
                .putString("updated", timeStr)
                .putString("down", fmtRate(downBps))
                .putString("up", fmtRate(upBps))
                .putBoolean("down_active", downActive)
                .putBoolean("up_active", upActive)
                .putBoolean("flash_phase", nextFlash)
                .putLong("prev_wan_ts", nowMs)
                .putLong("prev_wan_rx", rxBytes)
                .putLong("prev_wan_tx", txBytes)
                .putString("data_total", dataTotal)
                .putString("data_split", dataSplit)
                .putString("clients", "${onlineList.size} online")
                .putString("clients_sub", "$wifiCnt WiFi · $wiredCnt LAN")
                .putBoolean("ab_active", ab.running)
                .putBoolean("ab_installed", ab.installed)
                .putInt("ab_pct", ab.blockedPct)
                .putString("blocked", abBlockedLabel)
                .putString("ab_detail", abDetail)
                .putString("ram", memPct)
                .putString("load", String.format(Locale.US, "L %.2f", snap.board.load1m))
                .putString("wan_ip", snap.wan.ipv4.ifBlank { "—" })
                .putString("isp", snap.wan.ispName.ifBlank { snap.wan.proto.uppercase(Locale.US) })
                .apply()

            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, EasyWrtWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                renderWidgets(context, mgr, ids)
            }
        }
    }
}
