package com.easywrt.app.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat

object AlertNotifier {
    private const val CHANNEL_ID = "easywrt_alerts"

    private val seenMacs = mutableSetOf<String>()
    private val lastWanState = mutableMapOf<String, String>()
    private var lastRamAlertMs = 0L

    private fun ensureChannel(context: Context): NotificationManager {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "EasyWRT Router Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "WAN drops, new devices, and high router memory usage"
            }
            nm.createNotificationChannel(ch)
        }
        return nm
    }

    fun evaluate(context: Context, snap: DashboardSnapshot, enabled: Boolean) {
        if (!enabled || snap.updatedAtMs == 0L) return

        // 1. Track known MACs (seed on first snapshot without spamming)
        val curMacs = snap.clients.map { it.mac }.toSet()
        if (seenMacs.isEmpty()) {
            seenMacs.addAll(curMacs)
        } else {
            val newOnes = snap.clients.filter { it.online && it.mac !in seenMacs }
            newOnes.take(3).forEach { cl ->
                notify(context, 100 + cl.mac.hashCode(), "New device joined", "${cl.name} (${cl.ip.ifBlank { cl.mac }})")
            }
            seenMacs.addAll(curMacs)
        }

        // 2. mwan3 WAN drops
        snap.mwanIfaces.forEach { m ->
            val prev = lastWanState[m.name]
            if (prev == "online" && m.status != "online") {
                notify(context, 200 + m.name.hashCode(), "WAN link offline", "${m.name.uppercase()} changed to ${m.status}")
            }
            lastWanState[m.name] = m.status
        }

        // 3. High RAM usage (>90%, throttled to once per 10 min)
        val memTotal = snap.board.memTotal
        if (memTotal > 0) {
            val pct = ((memTotal - snap.board.memFree) * 100 / memTotal).toInt()
            val now = System.currentTimeMillis()
            if (pct >= 90 && now - lastRamAlertMs > 600_000L) {
                lastRamAlertMs = now
                notify(context, 300, "High router memory", "${snap.board.hostname} memory is at $pct%")
            }
        }
    }

    private fun notify(context: Context, id: Int, title: String, text: String) {
        runCatching {
            val nm = ensureChannel(context)
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .build()
            nm.notify(id, n)
        }
    }
}
