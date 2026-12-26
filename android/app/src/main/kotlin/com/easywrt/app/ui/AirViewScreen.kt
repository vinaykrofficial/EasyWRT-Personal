package com.easywrt.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.easywrt.app.data.AirViewAp
import com.easywrt.app.data.DashboardSnapshot
import com.easywrt.app.ui.theme.LocalBarPadding
import com.easywrt.app.ui.theme.LocalEasyWRTColors

@Composable
fun AirViewScreen(
    snap: DashboardSnapshot,
    aps: List<AirViewAp>,
    scanning: Boolean,
    hasScanned: Boolean,
    selectedIf: String,
    onSelectIf: (String) -> Unit,
    onScan: (String, String) -> Unit,
    onApplyChannel: (String, Int) -> Unit = { _, _ -> }
) {
    val c = LocalEasyWRTColors.current
    val radios = remember(snap.wifiIfaces) {
        snap.wifiIfaces.filter { it.ifname.isNotBlank() && it.up }.distinctBy { it.radio.ifBlank { it.band } }
    }
    val activeIf = selectedIf.ifBlank { radios.firstOrNull()?.ifname.orEmpty() }
    val activeRadio = radios.firstOrNull { it.ifname == activeIf }
    val activeBand = activeRadio?.band.orEmpty()
    val filteredAps = remember(aps, activeBand) {
        if (activeBand.isBlank()) aps else aps.filter { it.band == activeBand || it.band.isBlank() }
    }

    LaunchedEffect(activeIf) {
        if (activeIf.isNotBlank() && !hasScanned && !scanning) {
            onScan(activeIf, activeRadio?.radio.orEmpty())
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(
            top = LocalBarPadding.current.calculateTopPadding() + 12.dp,
            bottom = LocalBarPadding.current.calculateBottomPadding() + 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = "AirView · Channel Scan",
                trailing = {
                    Button(
                        onClick = { if (activeIf.isNotBlank()) onScan(activeIf, activeRadio?.radio.orEmpty()) },
                        enabled = !scanning && activeIf.isNotBlank(),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(if (scanning) "Scanning…" else "Scan", fontSize = 12.sp)
                    }
                }
            ) {
                if (radios.isEmpty()) {
                    Text("No active wireless radios found.", color = c.text3, fontSize = 12.sp)
                } else {
                    val idx = radios.indexOfFirst { it.ifname == activeIf }.coerceAtLeast(0)
                    SegmentedBar(
                        options = radios.map {
                            val b = it.band.ifBlank { it.ifname }
                            if (it.channel > 0) "$b (Ch ${it.channel})" else b
                        },
                        selectedIndex = idx,
                        onSelect = { onSelectIf(radios[it].ifname) }
                    )
                }
                Spacer(Modifier.height(12.dp))
                ChannelSpectrumChart(aps = filteredAps, ownChannel = radios.firstOrNull { it.ifname == activeIf }?.channel ?: 0)
            }
        }

        // WiFi Doctor recommendation card
        if (filteredAps.isNotEmpty() && activeRadio != null) {
            item {
                val counts = filteredAps.groupingBy { it.channel }.eachCount()
                val candidates = if (activeBand.contains("2.4")) listOf(1, 6, 11) else listOf(36, 40, 44, 48, 149, 153, 157, 161)
                val bestCh = candidates.minByOrNull { counts[it] ?: 0 } ?: candidates.first()
                val bestCount = counts[bestCh] ?: 0
                SectionCard(title = "WiFi Doctor · Recommendation") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Recommended: Ch $bestCh", color = c.green, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("$bestCount nearby network(s) on Ch $bestCh", color = c.text2, fontSize = 11.sp)
                        }
                        Button(
                            onClick = { onApplyChannel(activeRadio.radio, bestCh) },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) { Text("Apply", fontSize = 12.sp) }
                    }
                }
            }
        }

        item {
            SectionCard(title = "Nearby networks (${filteredAps.size})") {
                if (filteredAps.isEmpty()) {
                    Text(
                        if (scanning) "Scanning channels (takes 3–10 s)…"
                        else if (hasScanned) "No nearby SSIDs returned on $activeIf. Try another band or tap Scan again."
                        else "Tap Scan to analyze nearby WiFi networks.",
                        color = c.text3,
                        fontSize = 12.sp
                    )
                }
            }
        }

        items(filteredAps, key = { it.bssid + it.channel }) { ap ->
            val tone = when {
                ap.signalDbm >= -60 -> c.green
                ap.signalDbm >= -75 -> c.amber
                else -> c.red
            }
            val barFrac = ((ap.signalDbm + 100) / 60f).coerceIn(0.08f, 1f)
            SectionCard {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ap.ssid, color = c.text1, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(
                                    "Ch ${ap.channel}",
                                    ap.band.ifBlank { null },
                                    ap.encryption,
                                    ap.bssid
                                ).joinToString(" · "),
                                color = c.text2,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("${ap.signalDbm} dBm", color = tone, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(c.surfaceAlt)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(barFrac)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(tone)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelSpectrumChart(aps: List<AirViewAp>, ownChannel: Int) {
    val c = LocalEasyWRTColors.current
    val grouped = remember(aps) {
        aps.groupBy { it.channel }.mapValues { (_, list) -> list.size }.toSortedMap()
    }
    if (grouped.isEmpty()) {
        Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
            Text(
                if (ownChannel > 0) "Your radio is on Ch $ownChannel · tap Scan for interference" else "No scan data yet",
                color = c.text3,
                fontSize = 12.sp
            )
        }
        return
    }
    val maxCount = grouped.values.maxOrNull()?.coerceAtLeast(1) ?: 1
    Column {
        Canvas(modifier = Modifier.fillMaxWidth().height(130.dp)) {
            val w = size.width
            val h = size.height
            val n = grouped.size
            val slot = w / n
            val barW = (slot * 0.62f).coerceIn(10f, 44f)
            grouped.entries.forEachIndexed { idx, (ch, cnt) ->
                val frac = cnt.toFloat() / maxCount
                val bh = (h - 16f) * frac
                val x = idx * slot + (slot - barW) / 2f
                val color = when {
                    ch == ownChannel -> c.blue
                    cnt >= 4 -> c.red
                    cnt >= 2 -> c.amber
                    else -> c.green
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, h - bh),
                    size = Size(barW, bh),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            grouped.entries.forEach { (ch, cnt) ->
                Text(
                    text = "$ch\n($cnt)",
                    color = if (ch == ownChannel) c.blue else c.text3,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = if (ch == ownChannel) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}
