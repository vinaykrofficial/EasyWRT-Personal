package com.easywrt.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.DashboardSnapshot
import com.easywrt.app.data.ThroughputPoint
import com.easywrt.app.data.fmtBytes
import com.easywrt.app.data.fmtRate
import com.easywrt.app.data.fmtUptime
import com.easywrt.app.ui.theme.LocalBarPadding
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
                contentPadding = PaddingValues(
            top = LocalBarPadding.current.calculateTopPadding() + 12.dp,
            bottom = LocalBarPadding.current.calculateBottomPadding() + 12.dp
        ),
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
        contentPadding = PaddingValues(
            top = LocalBarPadding.current.calculateTopPadding() + 12.dp,
            bottom = LocalBarPadding.current.calculateBottomPadding() + 12.dp
        ),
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
            val prevSamples = remember { mutableMapOf<String, Triple<Long, Long, Long>>() }
            val portRates = remember { mutableStateMapOf<String, Pair<Double, Double>>() }
            LaunchedEffect(snap.ports) {
                val now = System.currentTimeMillis()
                for (p in snap.ports) {
                    val prev = prevSamples[p.device]
                    if (prev != null) {
                        val dt = (now - prev.first) / 1000.0
                        if (dt >= 0.4) {
                            val rxRate = if (p.rxBytes >= prev.second) (p.rxBytes - prev.second) * 8.0 / dt else 0.0
                            val txRate = if (p.txBytes >= prev.third) (p.txBytes - prev.third) * 8.0 / dt else 0.0
                            portRates[p.device] = rxRate to txRate
                            prevSamples[p.device] = Triple(now, p.rxBytes, p.txBytes)
                        }
                    } else {
                        prevSamples[p.device] = Triple(now, p.rxBytes, p.txBytes)
                    }
                }
            }
            fun fmtCompactBytes(b: Long): String = when {
                b >= 1_000_000_000L -> String.format("%.1fG", b / 1_000_000_000.0).replace(".0G", "G")
                b >= 1_000_000L -> String.format("%.0fM", b / 1_000_000.0)
                b >= 1_000L -> String.format("%.0fK", b / 1_000.0)
                else -> "${b}B"
            }
            fun fmtCompactRate(bps: Double): String = when {
                bps >= 1_000_000_000.0 -> String.format("%.1fG", bps / 1_000_000_000.0)
                bps >= 1_000_000.0 -> String.format("%.1fM", bps / 1_000_000.0).replace(".0M", "M")
                bps >= 1_000.0 -> String.format("%.0fK", bps / 1_000.0)
                else -> "0"
            }
            SectionCard(title = "Ports") {
                if (snap.ports.isEmpty()) {
                    Text("No builtin ports reported.", color = c.text3, fontSize = 12.sp)
                } else {
                    val infiniteTransition = rememberInfiniteTransition(label = "rj45Led")
                    val blinkPhase by infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1200, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "rj45Phase"
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        snap.ports.forEachIndexed { idx, p ->
                            val hasTraffic = p.up && (p.rxBytes + p.txBytes) > 0L
                            // Stagger each port's blink pattern so linked ports flash like real Ethernet LEDs.
                            val shifted = (blinkPhase + idx * 0.27f) % 1f
                            val activityOn = hasTraffic && (
                                shifted in 0.0f..0.11f ||
                                shifted in 0.21f..0.29f ||
                                shifted in 0.44f..0.55f ||
                                shifted in 0.72f..0.81f
                            )
                            val linkColor = when {
                                !p.up -> c.text3.copy(alpha = 0.28f)
                                p.speedMbps >= 1000 -> c.green
                                else -> c.amber
                            }
                            val actColor = when {
                                !p.up -> c.text3.copy(alpha = 0.22f)
                                activityOn -> c.amber
                                else -> c.amber.copy(alpha = 0.18f)
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.surfaceAlt)
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Rj45PortIcon(
                                    linkColor = linkColor,
                                    linkLit = p.up,
                                    activityColor = actColor,
                                    activityLit = activityOn,
                                    bodyColor = if (c.isDark) Color(0xFF14181F) else Color(0xFF2C3440),
                                    pinColor = if (p.up) Color(0xFFE5B84B) else Color(0xFF6B7280),
                                    borderColor = c.border
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(p.device, color = c.text1, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text(if (p.up) (if (p.speedMbps >= 1000) "${p.speedMbps / 1000}G" else "${p.speedMbps}M") else "—", color = c.text2, fontSize = 10.sp)
                                if (p.up || (p.rxBytes + p.txBytes) > 0L) {
                                    val rates = portRates[p.device]
                                    val totalRate = (rates?.first ?: 0.0) + (rates?.second ?: 0.0)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "↓${fmtCompactBytes(p.rxBytes)}",
                                        color = c.green,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                    Text(
                                        "↑${fmtCompactBytes(p.txBytes)}",
                                        color = c.blue,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                    Text(
                                        if (totalRate > 0) "${fmtCompactRate(totalRate)}bps" else "0 bps",
                                        color = if (totalRate > 0) c.amber else c.text3,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top Apps widget (from easywrt.activity DNS queries)
        item {
            SectionCard(title = "Top Apps") {
                if (snap.topApps.isEmpty()) {
                    Text("Waiting for DNS query activity.", color = c.text3, fontSize = 12.sp)
                } else {
                    val maxQ = snap.topApps.first().second.coerceAtLeast(1L)
                    val totalQ = snap.topApps.sumOf { it.second }.coerceAtLeast(1L)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        snap.topApps.forEachIndexed { idx, (name, queries) ->
                            val (badgeColor, badgeGlyph) = appBrandStyle(name, c.blue)
                            val sharePct = ((queries * 100.0) / totalQ).toInt()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val vec = remember(name) { AppIcons.lookup(name) }
                                val parsedPath = remember(vec) {
                                    vec?.let { runCatching { PathParser().parsePathString(it.pathData).toPath() }.getOrNull() }
                                }
                                val iconTint = if (vec != null) {
                                    val lum = 0.299f * vec.color.red + 0.587f * vec.color.green + 0.114f * vec.color.blue
                                    if (c.isDark && lum < 0.22f) Color.White else if (!c.isDark && lum > 0.85f) c.text1 else vec.color
                                } else badgeColor
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(iconTint.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (parsedPath != null) {
                                        Canvas(modifier = Modifier.size(18.dp)) {
                                            val sx = size.width / 24f
                                            val sy = size.height / 24f
                                            withTransform({ scale(sx, sy, pivot = Offset.Zero) }) {
                                                drawPath(parsedPath, color = iconTint)
                                            }
                                        }
                                    } else {
                                        Text(
                                            badgeGlyph,
                                            color = iconTint,
                                            fontSize = if (badgeGlyph.length > 1) 11.sp else 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(name, color = c.text1, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "%,d · %d%%".format(queries, sharePct),
                                            color = c.text2,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(c.border)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth((queries.toFloat() / maxQ).coerceIn(0f, 1f))
                                                .clip(RoundedCornerShape(99.dp))
                                                .background(badgeColor)
                                        )
                                    }
                                }
                            }
                            if (idx < snap.topApps.lastIndex) HorizontalDivider(color = c.border, thickness = 0.5.dp)
                        }
                    }
                }
            }
        }

        // Data Map card
        item {
            SectionCard(
                title = "Data Map",
                trailing = {
                    Text(
                        "Open ›",
                        color = c.blue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable { onOpenTool(NativeTool.DATA_MAP) }
                    )
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenTool(NativeTool.DATA_MAP) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    InteractiveDataGlobe(
                        countries = emptyList(),
                        total = 0.0,
                        lam = 78f,
                        phi = 18f,
                        onRotate = { _, _ -> },
                        modifier = Modifier.size(88.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                        Text("Where Your Data Goes", color = c.text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Interactive 3D globe, countries reached, carriers & latency checks.", color = c.text2, fontSize = 12.sp)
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

        // Top services card (CPU & memory breakdown)
        if (snap.topServices.isNotEmpty()) {
            item {
                var sortByCpu by remember { mutableStateOf(false) }
                val ranked = remember(snap.topServices, sortByCpu) {
                    if (sortByCpu) snap.topServices.sortedByDescending { it.cpuPct }
                    else snap.topServices.sortedByDescending { it.memBytes }
                }
                val maxMem = (ranked.maxOfOrNull { it.memBytes } ?: 1L).coerceAtLeast(1L)
                val maxCpu = (ranked.maxOfOrNull { it.cpuPct } ?: 1.0).coerceAtLeast(1.0)
                SectionCard(
                    title = "Top services",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(false to "Memory", true to "CPU").forEach { (cpuMode, label) ->
                                val active = sortByCpu == cpuMode
                                Text(
                                    text = label,
                                    color = if (active) c.blue else c.text3,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (active) c.blue.copy(alpha = 0.14f) else Color.Transparent)
                                        .clickable { sortByCpu = cpuMode }
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                ) {
                    ranked.forEachIndexed { idx, svc ->
                        val frac = if (sortByCpu) (svc.cpuPct / maxCpu).toFloat().coerceIn(0.03f, 1f)
                        else (svc.memBytes.toFloat() / maxMem.toFloat()).coerceIn(0.03f, 1f)
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(svc.name, color = c.text1, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = if (svc.cpuPct > 0.0) String.format("%.1f%% · %s", svc.cpuPct, fmtBytes(svc.memBytes))
                                    else fmtBytes(svc.memBytes),
                                    color = c.text2,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(c.surfaceAlt)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(frac)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if (sortByCpu) c.amber else c.blue)
                                )
                            }
                            if (idx < ranked.lastIndex) Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
    }
}

private fun appBrandStyle(name: String, fallback: Color): Pair<Color, String> {
    val n = name.lowercase()
    return when {
        "youtube" in n -> Color(0xFFFF0033) to "▶"
        "google" in n -> Color(0xFF4285F4) to "G"
        "microsoft" in n || "windows" in n || "office" in n || "bing" in n -> Color(0xFF00A4EF) to "⊞"
        "whatsapp" in n -> Color(0xFF25D366) to "W"
        "instagram" in n -> Color(0xFFE4405F) to "IG"
        "facebook" in n || "meta" in n -> Color(0xFF0866FF) to "M"
        "apple" in n || "icloud" in n -> Color(0xFF8E8E93) to "A"
        "netflix" in n -> Color(0xFFE50914) to "N"
        "amazon" in n || "aws" in n || "prime" in n -> Color(0xFFFF9900) to "a"
        "cloudflare" in n -> Color(0xFFF38020) to "CF"
        "github" in n -> Color(0xFF8B949E) to "GH"
        "telegram" in n -> Color(0xFF26A5E4) to "T"
        "discord" in n -> Color(0xFF5865F2) to "D"
        "spotify" in n -> Color(0xFF1DB954) to "S"
        "reddit" in n -> Color(0xFFFF4500) to "R"
        n == "x" || "twitter" in n -> Color(0xFF6B7280) to "𝕏"
        "steam" in n -> Color(0xFF1B77B2) to "ST"
        "mozilla" in n || "firefox" in n -> Color(0xFFFF7139) to "M"
        "jio" in n -> Color(0xFF0A2885) to "J"
        "fastly" in n -> Color(0xFFFF282D) to "F"
        "akamai" in n -> Color(0xFF0096D6) to "Ak"
        "openai" in n || "chatgpt" in n -> Color(0xFF10A37F) to "AI"
        else -> fallback to name.trim().take(1).uppercase().ifBlank { "•" }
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

@Composable
private fun Rj45PortIcon(
    linkColor: Color,
    linkLit: Boolean,
    activityColor: Color,
    activityLit: Boolean,
    bodyColor: Color,
    pinColor: Color,
    borderColor: Color
) {
    Canvas(modifier = Modifier.size(width = 40.dp, height = 34.dp)) {
        val w = size.width
        val h = size.height
        val padX = w * 0.04f
        val ledY = h * 0.14f
        val ledW = w * 0.22f
        val ledH = h * 0.12f

        // Two corner RJ45 LEDs: left = Link/Status, right = Activity
        if (linkLit) {
            drawRoundRect(
                color = linkColor.copy(alpha = 0.35f),
                topLeft = Offset(padX + w * 0.02f, ledY - h * 0.05f),
                size = Size(ledW + w * 0.08f, ledH + h * 0.10f),
                cornerRadius = CornerRadius(6f, 6f)
            )
        }
        drawRoundRect(
            color = linkColor,
            topLeft = Offset(padX + w * 0.06f, ledY),
            size = Size(ledW, ledH),
            cornerRadius = CornerRadius(3f, 3f)
        )

        val actX = w - padX - w * 0.06f - ledW
        if (activityLit) {
            drawRoundRect(
                color = activityColor.copy(alpha = 0.38f),
                topLeft = Offset(actX - w * 0.04f, ledY - h * 0.05f),
                size = Size(ledW + w * 0.08f, ledH + h * 0.10f),
                cornerRadius = CornerRadius(6f, 6f)
            )
        }
        drawRoundRect(
            color = activityColor,
            topLeft = Offset(actX, ledY),
            size = Size(ledW, ledH),
            cornerRadius = CornerRadius(3f, 3f)
        )

        // Outer RJ45 housing
        val boxTop = h * 0.32f
        val boxH = h * 0.64f
        drawRoundRect(
            color = borderColor,
            topLeft = Offset(padX, boxTop),
            size = Size(w - padX * 2, boxH),
            cornerRadius = CornerRadius(7f, 7f)
        )
        drawRoundRect(
            color = bodyColor,
            topLeft = Offset(padX + 2.2f, boxTop + 2.2f),
            size = Size(w - padX * 2 - 4.4f, boxH - 4.4f),
            cornerRadius = CornerRadius(5f, 5f)
        )

        // Top latch cutout
        val notchW = w * 0.34f
        val notchH = h * 0.13f
        drawRoundRect(
            color = Color(0xFF0A0D12),
            topLeft = Offset((w - notchW) / 2f, boxTop + boxH * 0.08f),
            size = Size(notchW, notchH),
            cornerRadius = CornerRadius(2f, 2f)
        )

        // Stepped inner opening
        val innerW = w * 0.68f
        val innerH = boxH * 0.56f
        val innerX = (w - innerW) / 2f
        val innerY = boxTop + boxH * 0.24f
        drawRoundRect(
            color = Color(0xFF0A0D12),
            topLeft = Offset(innerX, innerY),
            size = Size(innerW, innerH),
            cornerRadius = CornerRadius(3f, 3f)
        )

        // 8 golden RJ45 contact pins
        val pins = 8
        val pinGap = innerW * 0.78f / (pins - 1)
        val pinStart = innerX + innerW * 0.11f
        val pinW = (pinGap * 0.42f).coerceAtLeast(1.8f)
        val pinH = innerH * 0.38f
        val pinY = innerY + innerH - pinH - 1.5f
        for (i in 0 until pins) {
            drawRoundRect(
                color = pinColor,
                topLeft = Offset(pinStart + i * pinGap - pinW / 2f, pinY),
                size = Size(pinW, pinH),
                cornerRadius = CornerRadius(1.2f, 1.2f)
            )
        }
    }
}
