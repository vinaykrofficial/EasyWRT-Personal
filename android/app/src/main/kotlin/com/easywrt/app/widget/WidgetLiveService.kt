package com.easywrt.app.widget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.easywrt.app.MainActivity
import com.easywrt.app.R
import com.easywrt.app.data.EasyWrtStore
import com.easywrt.app.data.UbusClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Polls router throughput while at least one widget is placed and the screen is on.
 * Pauses polling immediately when the screen turns off to save battery.
 */
class WidgetLiveService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null
    private var screenReceiver: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_CONFIGURATION_CHANGED)
        }
        screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_ON -> startPolling()
                    Intent.ACTION_SCREEN_OFF -> stopPolling()
                    Intent.ACTION_CONFIGURATION_CHANGED -> {
                        val mgr = AppWidgetManager.getInstance(this@WidgetLiveService)
                        val ids = mgr.getAppWidgetIds(
                            ComponentName(this@WidgetLiveService, EasyWrtWidgetProvider::class.java)
                        )
                        if (ids.isNotEmpty()) {
                            EasyWrtWidgetProvider.renderWidgets(this@WidgetLiveService, mgr, ids)
                        }
                    }
                }
            }
        }
        registerReceiver(screenReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notification)
        }

        if (!hasWidgets()) {
            stopSelf()
            return START_NOT_STICKY
        }

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isInteractive) {
            startPolling()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopPolling()
        screenReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenReceiver = null
        scope.cancel()
        super.onDestroy()
    }

    private fun hasWidgets(): Boolean {
        val mgr = AppWidgetManager.getInstance(this)
        return mgr.getAppWidgetIds(ComponentName(this, EasyWrtWidgetProvider::class.java)).isNotEmpty()
    }

    private fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            var client: UbusClient? = null
            var lastKey = ""
            var tick = 0
            var failures = 0
            while (isActive) {
                if (!hasWidgets()) {
                    stopSelf()
                    break
                }
                var succeeded = false
                runCatching {
                    val cfg = EasyWrtStore(this@WidgetLiveService).loadConfig()
                    val key = "${cfg.host}|${cfg.remoteHost}|${cfg.useHttps}"
                    if (cfg.host.isNotBlank() && cfg.password.isNotBlank()) {
                        if (client == null || key != lastKey) {
                            client = UbusClient(cfg)
                            lastKey = key
                            client!!.login()
                        }
                        val activeClient = client ?: return@runCatching
                        var snap = activeClient.fetchSnapshot()
                        if (snap.updatedAtMs == 0L) {
                            if (activeClient.login().isSuccess) {
                                snap = activeClient.fetchSnapshot()
                            }
                        }
                        if (snap.updatedAtMs > 0L) {
                            succeeded = true
                            val pingMs = if (tick % 10 == 0) {
                                activeClient.call("cortex.isp", "status")
                                    ?.optDouble("ping_ms", -1.0)
                                    ?.takeIf { it > 0.0 }
                            } else {
                                null
                            }
                            EasyWrtWidgetProvider.pushSnapshot(
                                this@WidgetLiveService,
                                snap,
                                pingMs,
                                activeClient.isRemote
                            )
                        }
                    }
                }
                failures = if (succeeded) 0 else (failures + 1).coerceAtMost(4)
                val nextDelay = when (failures) {
                    0 -> POLL_INTERVAL_MS
                    1 -> 5_000L
                    2 -> 10_000L
                    else -> 15_000L
                }
                tick++
                delay(nextDelay)
            }
        }
    }

    private fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    private fun ensureChannel() {
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Live widget updates",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Updates download and upload speed on the home screen widget while screen is on."
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        mgr.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WidgetLiveService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("EasyWRT widget active")
            .setContentText("Live speeds update while screen is on")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openIntent)
            .addAction(0, "Pause", stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "easywrt_widget_live"
        private const val NOTIF_ID = 4102
        private const val POLL_INTERVAL_MS = 2500L
        const val ACTION_STOP = "com.easywrt.app.widget.ACTION_STOP_LIVE"

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, WidgetLiveService::class.java)
                context.startForegroundService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, WidgetLiveService::class.java))
            }
        }
    }
}
