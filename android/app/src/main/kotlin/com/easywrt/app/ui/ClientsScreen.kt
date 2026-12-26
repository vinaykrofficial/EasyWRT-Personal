package com.easywrt.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.ClientInfo
import com.easywrt.app.data.fmtBytes
import com.easywrt.app.data.fmtRate
import com.easywrt.app.ui.theme.LocalBarPadding
import com.easywrt.app.ui.theme.LocalEasyWRTColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientsScreen(
    clients: List<ClientInfo>,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onAssignFixedIp: (ClientInfo) -> Unit = {},
    onDisconnectWifi: (ClientInfo) -> Unit = {},
    onWakeClient: (ClientInfo) -> Unit = {},
    onBlockClient: (ClientInfo) -> Unit = {}
) {
    val c = LocalEasyWRTColors.current
    val clipboard = LocalClipboardManager.current
    var query by remember { mutableStateOf("") }
    var filterTab by remember { mutableIntStateOf(0) } // All, Online, WiFi, Wired
    var selected by remember { mutableStateOf<ClientInfo?>(null) }
    var actionNote by remember { mutableStateOf<String?>(null) }

    val filtered = remember(clients, query, filterTab) {
        val q = query.trim().lowercase()
        clients.filter {
            val matchFilter = when (filterTab) {
                1 -> it.online
                2 -> it.wireless
                3 -> !it.wireless
                else -> true
            }
            val matchQuery = q.isEmpty() ||
                it.name.lowercase().contains(q) ||
                it.ip.lowercase().contains(q) ||
                it.mac.lowercase().contains(q) ||
                it.vendor.lowercase().contains(q)
            matchFilter && matchQuery
        }
    }

    val barPad = LocalBarPadding.current
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(top = barPad.calculateTopPadding() + 8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search name, IP, MAC or vendor", fontSize = 13.sp) },
            leadingIcon = { Icon(UnifiIcons.Search, contentDescription = null, tint = c.text3, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SegmentedBar(
                options = listOf("All", "Online", "WiFi", "Wired"),
                selectedIndex = filterTab,
                onSelect = { filterTab = it }
            )
            Text("${filtered.size}", color = c.text3, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = barPad.calculateBottomPadding() + 16.dp)
        ) {
            items(filtered, key = { it.mac }) { client ->
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable { selected = client },
                    shape = RoundedCornerShape(12.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatusDot(if (client.online) c.green else c.text3, 8)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = client.name,
                                color = c.text1,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOfNotNull(
                                    client.vendor.ifBlank { null },
                                    client.ip.ifBlank { client.mac },
                                    client.via
                                ).joinToString(" · "),
                                color = c.text2,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "↓ ${fmtRate(client.downBps)}",
                                color = if (client.downBps > 0) c.download else c.text3,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "↑ ${fmtRate(client.upBps)}",
                                color = if (client.upBps > 0) c.upload else c.text3,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
        }
    }

    selected?.let { client ->
        ModalBottomSheet(
            onDismissRequest = { selected = null; actionNote = null },
            containerColor = c.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusDot(if (client.online) c.green else c.text3, 10)
                    Text(client.name, color = c.text1, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(12.dp))
                KvRow("IP Address", client.ip.ifBlank { "-" })
                KvRow("MAC Address", client.mac)
                if (client.vendor.isNotBlank()) KvRow("Vendor", client.vendor)
                KvRow("Connection", client.via)
                if (client.signalDbm != null) KvRow("Signal", "${client.signalDbm} dBm")
                KvRow("Download", fmtRate(client.downBps), valueColor = c.download)
                KvRow("Upload", fmtRate(client.upBps), valueColor = c.upload)
                KvRow("Data Usage", fmtBytes(client.rxBytes + client.txBytes), showDivider = false)
                Spacer(Modifier.height(12.dp))
                if (!actionNote.isNullOrBlank()) {
                    Text(actionNote.orEmpty(), color = c.green, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (client.ip.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(client.ip))
                                actionNote = "Copied IP: ${client.ip}"
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Copy IP", fontSize = 12.sp) }
                    }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(client.mac))
                            actionNote = "Copied MAC"
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("Copy MAC", fontSize = 12.sp) }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (client.ip.isNotBlank()) {
                        Button(
                            onClick = {
                                onAssignFixedIp(client)
                                actionNote = "Assigned fixed IP ${client.ip}"
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                            modifier = Modifier.weight(1f)
                        ) { Text("Fix IP", fontSize = 12.sp) }
                    }
                    if (client.wireless) {
                        OutlinedButton(
                            onClick = {
                                onDisconnectWifi(client)
                                actionNote = "Disconnected from WiFi"
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Disconnect", color = c.red, fontSize = 12.sp) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onWakeClient(client)
                            actionNote = "Sent Wake-on-LAN packet"
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("Wake PC", color = c.green, fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = {
                            onBlockClient(client)
                            actionNote = "Added firewall block rule"
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("Block Internet", color = c.red, fontSize = 12.sp) }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}
