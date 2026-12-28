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
import com.easywrt.app.ui.theme.SYSTEM_FONT_NAME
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
                                pushSnapshot(context, snap, pingMs, client.isRemote)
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

        fun readData(context: Context): WidgetRenderData {
            val prefs = context.getSharedPreferences("easywrt_widget", Context.MODE_PRIVATE)
            return WidgetRenderData(
                host = prefs.getString("host", "EasyWRT") ?: "EasyWRT",
                uptime = prefs.getString("uptime", "").orEmpty(),
                ping = prefs.getString("ping", "").orEmpty(),
                isRemote = prefs.getBoolean("is_remote", false),
                updated = prefs.getString("updated", "").orEmpty(),
                down = prefs.getString("down", "0 bps") ?: "0 bps",
                up = prefs.getString("up", "0 bps") ?: "0 bps",
                downActive = prefs.getBoolean("down_active", false),
                upActive = prefs.getBoolean("up_active", false),
                flashPhase = prefs.getBoolean("flash_phase", false),
                abInstalled = prefs.getBoolean("ab_installed", false),
                abActive = prefs.getBoolean("ab_active", false),
                abPct = prefs.getInt("ab_pct", 0),
                abLabel = prefs.getString("blocked", "—") ?: "—",
                abDetail = prefs.getString("ab_detail", "Open app to sync stats") ?: "Open app to sync stats",
                dataSplit = prefs.getString("data_split", "↓ — · ↑ —") ?: "↓ — · ↑ —",
                dataTotal = prefs.getString("data_total", "—") ?: "—",
                clients = prefs.getString("clients", "0 online") ?: "0 online",
                clientsSub = prefs.getString("clients_sub", "").orEmpty(),
                ram = prefs.getString("ram", "—") ?: "—",
                load = prefs.getString("load", "").orEmpty(),
                wanIp = prefs.getString("wan_ip", "—") ?: "—",
                isp = prefs.getString("isp", "").orEmpty()
            )
        }

        fun renderWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val prefs = context.getSharedPreferences("easywrt_widget", Context.MODE_PRIVATE)
            val data = readData(context)
            val style = WidgetStyle(
                theme = prefs.getString("widget_theme", "auto") ?: "auto",
                transparency = prefs.getInt("widget_transparency", 0),
                fontName = prefs.getString("widget_font", SYSTEM_FONT_NAME) ?: SYSTEM_FONT_NAME
            )
            val bmp = WidgetRenderer.render(context, data, style)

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
            val settingsIntent = PendingIntent.getActivity(
                context,
                3,
                Intent(context, WidgetConfigActivity::class.java).apply {
                    action = "com.easywrt.app.widget.ACTION_CONFIGURE"
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_easywrt).apply {
                    setImageViewBitmap(R.id.w_canvas, bmp)
                    setOnClickPendingIntent(R.id.w_tap_header, openAppIntent)
                    setOnClickPendingIntent(R.id.w_tap_speeds, openAppIntent)
                    setOnClickPendingIntent(R.id.w_tap_adblock, openAppIntent)
                    setOnClickPendingIntent(R.id.w_tap_bottom, openAppIntent)
                    setOnClickPendingIntent(R.id.w_refresh, refreshIntent)
                    setOnClickPendingIntent(R.id.w_settings, settingsIntent)
                    setOnClickPendingIntent(
                        R.id.w_ab_toggle,
                        if (data.abInstalled) toggleAbIntent else openAppIntent
                    )
                }
                manager.updateAppWidget(id, views)
            }
        }

        fun pushSnapshot(context: Context, snap: DashboardSnapshot, pingMs: Double? = null, isRemote: Boolean = false) {
            if (snap.updatedAtMs == 0L) return
            val prefs = context.getSharedPreferences("easywrt_widget", Context.MODE_PRIVATE)
            val wanPort = snap.ports.firstOrNull { it.device.startsWith("wan", ignoreCase = true) || it.label.equals("wan", ignoreCase = true) }
                ?: snap.ports.maxByOrNull { it.rxBytes + it.txBytes }
            val rxBytes = wanPort?.rxBytes ?: 0L
            val txBytes = wanPort?.txBytes ?: 0L
            val totalBytes = rxBytes + txBytes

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
                .putBoolean("is_remote", isRemote)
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
