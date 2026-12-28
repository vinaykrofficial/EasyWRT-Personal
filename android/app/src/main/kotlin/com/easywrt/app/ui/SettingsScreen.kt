package com.easywrt.app.ui

import android.content.Intent

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.DashboardSnapshot
import com.easywrt.app.data.fmtUptime
import com.easywrt.app.data.installedAppVersion
import com.easywrt.app.ui.theme.LocalBarPadding
import com.easywrt.app.ui.theme.LocalEasyWRTColors
import com.easywrt.app.ui.theme.POPULAR_GOOGLE_FONTS
import com.easywrt.app.ui.theme.SYSTEM_FONT_NAME
import com.easywrt.app.ui.theme.ThemeMode
import com.easywrt.app.ui.theme.fetchGoogleFontFamily
import com.easywrt.app.ui.theme.loadCachedFontFamily
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily

private data class MenuEntry(
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color? = null,
    val valueText: String = "",
    val onClick: () -> Unit
)

@Composable
fun SettingsScreen(
    snap: DashboardSnapshot,
    sectionTab: Int,
    onSectionTab: (Int) -> Unit,
    adminListState: LazyListState = rememberLazyListState(),
    luciListState: LazyListState = rememberLazyListState(),
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    fontName: String = SYSTEM_FONT_NAME,
    fontLoading: Boolean = false,
    fontError: String? = null,
    onSelectFont: (String) -> Unit = {},
    onToggleWifi: (String, Boolean) -> Unit,
    onOpenAirView: () -> Unit,
    onOpenTool: (NativeTool) -> Unit,
    appLockEnabled: Boolean = false,
    onAppLockChange: (Boolean) -> Unit = {},
    alertsEnabled: Boolean = false,
    onAlertsChange: (Boolean) -> Unit = {},
    onReboot: () -> Unit,
    onLogout: () -> Unit
) {
    val c = LocalEasyWRTColors.current
    var query by remember { mutableStateOf("") }
    var fontExpanded by remember { mutableStateOf(false) }
    var showCustomFontDialog by remember { mutableStateOf(false) }
    var customFontDraft by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    val previewFamilies = remember { mutableStateMapOf<String, FontFamily>() }
    LaunchedEffect(fontExpanded) {
        if (fontExpanded) {
            previewFamilies[SYSTEM_FONT_NAME] = FontFamily.Default
            POPULAR_GOOGLE_FONTS.forEach { fname ->
                if (!previewFamilies.containsKey(fname)) {
                    loadCachedFontFamily(ctx, fname)?.let { previewFamilies[fname] = it }
                }
            }
            POPULAR_GOOGLE_FONTS.forEach { fname ->
                if (!previewFamilies.containsKey(fname)) {
                    fetchGoogleFontFamily(ctx, fname).onSuccess { previewFamilies[fname] = it }
                }
            }
        }
    }
    var showReboot by remember { mutableStateOf(false) }
    val q = query.trim().lowercase()

    val barPad = LocalBarPadding.current
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = barPad.calculateTopPadding())) {
        Spacer(Modifier.height(10.dp))
        SegmentedBar(
            options = listOf("Admin Settings", "Advanced (LuCI)"),
            selectedIndex = sectionTab,
            onSelect = onSectionTab,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search settings…", fontSize = 13.sp) },
            leadingIcon = { Icon(UnifiIcons.Search, contentDescription = null, tint = c.text3, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))

        AnimatedContent(
            targetState = sectionTab,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 6 * dir } + fadeIn(tween(170, easing = FastOutSlowInEasing))) togetherWith
                    (slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 6 * dir } + fadeOut(tween(120)))
            },
            label = "settingsTab"
        ) { currentTab ->
            LazyColumn(
                state = if (currentTab == 0) adminListState else luciListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = barPad.calculateBottomPadding() + 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (currentTab == 0) {
                    if (q.isEmpty()) {
                        item {
                            GroupHeader("Appearance")
                            GroupedCard {
                                Column {
                                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Theme", color = c.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        SegmentedBar(
                                            options = ThemeMode.entries.map { it.label },
                                            selectedIndex = ThemeMode.entries.indexOf(themeMode),
                                            onSelect = { onThemeMode(ThemeMode.entries[it]) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    HorizontalDivider(color = c.border, thickness = 0.6.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { fontExpanded = true }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(c.blue.copy(alpha = 0.14f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("Aa", color = c.blue, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = previewFamilies[fontName] ?: FontFamily.Default)
                                            }
                                            Column {
                                                Text("Font", color = c.text1, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                                if (!fontError.isNullOrBlank()) {
                                                    Text(fontError, color = c.red, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                        Box {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = c.surfaceAlt,
                                                border = androidx.compose.foundation.BorderStroke(0.8.dp, c.border)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (fontLoading) {
                                                        CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = c.blue)
                                                    }
                                                    Text(
                                                        if (fontName == SYSTEM_FONT_NAME) "System" else fontName,
                                                        color = c.text1,
                                                        fontFamily = previewFamilies[fontName] ?: FontFamily.Default,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text("▾", color = c.text3, fontSize = 11.sp)
                                                }
                                            }
                                            DropdownMenu(
                                                expanded = fontExpanded,
                                                onDismissRequest = { fontExpanded = false },
                                                modifier = Modifier
                                                    .widthIn(min = 210.dp)
                                                    .heightIn(max = 360.dp)
                                                    .background(c.surface)
                                            ) {
                                                (listOf(SYSTEM_FONT_NAME) + POPULAR_GOOGLE_FONTS).forEach { fname ->
                                                    val selected = fontName.equals(fname, ignoreCase = true)
                                                    DropdownMenuItem(
                                                        text = {
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Text(
                                                                    if (fname == SYSTEM_FONT_NAME) "System (Default)" else fname,
                                                                    fontFamily = previewFamilies[fname] ?: FontFamily.Default,
                                                                    fontSize = 14.sp,
                                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                                    color = if (selected) c.blue else c.text1
                                                                )
                                                                if (selected) {
                                                                    Text("✓", color = c.blue, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                                                }
                                                            }
                                                        },
                                                        onClick = {
                                                            fontExpanded = false
                                                            onSelectFont(fname)
                                                        }
                                                    )
                                                }
                                                HorizontalDivider(color = c.border, thickness = 0.6.dp)
                                                DropdownMenuItem(
                                                    text = {
                                                        Text("Custom Google Font…", color = c.blue, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                                    },
                                                    onClick = {
                                                        fontExpanded = false
                                                        customFontDraft = ""
                                                        showCustomFontDialog = true
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = c.border, thickness = 0.6.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                ctx.startActivity(
                                                    Intent(ctx, com.easywrt.app.widget.WidgetConfigActivity::class.java)
                                                )
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(c.blue.copy(alpha = 0.14f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(UnifiIcons.Settings, contentDescription = null, tint = c.blue, modifier = Modifier.size(18.dp))
                                            }
                                            Column {
                                                Text("Home Screen Widget", color = c.text1, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                                Text("Theme, transparency & font", color = c.text3, fontSize = 11.sp)
                                            }
                                        }
                                        Icon(UnifiIcons.ChevronRight, contentDescription = null, tint = c.text3, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            if (showCustomFontDialog) {
                                AlertDialog(
                                    onDismissRequest = { showCustomFontDialog = false },
                                    containerColor = c.surface,
                                    title = { Text("Custom Google Font", color = c.text1) },
                                    text = {
                                        OutlinedTextField(
                                            value = customFontDraft,
                                            onValueChange = { customFontDraft = it },
                                            placeholder = { Text("e.g. Lora, Playfair Display") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    },
                                    confirmButton = {
                                        TextButton(
                                            enabled = customFontDraft.isNotBlank(),
                                            onClick = {
                                                val name = customFontDraft.trim()
                                                showCustomFontDialog = false
                                                onSelectFont(name)
                                            }
                                        ) { Text("Apply", color = c.blue) }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showCustomFontDialog = false }) { Text("Cancel", color = c.text2) }
                                    }
                                )
                            }
                        }
                    }

                    val networkEntries = listOf(
                        MenuEntry("WiFi & SSIDs", "Edit names, passwords & encryption", UnifiIcons.Wifi, c.blue, "${snap.wifiIfaces.count { it.up }} on") { onOpenTool(NativeTool.WIRELESS) },
                        MenuEntry("Data Map", "Interactive globe · where your data goes", UnifiIcons.Globe, c.blue) { onOpenTool(NativeTool.DATA_MAP) },
                        MenuEntry("AirView Channel Scan", "Spectrum & interference analyzer", UnifiIcons.Dashboard, c.green) { onOpenAirView() },
                        MenuEntry("Networks & Interfaces", "IPv4, protocol, DNS & restart", UnifiIcons.Port, c.blue, "${snap.networks.size}") { onOpenTool(NativeTool.INTERFACES) },
                        MenuEntry("MultiWAN (mwan3)", "Failover & link tracking", UnifiIcons.Globe, if (snap.mwanIfaces.any { it.status == "online" }) c.green else c.text3, if (snap.mwanIfaces.isNotEmpty()) "${snap.mwanIfaces.count { it.status == "online" }}/${snap.mwanIfaces.size}" else "Off") { onOpenTool(NativeTool.MWAN3) },
                        MenuEntry("SQM QoS", "Bandwidth limits & queue control", UnifiIcons.Traffic, if (snap.sqm.enabled) c.green else c.text3, if (snap.sqm.installed) (if (snap.sqm.enabled) "On" else "Off") else "—") { onOpenTool(NativeTool.SQM) }
                    ).filter { q.isEmpty() || it.label.lowercase().contains(q) || it.subtitle.lowercase().contains(q) }

                    if (networkEntries.isNotEmpty()) {
                        item {
                            GroupHeader("Network & Wireless")
                            GroupedMenuCard(networkEntries)
                        }
                    }

                    val securityEntries = listOf(
                        MenuEntry("adblock-lean-plus", "DNS ad & tracker blocking", UnifiIcons.Shield, if (snap.adblock.running) c.green else c.amber, if (snap.adblock.running) "Active" else "Off") { onOpenTool(NativeTool.ADBLOCK) },
                        MenuEntry("Firewall & Port Forwards", "Manage rules & DNAT forwards", UnifiIcons.Shield, c.red) { onOpenTool(NativeTool.FIREWALL) },
                        MenuEntry("Speed Test", "Router WAN download probe & history", UnifiIcons.Dashboard, c.blue) { onOpenTool(NativeTool.SPEEDTEST) },
                        MenuEntry("Config Backup", "Download .tar.gz archive to phone", UnifiIcons.Refresh, c.green) { onOpenTool(NativeTool.BACKUP) },
                        MenuEntry("Router Console", "Run quick shell commands", UnifiIcons.Settings, c.amber) { onOpenTool(NativeTool.CONSOLE) },
                        MenuEntry("4G / 5G Modem", "Cellular signal & carrier info", UnifiIcons.Globe, c.blue) { onOpenTool(NativeTool.MODEM) },
                        MenuEntry("DHCP & DNS Leases", "Active & static reservations", UnifiIcons.Clients, c.blue, "${snap.dhcpLeases.size}") { onOpenTool(NativeTool.DHCP) },
                        MenuEntry("Routing Table", "Live IPv4 routes & gateways", UnifiIcons.Topology, c.blue) { onOpenTool(NativeTool.ROUTING) },
                        MenuEntry("System Log", "Live searchable logread", UnifiIcons.Search, c.text2) { onOpenTool(NativeTool.LOGS) }
                    ).filter { q.isEmpty() || it.label.lowercase().contains(q) || it.subtitle.lowercase().contains(q) }

                    if (securityEntries.isNotEmpty()) {
                        item {
                            GroupHeader("Security & Services")
                            GroupedMenuCard(securityEntries)
                        }
                    }

                    if (q.isEmpty() && snap.wifiIfaces.isNotEmpty()) {
                        item {
                            GroupHeader("WiFi Quick Toggles")
                            GroupedCard {
                                snap.wifiIfaces.forEachIndexed { idx, w ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            TintedIcon(UnifiIcons.Wifi, if (w.up) c.green else c.text3)
                                            Spacer(Modifier.width(12.dp))
                                            Column {
                                                Text(w.ssid.ifBlank { w.ifname }, color = c.text1, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                                Text(
                                                    listOfNotNull(w.band.ifBlank { null }, if (w.channel > 0) "Ch ${w.channel}" else null, "${w.clientsCount} clients").joinToString(" · "),
                                                    color = c.text2, fontSize = 11.sp
                                                )
                                            }
                                        }
                                        Switch(
                                            checked = !w.disabled,
                                            onCheckedChange = { if (w.section.isNotBlank()) onToggleWifi(w.section, it) }
                                        )
                                    }
                                    if (idx < snap.wifiIfaces.lastIndex) {
                                        HorizontalDivider(color = c.border, thickness = 0.6.dp, modifier = Modifier.padding(start = 60.dp))
                                    }
                                }
                            }
                        }
                    }

                    if (q.isEmpty()) {
                        item {
                            GroupHeader("System & Session")
                            GroupedCard {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                    KvRow("Hostname", snap.board.hostname)
                                    if (snap.board.model.isNotBlank()) KvRow("Model", snap.board.model)
                                    if (snap.board.release.isNotBlank()) KvRow("Firmware", snap.board.release)
                                    if (snap.board.kernel.isNotBlank()) KvRow("Kernel", snap.board.kernel)
                                    KvRow("Uptime", fmtUptime(snap.board.uptimeSec), showDivider = false)
                                    Spacer(Modifier.height(10.dp))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(onClick = { showReboot = true }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                                            Text("Reboot", color = c.amber, fontWeight = FontWeight.Medium)
                                        }
                                        OutlinedButton(onClick = onLogout, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                                            Text("Log out", color = c.red, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                }
                            }
                        }
                        item {
                            GroupHeader("App Security & Alerts")
                            GroupedCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        TintedIcon(UnifiIcons.Shield, c.blue)
                                        Spacer(Modifier.width(12.dp))
                                        Column {
                                            Text("Biometric / PIN App Lock", color = c.text1, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                            Text("Require unlock when opening EasyWRT", color = c.text2, fontSize = 11.sp)
                                        }
                                    }
                                    Switch(checked = appLockEnabled, onCheckedChange = onAppLockChange)
                                }
                                HorizontalDivider(color = c.border, thickness = 0.6.dp, modifier = Modifier.padding(start = 60.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        TintedIcon(UnifiIcons.Power, c.amber)
                                        Spacer(Modifier.width(12.dp))
                                        Column {
                                            Text("Router Alerts", color = c.text1, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                            Text("Notify on WAN drop, new device or high RAM", color = c.text2, fontSize = 11.sp)
                                        }
                                    }
                                    Switch(checked = alertsEnabled, onCheckedChange = onAlertsChange)
                                }
                            }
                        }
                        item {
                            GroupHeader("App Updates")
                            AppUpdaterCard()
                        }
                        item {
                            // Subtle developer footnote & compliment
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "EasyWRT-Personal · v${remember(ctx) { installedAppVersion(ctx) }}",
                                    color = c.text2,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Built with care for clean, fast, effortless OpenWrt control.",
                                    color = c.text3,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "Huge kudos to the developer for crafting something this sharp and dependable.",
                                    color = c.blue,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                } else {
                    val groups = listOf(
                        "WiFi & Spectrum" to listOf(
                            MenuEntry("Wireless", "SSIDs, passwords & encryption", UnifiIcons.Wifi, c.blue) { onOpenTool(NativeTool.WIRELESS) },
                            MenuEntry("AirView Channel Scan", "Live spectrum & nearby APs", UnifiIcons.Dashboard, c.green) { onOpenAirView() }
                        ),
                        "Networks" to listOf(
                            MenuEntry("Interfaces", "IPv4, protocol, DNS & restart", UnifiIcons.Port, c.blue) { onOpenTool(NativeTool.INTERFACES) },
                            MenuEntry("DHCP & DNS", "Active & static leases", UnifiIcons.Clients, c.blue) { onOpenTool(NativeTool.DHCP) },
                            MenuEntry("Routing", "Live IPv4 routing table", UnifiIcons.Topology, c.blue) { onOpenTool(NativeTool.ROUTING) },
                            MenuEntry("MultiWAN (mwan3)", "Failover & link tracking", UnifiIcons.Globe, c.green) { onOpenTool(NativeTool.MWAN3) }
                        ),
                        "Internet & VPN" to listOf(
                            MenuEntry("Diagnostics", "Ping, Traceroute & NSLookup", UnifiIcons.Search, c.amber) { onOpenTool(NativeTool.DIAGNOSTICS) },
                            MenuEntry("WireGuard & Tailscale", "Live tunnel & peer cards", UnifiIcons.Shield, c.green) { onOpenTool(NativeTool.VPN) }
                        ),
                        "Security & Traffic" to listOf(
                            MenuEntry("Firewall & Rules", "Port forwards & rules", UnifiIcons.Shield, c.red) { onOpenTool(NativeTool.FIREWALL) },
                            MenuEntry("Bandwidth Monitor", "Stacked usage chart per device", UnifiIcons.Traffic, c.blue) { onOpenTool(NativeTool.BANDWIDTH) },
                            MenuEntry("SQM QoS", "Queue limits & enable toggle", UnifiIcons.Dashboard, c.green) { onOpenTool(NativeTool.SQM) }
                        ),
                        "Services" to listOf(
                            MenuEntry("adblock-lean-plus", "Stats, pause, resume & update", UnifiIcons.Shield, c.amber) { onOpenTool(NativeTool.ADBLOCK) }
                        ),
                        "System" to listOf(
                            MenuEntry("System & Administration", "Hostname, timezone & info", UnifiIcons.Router, c.blue) { onOpenTool(NativeTool.SYSTEM_ADMIN) },
                            MenuEntry("Software & Packages", "Installed, available & updates", UnifiIcons.Settings, c.blue) { onOpenTool(NativeTool.SOFTWARE) },
                            MenuEntry("Startup Services", "Start, stop & enable scripts", UnifiIcons.Power, c.amber) { onOpenTool(NativeTool.STARTUP) },
                            MenuEntry("Scheduled Tasks", "Edit /etc/crontabs/root", UnifiIcons.Refresh, c.blue) { onOpenTool(NativeTool.CRONTAB) },
                            MenuEntry("Mount Points", "Disk space & extroot", UnifiIcons.Port, c.text2) { onOpenTool(NativeTool.MOUNTS) }
                        ),
                        "Status" to listOf(
                            MenuEntry("System Log", "Searchable logread viewer", UnifiIcons.Search, c.text2) { onOpenTool(NativeTool.LOGS) },
                            MenuEntry("Processes", "Running tasks & memory", UnifiIcons.Dashboard, c.text2) { onOpenTool(NativeTool.PROCESSES) }
                        )
                    )

                    groups.forEach { (title, list) ->
                        val filtered = list.filter {
                            q.isEmpty() || title.lowercase().contains(q) ||
                                it.label.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
                        }
                        if (filtered.isNotEmpty()) {
                            item {
                                GroupHeader(title)
                                GroupedMenuCard(filtered)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReboot) {
        AlertDialog(
            onDismissRequest = { showReboot = false },
            containerColor = c.surface,
            title = { Text("Reboot router?", color = c.text1) },
            text = { Text("Connected devices will temporarily lose internet access.", color = c.text2) },
            confirmButton = { TextButton(onClick = { showReboot = false; onReboot() }) { Text("Reboot", color = c.red) } },
            dismissButton = { TextButton(onClick = { showReboot = false }) { Text("Cancel", color = c.text2) } }
        )
    }
}

@Composable
private fun GroupHeader(title: String) {
    val c = LocalEasyWRTColors.current
    Text(
        text = title.uppercase(),
        color = c.text3,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
    )
}

@Composable
private fun GroupedCard(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalEasyWRTColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = c.surface,
        border = BorderStroke(0.75.dp, c.border)
    ) {
        Column(content = content)
    }
}

@Composable
private fun GroupedMenuCard(entries: List<MenuEntry>) {
    val c = LocalEasyWRTColors.current
    GroupedCard {
        entries.forEachIndexed { idx, e ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { e.onClick() }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    TintedIcon(e.icon, e.tint ?: c.blue)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(e.label, color = c.text1, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (e.subtitle.isNotBlank()) {
                            Text(e.subtitle, color = c.text2, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (e.valueText.isNotBlank()) {
                        Text(
                            text = e.valueText,
                            color = c.text2,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Icon(UnifiIcons.ChevronRight, contentDescription = null, tint = c.text3, modifier = Modifier.size(16.dp))
                }
            }
            if (idx < entries.lastIndex) {
                HorizontalDivider(color = c.border, thickness = 0.6.dp, modifier = Modifier.padding(start = 60.dp))
            }
        }
    }
}

@Composable
private fun TintedIcon(icon: ImageVector, tint: Color) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}
