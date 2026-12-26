package com.easywrt.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.ConntrackFlow
import com.easywrt.app.data.DashboardSnapshot
import com.easywrt.app.data.ThroughputPoint
import com.easywrt.app.data.fmtBytes
import com.easywrt.app.ui.theme.LocalBarPadding
import com.easywrt.app.ui.theme.LocalEasyWRTColors

@Composable
fun TrafficScreen(
    snap: DashboardSnapshot,
    livePoints: List<ThroughputPoint>,
    selectedDev: String,
    onSelectDev: (String) -> Unit,
    flows: List<ConntrackFlow>,
    onToggleSqm: (Boolean) -> Unit
) {
    val c = LocalEasyWRTColors.current
    val devs = snap.liveDevices.ifEmpty { listOf(snap.wan.device.ifBlank { "br-lan" }) }.take(5)
    val curIdx = devs.indexOf(selectedDev).coerceAtLeast(0)

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(
            top = LocalBarPadding.current.calculateTopPadding() + 12.dp,
            bottom = LocalBarPadding.current.calculateBottomPadding() + 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "Live monitor") {
                if (devs.size > 1) {
                    SegmentedBar(
                        options = devs,
                        selectedIndex = curIdx,
                        onSelect = { onSelectDev(devs[it]) }
                    )
                    Spacer(Modifier.height(10.dp))
                }
                ThroughputChart(points = livePoints, emptyText = "Measuring interface speed…")
            }
        }

        item {
            val sqm = snap.sqm
            SectionCard(
                title = "SQM QoS",
                trailing = {
                    if (sqm.installed) {
                        Switch(checked = sqm.enabled, onCheckedChange = onToggleSqm)
                    }
                }
            ) {
                if (!sqm.installed) {
                    Text("SQM is not installed on this router.", color = c.text3, fontSize = 12.sp)
                } else {
                    KvRow("Status", if (sqm.enabled) "Enabled" else "Disabled", if (sqm.enabled) c.green else c.text3)
                    KvRow("Interface", sqm.iface)
                    KvRow("Queue", sqm.qdisc)
                    KvRow("Limit", "↓ ${sqm.downKbps / 1000} / ↑ ${sqm.upKbps / 1000} Mbps", showDivider = false)
                }
            }
        }

        item {
            SectionCard(title = "Active flows (${flows.size})") {
                if (flows.isEmpty()) {
                    Text("No active connections.", color = c.text3, fontSize = 12.sp)
                }
            }
        }

        items(flows.take(40)) { f ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${f.src} → ${f.dst}", color = c.text1, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${f.proto} · ${f.packets} pkts", color = c.text3, fontSize = 11.sp)
                }
                Text(fmtBytes(f.bytes), color = c.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            HorizontalDivider(color = c.border, thickness = 0.5.dp)
        }
    }
}
