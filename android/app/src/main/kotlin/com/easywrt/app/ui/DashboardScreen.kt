package com.easywrt.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.DashboardSnapshot
import com.easywrt.app.data.ThroughputPoint
import com.easywrt.app.data.fmtBytes
import com.easywrt.app.data.fmtRate
import com.easywrt.app.data.fmtUptime
import com.easywrt.app.ui.theme.LocalEasyWRTColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    snap: DashboardSnapshot,
    chartPoints: List<ThroughputPoint>,
    sourceTab: Int,
    onSourceTab: (Int) -> Unit,
    rangeTab: Int,
    onRangeTab: (Int) -> Unit,
    metricTab: Int,
    onMetricTab: (Int) -> Unit,
    selectedDev: String,
    onSelectDev: (String) -> Unit,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onOpenAirView: () -> Unit,
    onOpenTool: (NativeTool) -> Unit
) {
    val c = LocalEasyWRTColors.current
    val memUsed = (snap.board.memTotal - snap.board.memFree).coerceAtLeast(0L)
    val memFrac = if (snap.board.memTotal > 0) memUsed.toFloat() / snap.board.memTotal else 0f
    val connFrac = if (snap.conntrackLimit > 0) snap.connections.toFloat() / snap.conntrackLimit else 0f
    val onlineCount = snap.clients.count { it.online }
    val wifiClients = snap.clients.filter { it.online && it.wireless }
    val activeDown = snap.clients.sumOf { it.downBps }
    val activeUp = snap.clients.sumOf { it.upBps }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        if (snap.updatedAtMs == 0L) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { ShimmerCard(110) }
                item { ShimmerCard(220) }
                item { ShimmerCard(100) }
                item { ShimmerCard(130) }
            }
            return@PullToRefreshBox
        }

        LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Router & ISP overview card
        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            StatusDot(if (snap.wan.up) c.green else c.red, 8)
                            Text(snap.board.hostname, color = c.text1, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            listOfNotNull(
                                snap.board.model.ifBlank { null },
                                snap.wan.ispName.ifBlank { null },
                                snap.wan.ipv4.ifBlank { null }
                            ).joinToString(" · "),
                            color = c.text2, fontSize = 12.sp
                        )
                    }
                    Text(fmtUptime(snap.board.uptimeSec), color = c.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MiniStat("Clients", "$onlineCount", c.text1)
                    MiniStat("Download", fmtRate(activeDown), c.download)
                    MiniStat("Upload", fmtRate(activeUp), c.upload)
                    MiniStat("Radios", "${snap.wifiIfaces.count { it.up }}", c.text1)
                }
            }
        }

        // Throughput chart card
        item {
            SectionCard(
                title = if (sourceTab == 0) "Internet throughput" else "WiFi throughput",
                trailing = { SegmentedBar(listOf("Internet", "WiFi"), sourceTab, onSourceTab) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SegmentedBar(listOf("5m", "1h", "1D", "1W", "1M"), rangeTab, onRangeTab)
                    SegmentedBar(listOf("Avg", "Peak"), metricTab, onMetricTab)
                }
                if (sourceTab == 1 && snap.wifiIfaces.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    val wifiIfs = snap.wifiIfaces.filter { it.ifname.isNotBlank() }
                    val curIdx = wifiIfs.indexOfFirst { it.ifname == selectedDev }.coerceAtLeast(0)
                    if (wifiIfs.isNotEmpty()) {
                        val labels = wifiIfs.map { w ->
                            val name = w.ssid.ifBlank { w.ifname }
                            if (w.band.isNotBlank() && wifiIfs.count { it.ssid == w.ssid } > 1) "$name (${w.band})" else name
                        }
                        SegmentedBar(
                            options = labels,
                            selectedIndex = curIdx,
                            onSelect = { onSelectDev(wifiIfs[it].ifname) },
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                ThroughputChart(
                    points = chartPoints,
                    emptyText = if (rangeTab == 0) "Waiting for live traffic…" else "No archive data yet for this range"
                )
            }
        }

        // adblock-lean-plus widget (fixed status + 24h sparkline bars)
        item {
            val ab = snap.adblock
            SectionCard(
                title = "adblock-lean-plus",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusDot(if (ab.running) c.green else c.amber, 7)
                        Text(
                            text = when {
                                !ab.installed -> "Not installed"
                                ab.running -> "Active"
                                ab.state == "paused" -> "Paused"
                                else -> "Stopped"
                            },
                            color = if (ab.running) c.green else c.text2,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            ) {
                if (!ab.installed) {
                    Text("Install adblock-lean-plus on the router to see DNS blocking stats.", color = c.text3, fontSize = 12.sp)
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MiniStat("Queries", "${ab.totalQueries}", c.text1)
                        MiniStat("Blocked", "${ab.blockedQueries} (${ab.blockedPct}%)", c.red)
                        MiniStat("Entries", "${ab.blocklistEntries}", c.text1)
                        MiniStat("Latency", if (ab.avgLatencyUs > 0) "${ab.avgLatencyUs} µs" else "-", c.green)
                    }
                    if (ab.qSeries.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        val maxQ = ab.qSeries.maxOrNull()?.coerceAtLeast(1L) ?: 1L
                        Canvas(modifier = Modifier.fillMaxWidth().height(34.dp)) {
                            val n = ab.qSeries.size
                            val slot = size.width / n
                            val bw = (slot * 0.65f).coerceAtLeast(2f)
                            for (i in 0 until n) {
                                val qh = size.height * (ab.qSeries[i].toFloat() / maxQ)
                                val bh = size.height * ((ab.bSeries.getOrNull(i) ?: 0L).toFloat() / maxQ)
                                val x = i * slot
                                drawRoundRect(c.blue.copy(alpha = 0.25f), Offset(x, size.height - qh), Size(bw, qh), CornerRadius(3f, 3f))
                                drawRoundRect(c.red.copy(alpha = 0.85f), Offset(x, size.height - bh), Size(bw, bh), CornerRadius(3f, 3f))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Open adblock-lean-plus details ›",
                        color = c.blue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable { onOpenTool(NativeTool.ADBLOCK) }
                    )
                }
            }
        }

        // MultiWAN (mwan3) widget — shown automatically when mwan3 is active on the router
        if (snap.mwanIfaces.isNotEmpty()) {
            item {
                val upCount = snap.mwanIfaces.count { it.status == "online" }
                SectionCard(
                    title = "MultiWAN (mwan3)",
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            StatusDot(if (upCount > 0) c.green else c.red, 7)
                            Text(
                                text = "$upCount/${snap.mwanIfaces.size} online",
                                color = if (upCount > 0) c.green else c.red,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                ) {
                    snap.mwanIfaces.forEachIndexed { idx, m ->
                        val ok = m.status == "online"
                        val detail = listOfNotNull(
                            m.status.replaceFirstChar { it.uppercase() },
                            m.onlineTracking.ifBlank { null },
                            if (m.uptimeSec > 0) fmtUptime(m.uptimeSec) else null
                        ).joinToString(" · ")
                        KvRow(
                            label = m.name.uppercase(),
                            value = detail,
                            valueColor = if (ok) c.green else if (m.status == "disabled") c.text3 else c.red,
                            showDivider = idx < snap.mwanIfaces.lastIndex
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Manage MultiWAN ›",
                        color = c.blue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable { onOpenTool(NativeTool.MWAN3) }
                    )
                }
            }
        }

        // Top Devices widget
        item {
            val top = snap.clients.filter { it.online }.sortedByDescending { it.totalBps }.take(5)
            val maxRate = top.maxOfOrNull { it.totalBps }?.coerceAtLeast(1000.0) ?: 1000.0
            SectionCard(title = "Top devices") {
                if (top.isEmpty()) {
                    Text("No active clients yet.", color = c.text3, fontSize = 12.sp)
                } else {
                    top.forEachIndexed { idx, cl ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cl.name, color = c.text1, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(3.dp))
                                Box(modifier = Modifier.fillMaxWidth(0.85f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.surfaceAlt)) {
                                    Box(modifier = Modifier.fillMaxWidth((cl.totalBps / maxRate).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().background(c.blue))
                                }
                            }
                            Text(fmtRate(cl.totalBps), color = c.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                        if (idx < top.lastIndex) HorizontalDivider(color = c.border, thickness = 0.5.dp)
                    }
                }
            }
        }

        // Active Channels & WiFi Radios + AirView shortcut
        item {
            SectionCard(
                title = "Active channels",
                trailing = {
                    Text(
                        text = "AirView ›",
                        color = c.blue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onOpenAirView() }
                    )
                }
            ) {
                if (snap.wifiIfaces.isEmpty()) {
                    Text("No wireless radios active.", color = c.text3, fontSize = 12.sp)
                } else {
                    snap.wifiIfaces.forEachIndexed { idx, w ->
                        KvRow(
                            label = "${w.band.ifBlank { w.radio }} · ${w.ssid.ifBlank { w.ifname }}",
                            value = if (w.up) "Ch ${w.channel} · ${w.clientsCount} clients" else "Off",
                            valueColor = if (w.up) c.green else c.text3,
                            showDivider = idx < snap.wifiIfaces.lastIndex
                        )
                    }
                }
            }
        }

        // Signal Strength distribution
        item {
            val exc = wifiClients.count { (it.signalDbm ?: -100) >= -55 }
            val good = wifiClients.count { val s = it.signalDbm ?: -100; s in -67..-56 }
            val fair = wifiClients.count { val s = it.signalDbm ?: -100; s in -77..-68 }
            val weak = wifiClients.count { (it.signalDbm ?: -100) < -77 }
            SectionCard(title = "WiFi signal strength (${wifiClients.size})") {
                if (wifiClients.isEmpty()) {
                    Text("No WiFi clients connected.", color = c.text3, fontSize = 12.sp)
                } else {
                    Row(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(c.surfaceAlt)) {
                        if (exc > 0) Box(Modifier.weight(exc.toFloat()).fillMaxHeight().background(c.green))
                        if (good > 0) Box(Modifier.weight(good.toFloat()).fillMaxHeight().background(c.blue))
                        if (fair > 0) Box(Modifier.weight(fair.toFloat()).fillMaxHeight().background(c.amber))
                        if (weak > 0) Box(Modifier.weight(weak.toFloat()).fillMaxHeight().background(c.red))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MiniStat("Excellent", "$exc", c.green)
                        MiniStat("Good", "$good", c.blue)
                        MiniStat("Fair", "$fair", c.amber)
                        MiniStat("Weak", "$weak", c.red)
                    }
                }
            }
        }

        // Ports status widget
        item {
            SectionCard(title = "Ports") {
                if (snap.ports.isEmpty()) {
                    Text("No builtin ports reported.", color = c.text3, fontSize = 12.sp)
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        snap.ports.forEach { p ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.surfaceAlt)
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                StatusDot(if (p.up) c.green else c.text3, 7)
                                Spacer(Modifier.height(4.dp))
                                Text(p.device, color = c.text1, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text(if (p.up) (if (p.speedMbps >= 1000) "${p.speedMbps / 1000}G" else "${p.speedMbps}M") else "—", color = c.text2, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }

        // Router health card
        item {
            SectionCard(title = "Router health") {
                ProgressMetric("Memory", "${(memFrac * 100).toInt()}% (${fmtBytes(memUsed)} / ${fmtBytes(snap.board.memTotal)})", memFrac, c.blue)
                ProgressMetric("Connections", "${snap.connections} / ${snap.conntrackLimit}", connFrac, c.green)
                ProgressMetric("Storage (overlay)", "${snap.rootUsedPct}% · ${fmtBytes(snap.rootFreeBytes)} free", snap.rootUsedPct / 100f, c.blue)
                ProgressMetric("RAM disk (/tmp)", "${snap.tmpUsedPct}% · ${fmtBytes(snap.tmpFreeBytes)} free", snap.tmpUsedPct / 100f, c.amber)
                Spacer(Modifier.height(4.dp))
                KvRow("CPU Load (1m)", String.format("%.2f", snap.board.load1m), showDivider = false)
            }
        }
    }
    }
}

@Composable
private fun MiniStat(label: String, value: String, valueColor: Color) {
    val c = LocalEasyWRTColors.current
    Column {
        Text(text = label, color = c.text3, fontSize = 11.sp)
        Text(text = value, color = valueColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}
