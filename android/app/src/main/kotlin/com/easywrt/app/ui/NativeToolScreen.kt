package com.easywrt.app.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.easywrt.app.data.*
import com.easywrt.app.ui.theme.LocalBarPadding
import com.easywrt.app.ui.theme.LocalEasyWRTColors
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class NativeTool(val title: String) {
    WIRELESS("Wireless"),
    INTERFACES("Interfaces"),
    DHCP("DHCP & DNS"),
    ROUTING("Routing"),
    MWAN3("MultiWAN (mwan3)"),
    DIAGNOSTICS("Diagnostics"),
    VPN("VPN Status"),
    FIREWALL("Firewall & Rules"),
    ADBLOCK("adblock-lean-plus"),
    DATA_MAP("Data Map"),
    BANDWIDTH("Bandwidth Monitor"),
    SPEEDTEST("Speed Test"),
    BACKUP("Config Backup"),
    CONSOLE("Router Console"),
    MODEM("4G / 5G Modem"),
    SQM("SQM QoS"),
    SYSTEM_ADMIN("System & Admin"),
    SOFTWARE("Software & Packages"),
    STARTUP("Startup Services"),
    CRONTAB("Scheduled Tasks"),
    MOUNTS("Mount Points"),
    LOGS("System Log"),
    PROCESSES("Processes")
}

@Composable
private fun InfoRow(label: String, value: String) {
    val c = LocalEasyWRTColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = c.text2, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(value, color = c.text1, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun NativeToolScreen(
    tool: NativeTool,
    snap: DashboardSnapshot,
    client: UbusClient,
    onRefreshSnap: () -> Unit
) {
    val c = LocalEasyWRTColors.current
    val scope = rememberCoroutineScope()
    var rawText by remember(tool) { mutableStateOf("") }
    var loading by remember(tool) { mutableStateOf(false) }
    var statusMsg by remember(tool) { mutableStateOf<String?>(null) }
    var searchQ by remember(tool) { mutableStateOf("") }
    var fwRules by remember(tool) { mutableStateOf<List<FirewallRuleInfo>>(emptyList()) }
    var packages by remember(tool) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var availPackages by remember(tool) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var updatePackages by remember(tool) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var pkgTab by remember(tool) { mutableIntStateOf(0) } // 0=Installed, 1=Available, 2=Updates
    var pkgManager by remember(tool) { mutableStateOf("") }
    var wgIfaces by remember(tool) { mutableStateOf<List<WgInterfaceStatus>>(emptyList()) }
    var tsDevices by remember(tool) { mutableStateOf<List<TailscaleDevice>>(emptyList()) }
    var services by remember(tool) { mutableStateOf<List<String>>(emptyList()) }
    var cronDraft by remember(tool) { mutableStateOf("") }
    var abTab by remember(tool) { mutableIntStateOf(0) } // 0=Overview, 1=Statistics, 2=Lists, 3=Log
    var abDetails by remember(tool) { mutableStateOf(AdblockDetails()) }
    var abLog by remember(tool) { mutableStateOf("") }
    var abCheckDomain by remember(tool) { mutableStateOf("") }
    var abCheckResult by remember(tool) { mutableStateOf<String?>(null) }

    fun loadTool(keepStatus: Boolean = false) {
        scope.launch {
            loading = true
            if (!keepStatus) statusMsg = null
            rawText = when (tool) {
                NativeTool.ROUTING -> client.execCommand("/sbin/ip", listOf("-4", "route", "show", "table", "all"))
                    .ifBlank { client.execCommand("/sbin/route", listOf("-n")) }
                NativeTool.VPN -> {
                    wgIfaces = client.fetchWireGuardStatus()
                    tsDevices = client.fetchTailscaleDevices()
                    ""
                }
                NativeTool.FIREWALL -> {
                    fwRules = client.fetchFirewallRules()
                    ""
                }
                NativeTool.DATA_MAP -> ""
                NativeTool.ADBLOCK -> {
                    abDetails = client.fetchAdblockDetails()
                    abLog = client.fetchAdblockLog()
                    ""
                }
                NativeTool.SOFTWARE -> {
                    val (mgr, list) = client.fetchInstalledPackages()
                    pkgManager = mgr
                    packages = list
                    updatePackages = client.fetchUpgradablePackages()
                    if (pkgTab == 1 && availPackages.isEmpty()) {
                        availPackages = client.fetchAvailablePackages()
                    }
                    ""
                }
                NativeTool.STARTUP -> {
                    services = client.execCommand("/bin/ls", listOf("/etc/init.d"))
                        .lineSequence().map { it.trim() }.filter { it.isNotBlank() }.sorted().toList()
                    ""
                }
                NativeTool.CRONTAB -> {
                    cronDraft = client.readFile("/etc/crontabs/root")
                    ""
                }
                NativeTool.MODEM -> client.fetchModemStatus()
                NativeTool.LOGS -> client.execCommand("/sbin/logread", listOf("-l", "120"))
                NativeTool.PROCESSES -> client.execCommand("/bin/ps", listOf("w"))
                    .ifBlank { client.execCommand("/bin/ps") }
                NativeTool.MOUNTS -> client.execCommand("/bin/df", listOf("-h"))
                else -> ""
            }
            loading = false
        }
    }

    LaunchedEffect(tool) { loadTool() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(
            top = LocalBarPadding.current.calculateTopPadding() + 12.dp,
            bottom = LocalBarPadding.current.calculateBottomPadding() + 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!statusMsg.isNullOrBlank()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = c.green.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                            StatusDot(c.green, 7)
                            Text(statusMsg.orEmpty(), color = c.text1, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { statusMsg = null }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                            Text("OK", color = c.green, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        when (tool) {
            NativeTool.WIRELESS -> {
                items(snap.wifiIfaces, key = { it.section.ifBlank { it.ifname } }) { w ->
                    var ssid by remember(w.section, w.ssid) { mutableStateOf(w.ssid) }
                    var key by remember(w.section, w.key) { mutableStateOf(w.key) }
                    var enc by remember(w.section, w.encryption) { mutableStateOf(w.encryption.ifBlank { "sae-mixed" }) }
                    var hidden by remember { mutableStateOf(false) }
                    var editing by remember { mutableStateOf(false) }
                    SectionCard(
                        title = "${w.band.ifBlank { w.radio }} · ${w.ssid.ifBlank { w.ifname }}",
                        trailing = {
                            Switch(
                                checked = !w.disabled,
                                onCheckedChange = {
                                    scope.launch {
                                        client.setWifiEnabled(w.section, it)
                                        statusMsg = "Updated ${w.ssid.ifBlank { w.ifname }}"
                                        onRefreshSnap()
                                    }
                                }
                            )
                        }
                    ) {
                        KvRow("Interface", w.ifname.ifBlank { "-" })
                        KvRow("Channel", if (w.channel > 0) "Ch ${w.channel}" else "Auto")
                        KvRow("Clients", "${w.clientsCount}")
                        KvRow("Encryption", w.encryption.ifBlank { "-" }, showDivider = editing)
                        if (editing) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(ssid, { ssid = it }, label = { Text("SSID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                key, { key = it }, label = { Text("Password (leave blank to keep)") },
                                singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(enc, { enc = it }, label = { Text("Encryption (sae-mixed / psk2 / none)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Hide SSID", color = c.text2, fontSize = 13.sp)
                                Switch(checked = hidden, onCheckedChange = { hidden = it })
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val ok = client.updateWifiFull(w.section, ssid.trim(), key, enc.trim(), hidden)
                                            statusMsg = if (ok) "Saved WiFi settings & reloading…" else "Failed to update WiFi"
                                            editing = false
                                            onRefreshSnap()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.blue)
                                ) { Text("Save") }
                                OutlinedButton(onClick = { editing = false }) { Text("Cancel") }
                            }
                        } else {
                            var qrOut by remember { mutableStateOf("") }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { editing = true }) { Text("Edit Settings") }
                                OutlinedButton(onClick = {
                                    scope.launch {
                                        val payload = "WIFI:T:WPA;S:${w.ssid};P:${w.key};;"
                                        val qr = client.generateQrText(payload)
                                        qrOut = qr.ifBlank { "$payload\n(Install qrencode for ASCII QR)" }
                                    }
                                }) { Text("Share QR") }
                            }
                            if (qrOut.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                MonoBlock(qrOut)
                            }
                        }
                    }
                }
            }

            NativeTool.INTERFACES -> {
                items(snap.networks, key = { it.name }) { net ->
                    var editing by remember { mutableStateOf(false) }
                    var proto by remember(net.name) { mutableStateOf(net.proto.lowercase().ifBlank { "dhcp" }) }
                    var ip by remember(net.name, net.ipv4) { mutableStateOf(net.ipv4) }
                    var mask by remember { mutableStateOf("255.255.255.0") }
                    var gw by remember { mutableStateOf("") }
                    var dns by remember { mutableStateOf("") }
                    SectionCard(
                        title = net.name.uppercase(),
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { editing = !editing },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) { Text(if (editing) "Close" else "Edit", fontSize = 11.sp) }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            client.restartInterface(net.name)
                                            statusMsg = "Restarted ${net.name.uppercase()}"
                                            onRefreshSnap()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) { Text("Restart", fontSize = 11.sp) }
                            }
                        }
                    ) {
                        KvRow("Status", if (net.up) "Up" else "Down", if (net.up) c.green else c.red)
                        KvRow("Protocol", net.proto.ifBlank { "-" })
                        KvRow("Device", net.device.ifBlank { "-" })
                        KvRow("IPv4", net.ipv4.ifBlank { "-" })
                        KvRow("Uptime", fmtUptime(net.uptimeSec), showDivider = editing)
                        if (editing) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(proto, { proto = it }, label = { Text("Protocol (static / dhcp / pppoe)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            if (proto.equals("static", ignoreCase = true)) {
                                Spacer(Modifier.height(6.dp))
                                OutlinedTextField(ip, { ip = it }, label = { Text("IPv4 Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Spacer(Modifier.height(6.dp))
                                OutlinedTextField(mask, { mask = it }, label = { Text("Netmask") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Spacer(Modifier.height(6.dp))
                                OutlinedTextField(gw, { gw = it }, label = { Text("Gateway") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(dns, { dns = it }, label = { Text("DNS (comma/space separated)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    scope.launch {
                                        val ok = client.updateInterfaceConfig(net.name, proto.trim(), ip.trim(), mask.trim(), gw.trim(), dns.trim())
                                        statusMsg = if (ok) "Saved ${net.name.uppercase()} & reloading…" else "Failed to save interface"
                                        editing = false
                                        onRefreshSnap()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.blue)
                            ) { Text("Save & Apply") }
                        }
                    }
                }
            }

            NativeTool.DHCP -> {
                item {
                    var host by remember { mutableStateOf("") }
                    var mac by remember { mutableStateOf("") }
                    var ip by remember { mutableStateOf("") }
                    SectionCard(title = "Add Static Lease") {
                        OutlinedTextField(host, { host = it }, label = { Text("Hostname") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(mac, { mac = it }, label = { Text("MAC (AA:BB:CC:DD:EE:FF)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(ip, { ip = it }, label = { Text("IPv4 Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Button(
                            enabled = host.isNotBlank() && mac.isNotBlank() && ip.isNotBlank(),
                            onClick = {
                                scope.launch {
                                    val ok = client.addStaticLease(host.trim(), mac.trim(), ip.trim())
                                    statusMsg = if (ok) "Added static lease for $host" else "Failed to add lease"
                                    if (ok) { host = ""; mac = ""; ip = "" }
                                    onRefreshSnap()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.blue)
                        ) { Text("Add Static Lease") }
                    }
                }
                item {
                    SectionCard(title = "Active DHCP Leases (${snap.dhcpLeases.size})") {
                        if (snap.dhcpLeases.isEmpty()) Text("No active leases.", color = c.text3, fontSize = 12.sp)
                        snap.dhcpLeases.forEachIndexed { i, l ->
                            KvRow(l.hostname, "${l.ip} · ${l.mac.takeLast(8)}", showDivider = i < snap.dhcpLeases.lastIndex)
                        }
                    }
                }
            }

            NativeTool.MWAN3 -> {
                item {
                    SectionCard(
                        title = "MultiWAN (mwan3)",
                        trailing = {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        client.serviceAction("mwan3", "restart")
                                        statusMsg = "Restarted mwan3"
                                        onRefreshSnap()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) { Text("Restart", fontSize = 11.sp) }
                        }
                    ) {
                        if (snap.mwanIfaces.isEmpty()) {
                            Text("mwan3 is not active or not installed on this router.", color = c.text3, fontSize = 12.sp)
                        } else {
                            snap.mwanIfaces.forEachIndexed { i, m ->
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    KvRow(
                                        label = m.name.uppercase(),
                                        value = listOfNotNull(m.status, m.onlineTracking.ifBlank { null }, if (m.uptimeSec > 0) fmtUptime(m.uptimeSec) else null).joinToString(" · "),
                                        valueColor = if (m.status == "online") c.green else c.red,
                                        showDivider = false
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.height(28.dp),
                                            onClick = {
                                                scope.launch {
                                                    statusMsg = client.mwan3Action(m.name, "ifup")
                                                    onRefreshSnap()
                                                }
                                            }
                                        ) { Text("Force Up", fontSize = 11.sp, color = c.green) }
                                        OutlinedButton(
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            modifier = Modifier.height(28.dp),
                                            onClick = {
                                                scope.launch {
                                                    statusMsg = client.mwan3Action(m.name, "ifdown")
                                                    onRefreshSnap()
                                                }
                                            }
                                        ) { Text("Force Down", fontSize = 11.sp, color = c.red) }
                                    }
                                }
                                if (i < snap.mwanIfaces.lastIndex) HorizontalDivider(color = c.border, thickness = 0.75.dp)
                            }
                        }
                    }
                }
            }

            NativeTool.DIAGNOSTICS -> {
                item {
                    var target by remember { mutableStateOf("1.1.1.1") }
                    var output by remember { mutableStateOf("") }
                    var running by remember { mutableStateOf(false) }
                    SectionCard(title = "Network Diagnostics") {
                        OutlinedTextField(target, { target = it }, label = { Text("Host or IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Ping", "Trace", "DNS").forEach { label ->
                                Button(
                                    enabled = !running && target.isNotBlank(),
                                    onClick = {
                                        scope.launch {
                                            running = true
                                            output = "Running $label…"
                                            output = when (label) {
                                                "Ping" -> client.execCommand("/bin/ping", listOf("-c", "4", target.trim()), 15000)
                                                "Trace" -> client.execCommand("/bin/traceroute", listOf("-m", "15", target.trim()), 20000)
                                                else -> client.execCommand("/usr/bin/nslookup", listOf(target.trim()), 12000)
                                            }.ifBlank { "No output returned." }
                                            running = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) { Text(label, fontSize = 12.sp) }
                            }
                        }
                        if (output.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            MonoBlock(output)
                        }
                    }
                }
            }

            NativeTool.FIREWALL -> {
                item {
                    var name by remember { mutableStateOf("") }
                    var proto by remember { mutableStateOf("tcp udp") }
                    var extPort by remember { mutableStateOf("") }
                    var destIp by remember { mutableStateOf("") }
                    var destPort by remember { mutableStateOf("") }
                    var showAdd by remember { mutableStateOf(false) }
                    SectionCard(
                        title = "Firewall Rules & Forwards (${fwRules.size})",
                        trailing = {
                            OutlinedButton(
                                onClick = { showAdd = !showAdd },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) { Text(if (showAdd) "Close" else "+ Forward", fontSize = 11.sp) }
                        }
                    ) {
                        if (showAdd) {
                            OutlinedTextField(name, { name = it }, label = { Text("Rule Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(proto, { proto = it }, label = { Text("Protocol (tcp / udp / tcp udp)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(extPort, { extPort = it }, label = { Text("External Port") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(destIp, { destIp = it }, label = { Text("Internal IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(destPort, { destPort = it }, label = { Text("Internal Port") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Button(
                                enabled = name.isNotBlank() && extPort.isNotBlank() && destIp.isNotBlank(),
                                onClick = {
                                    scope.launch {
                                        val ok = client.addPortForward(name.trim(), proto.trim(), extPort.trim(), destIp.trim(), destPort.ifBlank { extPort }.trim())
                                        statusMsg = if (ok) "Added port forward: $name" else "Failed to add rule"
                                        if (ok) { showAdd = false; name = ""; extPort = ""; destIp = ""; destPort = "" }
                                        fwRules = client.fetchFirewallRules()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.blue)
                            ) { Text("Add Port Forward") }
                        }
                    }
                }
                if (loading) {
                    item { SectionCard { Text("Loading firewall rules…", color = c.text3, fontSize = 12.sp) } }
                } else {
                    items(fwRules, key = { it.section }) { r ->
                        SectionCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(r.name, color = c.text1, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${r.src} → ${r.dest} · ${r.target}", color = c.text2, fontSize = 11.sp)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            client.deleteFirewallRule(r.section)
                                            fwRules = client.fetchFirewallRules()
                                            statusMsg = "Deleted ${r.name}"
                                        }
                                    }) { Text("Del", color = c.red, fontSize = 11.sp) }
                                    Switch(
                                        checked = r.enabled,
                                        onCheckedChange = {
                                            scope.launch {
                                                client.toggleFirewallRule(r.section, it)
                                                fwRules = client.fetchFirewallRules()
                                                statusMsg = "Updated rule: ${r.name}"
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            NativeTool.ROUTING -> {
                item {
                    OutlinedTextField(
                        value = searchQ,
                        onValueChange = { searchQ = it },
                        placeholder = { Text("Filter destination, gateway or interface…", fontSize = 13.sp) },
                        leadingIcon = { Icon(UnifiIcons.Search, contentDescription = null, tint = c.text3, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                val routeRows = rawText.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotBlank() && (searchQ.isBlank() || it.contains(searchQ, ignoreCase = true)) }
                    .map { line ->
                        val parts = line.split(Regex("\\s+"))
                        val dst = parts.firstOrNull().orEmpty()
                        val via = parts.indexOf("via").takeIf { it >= 0 }?.let { parts.getOrNull(it + 1) }.orEmpty()
                        val dev = parts.indexOf("dev").takeIf { it >= 0 }?.let { parts.getOrNull(it + 1) }.orEmpty()
                        val src = parts.indexOf("src").takeIf { it >= 0 }?.let { parts.getOrNull(it + 1) }.orEmpty()
                        val tbl = parts.indexOf("table").takeIf { it >= 0 }?.let { parts.getOrNull(it + 1) } ?: "main"
                        val metric = parts.indexOf("metric").takeIf { it >= 0 }?.let { parts.getOrNull(it + 1) }.orEmpty()
                        Triple(dst to tbl, via to src, dev to metric)
                    }.toList()

                if (loading) {
                    item { SectionCard { Text("Loading routing table…", color = c.text3, fontSize = 12.sp) } }
                } else if (routeRows.isEmpty()) {
                    item { SectionCard { Text("No matching routes.", color = c.text3, fontSize = 12.sp) } }
                } else {
                    val grouped = routeRows.groupBy { it.first.second }
                    grouped.forEach { (table, list) ->
                        item {
                            SectionCard(
                                title = "Table: ${table.replaceFirstChar { it.uppercase() }} (${list.size})",
                                trailing = {
                                    TextButton(onClick = { loadTool() }, contentPadding = PaddingValues(0.dp)) {
                                        Text("Refresh", color = c.blue, fontSize = 12.sp)
                                    }
                                }
                            ) {
                                list.forEachIndexed { idx, (dstTbl, viaSrc, devMetric) ->
                                    val (dst, _) = dstTbl
                                    val (via, src) = viaSrc
                                    val (dev, metric) = devMetric
                                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = dst,
                                                color = if (dst == "default") c.blue else c.text1,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (dev.isNotBlank()) {
                                                Text(
                                                    text = dev,
                                                    color = c.green,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier
                                                        .background(c.green.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        val details = buildList {
                                            if (via.isNotBlank()) add("via $via")
                                            if (src.isNotBlank()) add("src $src")
                                            if (metric.isNotBlank()) add("metric $metric")
                                        }.joinToString(" · ")
                                        if (details.isNotBlank()) {
                                            Text(details, color = c.text2, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    if (idx < list.lastIndex) HorizontalDivider(color = c.border, thickness = 0.6.dp)
                                }
                            }
                        }
                    }
                }
            }

            NativeTool.DATA_MAP -> {}
            NativeTool.ADBLOCK -> {
                item {
                    val tabs = listOf("Overview", "Statistics", "Lists", "Log")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tabs.forEachIndexed { idx, label ->
                            val selected = abTab == idx
                            FilterChip(
                                selected = selected,
                                onClick = { abTab = idx },
                                label = { Text(label, fontSize = 12.sp, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = c.blue.copy(alpha = 0.16f),
                                    selectedLabelColor = c.blue
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = c.border,
                                    selectedBorderColor = c.blue
                                )
                            )
                        }
                    }
                }
                when (abTab) {
                    0 -> {
                        item {
                            val ab = snap.adblock
                            SectionCard(
                                title = "Status",
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusDot(if (ab.running) c.green else c.amber, 8)
                                        Text(
                                            if (ab.running) "Active" else ab.state.ifBlank { "Stopped" },
                                            color = if (ab.running) c.green else c.amber,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    InfoRow("Domains blocked", "%,d".format(ab.blocklistEntries))
                                    if (abDetails.lastUpdate.isNotBlank()) InfoRow("Lists last updated", abDetails.lastUpdate)
                                    if (abDetails.schedule.isNotBlank()) InfoRow("Automatic update", abDetails.schedule)
                                    InfoRow("Start at boot", if (abDetails.enabledAtBoot) "Yes" else "No")
                                    if (abDetails.dnsmasqState.isNotBlank()) InfoRow("dnsmasq", abDetails.dnsmasqState)
                                    if (abDetails.version.isNotBlank()) InfoRow("Version", abDetails.version)
                                    InfoRow("Last 24 hours", "${ab.totalQueries} queries, ${ab.blockedQueries} blocked (${ab.blockedPct}%)")
                                    if (abDetails.upstreamMs > 0) InfoRow("Upstream answer time", "${abDetails.upstreamMs} ms")
                                    InfoRow("Encrypted DNS (DoH)", if (abDetails.dohEnabled) "ON" else "OFF")
                                    InfoRow("Block DNS bypass", if (abDetails.bypassBlocked) "ON" else "OFF")
                                }
                            }
                        }
                        item {
                            SectionCard(title = "Service Controls · ${snap.adblock.listsCount} lists") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                                            onClick = { scope.launch { client.runAdblockAction("reload"); statusMsg = "Updating blocklists…"; onRefreshSnap(); loadTool(true) } }
                                        ) { Text("Update lists", fontSize = 12.sp) }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            onClick = { scope.launch { client.runAdblockAction("restart"); statusMsg = "Restarted adblock-lean-plus"; onRefreshSnap(); loadTool(true) } }
                                        ) { Text("Restart", fontSize = 12.sp) }
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            onClick = { scope.launch { client.runAdblockAction("pause"); statusMsg = "Paused adblock-lean-plus"; onRefreshSnap(); loadTool(true) } }
                                        ) { Text("Pause", color = c.amber, fontSize = 12.sp) }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            onClick = { scope.launch { client.runAdblockAction("resume"); statusMsg = "Resumed adblock-lean-plus"; onRefreshSnap(); loadTool(true) } }
                                        ) { Text("Resume", color = c.green, fontSize = 12.sp) }
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            onClick = { scope.launch { client.runAdblockAction("stop"); statusMsg = "Stopped adblock-lean-plus"; onRefreshSnap(); loadTool(true) } }
                                        ) { Text("Stop", color = c.red, fontSize = 12.sp) }
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            onClick = {
                                                val next = if (abDetails.enabledAtBoot) "disable" else "enable"
                                                scope.launch {
                                                    client.runAdblockAction(next)
                                                    statusMsg = if (next == "enable") "Enabled at boot" else "Disabled at boot"
                                                    loadTool(true)
                                                }
                                            }
                                        ) { Text(if (abDetails.enabledAtBoot) "Disable boot" else "Enable boot", fontSize = 12.sp) }
                                    }
                                }
                            }
                        }
                        item {
                            SectionCard(title = "Would this domain be blocked?") {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = abCheckDomain,
                                            onValueChange = { abCheckDomain = it },
                                            placeholder = { Text("ads.example.com", fontSize = 13.sp) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                                            onClick = { scope.launch { abCheckResult = client.checkAdblockDomain(abCheckDomain) } }
                                        ) { Text("Check", fontSize = 12.sp) }
                                    }
                                    if (!abCheckResult.isNullOrBlank()) {
                                        Text(
                                            abCheckResult!!,
                                            color = if (abCheckResult!!.startsWith("BLOCKED")) c.red else c.text2,
                                            fontSize = 12.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                        if (abDetails.flashLine.isNotBlank()) {
                            item {
                                SectionCard(title = "Router resources") {
                                    Text(abDetails.flashLine, color = c.text2, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                    1 -> {
                        item {
                            val ab = snap.adblock
                            SectionCard(title = "Blocked ratio (24h)") {
                                ProgressMetric(
                                    label = "Blocked",
                                    valueText = "${ab.blockedPct}% (${ab.blockedQueries} / ${ab.totalQueries})",
                                    fraction = if (ab.totalQueries > 0) ab.blockedQueries.toFloat() / ab.totalQueries else 0f,
                                    barColor = c.red
                                )
                            }
                        }
                        item {
                            val ab = snap.adblock
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    MetricTile("Queries (24h)", "${ab.totalQueries}", c.text1, Modifier.weight(1f))
                                    MetricTile("Blocked (24h)", "${ab.blockedQueries}", c.red, Modifier.weight(1f))
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    MetricTile("Blocklist entries", "${ab.blocklistEntries}", c.blue, Modifier.weight(1f))
                                    MetricTile("DNS latency", if (ab.avgLatencyUs > 0) "${ab.avgLatencyUs} µs" else "—", c.green, Modifier.weight(1f))
                                }
                            }
                        }
                        if (snap.adblock.qSeries.isNotEmpty()) {
                            item {
                                val ab = snap.adblock
                                val maxQ = ab.qSeries.maxOrNull()?.coerceAtLeast(1L) ?: 1L
                                SectionCard(title = "24-Hour Query Activity") {
                                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                                        val n = ab.qSeries.size
                                        val slot = size.width / n
                                        val bw = (slot * 0.65f).coerceAtLeast(3f)
                                        for (i in 0 until n) {
                                            val qh = size.height * (ab.qSeries[i].toFloat() / maxQ)
                                            val bh = size.height * ((ab.bSeries.getOrNull(i) ?: 0L).toFloat() / maxQ)
                                            val x = i * slot
                                            drawRoundRect(c.blue.copy(alpha = 0.25f), androidx.compose.ui.geometry.Offset(x, size.height - qh), androidx.compose.ui.geometry.Size(bw, qh), androidx.compose.ui.geometry.CornerRadius(4f, 4f))
                                            drawRoundRect(c.red.copy(alpha = 0.85f), androidx.compose.ui.geometry.Offset(x, size.height - bh), androidx.compose.ui.geometry.Size(bw, bh), androidx.compose.ui.geometry.CornerRadius(4f, 4f))
                                        }
                                    }
                                }
                            }
                        }
                        if (abDetails.topBlocked.isNotEmpty()) {
                            item {
                                SectionCard(title = "Top blocked domains") {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        abDetails.topBlocked.forEach { (dom, cnt) -> InfoRow(dom, "%,d".format(cnt)) }
                                    }
                                }
                            }
                        }
                        if (abDetails.topAllowed.isNotEmpty()) {
                            item {
                                SectionCard(title = "Top allowed domains") {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        abDetails.topAllowed.forEach { (dom, cnt) -> InfoRow(dom, "%,d".format(cnt)) }
                                    }
                                }
                            }
                        }
                        if (abDetails.topClients.isNotEmpty()) {
                            item {
                                SectionCard(title = "Top clients") {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        abDetails.topClients.forEach { (cli, cnt) -> InfoRow(cli, "%,d".format(cnt)) }
                                    }
                                }
                            }
                        }
                    }
                    2 -> {
                        item {
                            SectionCard(
                                title = "Blocklists (${abDetails.lists.size})",
                                trailing = {
                                    TextButton(onClick = { scope.launch { client.runAdblockAction("reload"); statusMsg = "Updating blocklists…"; onRefreshSnap(); loadTool(true) } }) {
                                        Text("Update now", color = c.blue, fontSize = 12.sp)
                                    }
                                }
                            ) {
                                if (abDetails.lists.isEmpty()) {
                                    Text("No blocklists reported by router.", color = c.text2, fontSize = 12.sp)
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        abDetails.lists.forEachIndexed { idx, entry ->
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    StatusDot(if (entry.ok) c.green else c.red, 7)
                                                    Text(entry.name, color = c.text1, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                                }
                                                if (entry.url.isNotBlank()) {
                                                    Text(entry.url, color = c.text3, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                val meta = buildList {
                                                    if (entry.entries > 0) add("%,d entries".format(entry.entries))
                                                    if (entry.unique >= 0) add("%,d unique".format(entry.unique))
                                                    if (entry.sizeBytes > 0) add(fmtBytes(entry.sizeBytes))
                                                }.joinToString(" · ")
                                                if (meta.isNotBlank()) Text(meta, color = c.text2, fontSize = 11.sp)
                                            }
                                            if (idx < abDetails.lists.lastIndex) HorizontalDivider(color = c.border, thickness = 0.6.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        item {
                            SectionCard(
                                title = "adblock-lean log",
                                trailing = {
                                    TextButton(onClick = { scope.launch { abLog = client.fetchAdblockLog() } }) {
                                        Text("Refresh", color = c.blue, fontSize = 12.sp)
                                    }
                                }
                            ) {
                                Text(
                                    abLog.ifBlank { "No log entries loaded." },
                                    color = c.text2,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }

            NativeTool.VPN -> {
                item {
                    SectionCard(
                        title = "WireGuard",
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusDot(if (wgIfaces.isNotEmpty()) c.green else c.text3, 8)
                                TextButton(onClick = { loadTool() }, contentPadding = PaddingValues(0.dp)) {
                                    Text("Refresh", color = c.blue, fontSize = 12.sp)
                                }
                            }
                        }
                    ) {
                        if (loading) {
                            Text("Loading WireGuard…", color = c.text3, fontSize = 12.sp)
                        } else if (wgIfaces.isEmpty()) {
                            Text("No active WireGuard interfaces.", color = c.text3, fontSize = 12.sp)
                        } else {
                            wgIfaces.forEachIndexed { idx, wg ->
                                Text(wg.name, color = c.blue, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(4.dp))
                                if (wg.publicKey.isNotBlank()) KvRow("Public key", wg.publicKey.take(18) + "…")
                                if (wg.listenPort.isNotBlank()) KvRow("Listening port", wg.listenPort, showDivider = wg.peers.isNotEmpty())
                                wg.peers.forEachIndexed { pIdx, p ->
                                    Spacer(Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusDot(if (p.lastHandshake.isNotBlank()) c.green else c.amber, 7)
                                        Text("Peer ${p.publicKey.take(14)}…", color = c.text1, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                    if (p.endpoint.isNotBlank()) KvRow("Endpoint", p.endpoint)
                                    if (p.allowedIps.isNotBlank()) KvRow("Allowed IPs", p.allowedIps)
                                    if (p.lastHandshake.isNotBlank()) KvRow("Last handshake", p.lastHandshake, c.green)
                                    if (p.transferText.isNotBlank()) KvRow("Transfer", p.transferText)
                                    if (p.keepalive.isNotBlank()) KvRow("Keepalive", p.keepalive, showDivider = pIdx < wg.peers.lastIndex)
                                }
                                if (idx < wgIfaces.lastIndex) HorizontalDivider(color = c.border, thickness = 1.dp)
                            }
                        }
                    }
                }
                item {
                    val onlineTs = tsDevices.count { it.online }
                    SectionCard(
                        title = "Tailscale",
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusDot(if (onlineTs > 0) c.green else c.text3, 8)
                                Text(
                                    if (tsDevices.isEmpty()) "Inactive" else "$onlineTs/${tsDevices.size} online",
                                    color = if (onlineTs > 0) c.green else c.text3,
                                    fontSize = 12.sp, fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    ) {
                        if (loading) {
                            Text("Loading Tailscale…", color = c.text3, fontSize = 12.sp)
                        } else if (tsDevices.isEmpty()) {
                            Text("No Tailscale peers reported.", color = c.text3, fontSize = 12.sp)
                        } else {
                            tsDevices.forEachIndexed { idx, d ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        StatusDot(if (d.online) c.green else c.text3, 8)
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(d.name, color = c.text1, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            Text("${d.ip} · ${d.os}", color = c.text2, fontSize = 11.sp)
                                        }
                                    }
                                    Text(
                                        d.status,
                                        color = if (d.online) c.green else c.text3,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (idx < tsDevices.lastIndex) HorizontalDivider(color = c.border, thickness = 0.75.dp)
                            }
                        }
                    }
                }
            }

            NativeTool.SOFTWARE -> {
                item {
                    var pkgName by remember { mutableStateOf("") }
                    SectionCard(title = "Install Package") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = pkgName,
                                onValueChange = { pkgName = it },
                                placeholder = { Text("Package name", fontSize = 13.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = pkgName.isNotBlank() && !loading,
                                onClick = {
                                    scope.launch {
                                        loading = true
                                        statusMsg = "Installing $pkgName…"
                                        val out = client.installPackage(pkgName.trim())
                                        statusMsg = out.lineSequence().lastOrNull()?.take(80) ?: "Done"
                                        pkgName = ""
                                        loadTool()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                                shape = RoundedCornerShape(10.dp)
                            ) { Text("Install", fontSize = 12.sp) }
                        }
                    }
                }
                item {
                    SegmentedBar(
                        options = listOf("Installed (${packages.size})", "Available", "Updates (${updatePackages.size})"),
                        selectedIndex = pkgTab,
                        onSelect = { next ->
                            pkgTab = next
                            if (next == 1 && availPackages.isEmpty()) {
                                scope.launch {
                                    loading = true
                                    availPackages = client.fetchAvailablePackages()
                                    loading = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = searchQ,
                        onValueChange = { searchQ = it },
                        placeholder = { Text("Search packages…", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    val activeList = when (pkgTab) {
                        1 -> availPackages
                        2 -> updatePackages
                        else -> packages
                    }
                    val filtered = activeList.filter {
                        searchQ.isBlank() || it.first.contains(searchQ, ignoreCase = true) || it.second.contains(searchQ, ignoreCase = true)
                    }.take(250)
                    SectionCard(
                        title = when (pkgTab) {
                            1 -> "${activeList.size} available"
                            2 -> "${activeList.size} updates"
                            else -> "${packages.size} installed" + if (pkgManager.isNotBlank()) " · $pkgManager" else ""
                        },
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            loading = true
                                            statusMsg = "Updating package lists…"
                                            val out = client.updatePackageLists()
                                            statusMsg = out.lineSequence().lastOrNull { it.isNotBlank() }?.take(100) ?: "Lists updated"
                                            availPackages = client.fetchAvailablePackages(searchQ)
                                            loadTool(keepStatus = true)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) { Text("Update Lists", fontSize = 11.sp) }
                                TextButton(onClick = {
                                    scope.launch {
                                        loading = true
                                        if (pkgTab == 1) availPackages = client.fetchAvailablePackages(searchQ)
                                        loadTool(keepStatus = true)
                                    }
                                }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                    Text("Refresh", color = c.blue, fontSize = 12.sp)
                                }
                            }
                        }
                    ) {
                        if (loading) {
                            Text("Loading packages…", color = c.text3, fontSize = 12.sp)
                        } else if (filtered.isEmpty()) {
                            Text(
                                when (pkgTab) {
                                    1 -> "Tap Update Lists to fetch available packages."
                                    2 -> "All installed packages are up to date."
                                    else -> "No matching packages."
                                },
                                color = c.text3, fontSize = 12.sp
                            )
                        } else {
                            filtered.forEachIndexed { idx, (name, ver) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(name, color = c.text1, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (ver.isNotBlank()) Text(ver, color = c.text3, fontSize = 11.sp, maxLines = 1)
                                    }
                                    when (pkgTab) {
                                        1 -> TextButton(onClick = {
                                            scope.launch {
                                                statusMsg = "Installing $name…"
                                                client.installPackage(name)
                                                loadTool()
                                            }
                                        }) { Text("Install", color = c.blue, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                        2 -> TextButton(onClick = {
                                            scope.launch {
                                                statusMsg = "Upgrading $name…"
                                                client.upgradePackage(name)
                                                loadTool()
                                            }
                                        }) { Text("Upgrade", color = c.green, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                                        else -> TextButton(onClick = {
                                            scope.launch {
                                                statusMsg = "Removing $name…"
                                                client.removePackage(name)
                                                loadTool()
                                            }
                                        }) { Text("Remove", color = c.red, fontSize = 11.sp) }
                                    }
                                }
                                if (idx < filtered.lastIndex) HorizontalDivider(color = c.border, thickness = 0.6.dp)
                            }
                        }
                    }
                }
            }

            NativeTool.STARTUP -> {
                item {
                    OutlinedTextField(searchQ, { searchQ = it }, placeholder = { Text("Filter services…", fontSize = 13.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                val filtered = services.filter { searchQ.isBlank() || it.contains(searchQ, ignoreCase = true) }
                items(filtered, key = { it }) { svc ->
                    SectionCard {
                        Text(svc, color = c.text1, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("start" to "Start", "restart" to "Restart", "stop" to "Stop", "enable" to "Enable").forEach { (act, lbl) ->
                                OutlinedButton(
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp),
                                    onClick = {
                                        scope.launch {
                                            client.serviceAction(svc, act)
                                            statusMsg = "$lbl sent to $svc"
                                        }
                                    }
                                ) { Text(lbl, fontSize = 10.sp) }
                            }
                        }
                    }
                }
            }

            NativeTool.CRONTAB -> {
                item {
                    SectionCard(title = "Scheduled Tasks (/etc/crontabs/root)") {
                        OutlinedTextField(
                            value = cronDraft,
                            onValueChange = { cronDraft = it },
                            modifier = Modifier.fillMaxWidth().height(200.dp),
                            textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    val ok = client.saveCrontab(cronDraft)
                                    statusMsg = if (ok) "Crontab saved & cron restarted" else "Failed to save crontab"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.blue)
                        ) { Text("Save Crontab") }
                    }
                }
            }

            NativeTool.BANDWIDTH -> {
                val sorted = snap.clients.sortedByDescending { it.rxBytes + it.txBytes }
                val totalRx = sorted.sumOf { it.rxBytes }
                val totalTx = sorted.sumOf { it.txBytes }
                val totalAll = (totalRx + totalTx).coerceAtLeast(1L)
                val maxDev = sorted.maxOfOrNull { it.rxBytes + it.txBytes }?.coerceAtLeast(1L) ?: 1L

                item {
                    SectionCard(title = "Total Usage Summary") {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column { Text("Total", color = c.text3, fontSize = 11.sp); Text(fmtBytes(totalRx + totalTx), color = c.text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                            Column { Text("↓ Download", color = c.text3, fontSize = 11.sp); Text(fmtBytes(totalRx), color = c.download, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                            Column { Text("↑ Upload", color = c.text3, fontSize = 11.sp); Text(fmtBytes(totalTx), color = c.upload, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
                item {
                    SectionCard(title = "Usage by Device (${sorted.size})") {
                        if (sorted.isEmpty()) {
                            Text("No per-device usage recorded yet.", color = c.text3, fontSize = 12.sp)
                        } else {
                            sorted.forEachIndexed { idx, cl ->
                                val sum = cl.rxBytes + cl.txBytes
                                val barFrac = (sum.toFloat() / maxDev).coerceIn(0f, 1f)
                                val downShare = if (sum > 0) cl.rxBytes.toFloat() / sum else 0.5f
                                val pct = (sum * 100.0 / totalAll)
                                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(cl.name, color = c.text1, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Text("${fmtBytes(sum)} (${String.format("%.1f", pct)}%)", color = c.text1, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Spacer(Modifier.height(5.dp))
                                    // Stacked horizontal bar graph (Download green + Upload blue)
                                    Box(modifier = Modifier.fillMaxWidth().height(8.dp).background(c.surfaceAlt, RoundedCornerShape(4.dp))) {
                                        if (barFrac > 0.01f) {
                                            Row(modifier = Modifier.fillMaxWidth(barFrac).fillMaxHeight()) {
                                                Box(modifier = Modifier.weight(downShare.coerceAtLeast(0.01f)).fillMaxHeight().background(c.download, RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp)))
                                                Box(modifier = Modifier.weight((1f - downShare).coerceAtLeast(0.01f)).fillMaxHeight().background(c.upload, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)))
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text("↓ ${fmtBytes(cl.rxBytes)}", color = c.download, fontSize = 10.sp)
                                        Text("↑ ${fmtBytes(cl.txBytes)}", color = c.upload, fontSize = 10.sp)
                                    }
                                }
                                if (idx < sorted.lastIndex) HorizontalDivider(color = c.border, thickness = 0.6.dp)
                            }
                        }
                    }
                }
            }

            NativeTool.SPEEDTEST -> {
                item {
                    val ctx = LocalContext.current
                    val store = remember { EasyWrtStore(ctx) }
                    var history by remember { mutableStateOf(store.loadSpeedHistory()) }
                    var running by remember { mutableStateOf(false) }
                    var latest by remember { mutableStateOf<SpeedTestResult?>(history.firstOrNull()) }
                    var err by remember { mutableStateOf<String?>(null) }
                    val df = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
                    val speedMbps = latest?.downMbps ?: 0.0
                    val gaugeColor = when {
                        speedMbps >= 100.0 -> c.green
                        speedMbps >= 25.0 -> c.blue
                        speedMbps > 0.0 -> c.amber
                        else -> c.text3
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionCard(title = "Router WAN Speed Test") {
                            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(modifier = Modifier.size(168.dp), contentAlignment = Alignment.Center) {
                                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                        val stroke = 14.dp.toPx()
                                        val inset = stroke / 2f
                                        val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                                        drawArc(
                                            color = c.surfaceAlt,
                                            startAngle = 140f,
                                            sweepAngle = 260f,
                                            useCenter = false,
                                            topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                                            size = arcSize,
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                                        )
                                        val frac = (speedMbps / 500.0).toFloat().coerceIn(0f, 1f)
                                        if (frac > 0f) {
                                            drawArc(
                                                color = gaugeColor,
                                                startAngle = 140f,
                                                sweepAngle = 260f * frac,
                                                useCenter = false,
                                                topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                                                size = arcSize,
                                                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        if (running) {
                                            CircularProgressIndicator(color = c.blue, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                                        } else {
                                            Text(
                                                text = latest?.let { String.format(Locale.US, "%.1f", it.downMbps) } ?: "—",
                                                color = c.text1,
                                                fontSize = 32.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text("Mbps", color = c.text3, fontSize = 12.sp)
                                        }
                                    }
                                }
                                Text(
                                    text = latest?.let { "Last run ${df.format(Date(it.timeMs))} · ${it.server}" } ?: "Cloudflare 10 MB download probe",
                                    color = c.text2,
                                    fontSize = 12.sp
                                )
                                if (!err.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(err.orEmpty(), color = c.red, fontSize = 12.sp)
                                }
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    enabled = !running,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                                    modifier = Modifier.fillMaxWidth().height(46.dp),
                                    onClick = {
                                        scope.launch {
                                            running = true
                                            err = null
                                            val res = client.runSpeedTest()
                                            running = false
                                            res.onSuccess {
                                                store.addSpeedResult(it)
                                                latest = it
                                                history = store.loadSpeedHistory()
                                            }.onFailure { err = it.message }
                                        }
                                    }
                                ) {
                                    Text(if (running) "Testing download speed…" else "Run Speed Test", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        if (history.isNotEmpty()) {
                            SectionCard(title = "Recent Results (${history.size})") {
                                history.forEachIndexed { idx, r ->
                                    KvRow(df.format(Date(r.timeMs)), String.format(Locale.US, "%.1f Mbps", r.downMbps), c.green, idx < history.lastIndex)
                                }
                            }
                        }
                    }
                }
            }

            NativeTool.BACKUP -> {
                item {
                    val ctx = LocalContext.current
                    var busy by remember { mutableStateOf(false) }
                    var savedPath by remember { mutableStateOf<File?>(null) }
                    var err by remember { mutableStateOf<String?>(null) }
                    SectionCard(title = "Router Configuration Backup") {
                        Text(
                            "Creates a sysupgrade backup archive (.tar.gz) of your OpenWrt configuration and saves it on your phone.",
                            color = c.text2,
                            fontSize = 12.sp
                        )
                        if (!err.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(err.orEmpty(), color = c.red, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(
                            enabled = !busy,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                scope.launch {
                                    busy = true
                                    err = null
                                    val res = client.createConfigBackupBase64()
                                    busy = false
                                    res.onSuccess { bytes ->
                                        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
                                        val file = File(dir, "easywrt-backup-${System.currentTimeMillis() / 1000}.tar.gz")
                                        file.writeBytes(bytes)
                                        savedPath = file
                                        statusMsg = "Saved backup (${fmtBytes(file.length())})"
                                    }.onFailure { err = it.message }
                                }
                            }
                        ) {
                            Text(if (busy) "Creating backup…" else "Download Config Backup")
                        }
                        savedPath?.let { f ->
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/gzip"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    ctx.startActivity(Intent.createChooser(intent, "Share Router Backup"))
                                }
                            ) { Text("Share ${f.name}", fontSize = 12.sp) }
                        }
                    }
                }
            }

            NativeTool.CONSOLE -> {
                item {
                    var cmd by remember { mutableStateOf("uptime && free -m") }
                    var lastCmd by remember { mutableStateOf("") }
                    var out by remember { mutableStateOf("") }
                    var running by remember { mutableStateOf(false) }
                    val quickCmds = listOf("uptime", "free -m", "df -h", "ip -br a", "wg show", "logread -l 20")
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionCard(title = "Quick Commands") {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                quickCmds.take(3).forEach { qc ->
                                    OutlinedButton(
                                        modifier = Modifier.weight(1f).height(32.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        onClick = { cmd = qc }
                                    ) { Text(qc, fontSize = 11.sp, maxLines = 1) }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                quickCmds.drop(3).forEach { qc ->
                                    OutlinedButton(
                                        modifier = Modifier.weight(1f).height(32.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        onClick = { cmd = qc }
                                    ) { Text(qc, fontSize = 11.sp, maxLines = 1) }
                                }
                            }
                        }
                        SectionCard(title = "Router Shell Console") {
                            OutlinedTextField(
                                value = cmd,
                                onValueChange = { cmd = it },
                                label = { Text("Command") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = !running && cmd.isNotBlank(),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        scope.launch {
                                            running = true
                                            lastCmd = cmd.trim()
                                            out = client.runConsoleCommand(lastCmd)
                                            running = false
                                        }
                                    }
                                ) { Text(if (running) "Running…" else "Run Command") }
                                if (out.isNotBlank()) {
                                    OutlinedButton(
                                        shape = RoundedCornerShape(10.dp),
                                        onClick = { out = ""; lastCmd = "" }
                                    ) { Text("Clear", color = c.text2) }
                                }
                            }
                        }
                        if (out.isNotBlank()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = androidx.compose.ui.graphics.Color(0xFF0D1117)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "$ $lastCmd",
                                        color = androidx.compose.ui.graphics.Color(0xFF10B981),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    HorizontalDivider(color = androidx.compose.ui.graphics.Color(0xFF21262D), thickness = 0.75.dp)
                                    Text(
                                        text = out,
                                        color = androidx.compose.ui.graphics.Color(0xFFE6EDF3),
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }

            NativeTool.SQM -> {
                item {
                    val sqm = snap.sqm
                    var enabled by remember(sqm.enabled) { mutableStateOf(sqm.enabled) }
                    var downMbps by remember(sqm.downKbps) { mutableStateOf((sqm.downKbps / 1000).toString()) }
                    var upMbps by remember(sqm.upKbps) { mutableStateOf((sqm.upKbps / 1000).toString()) }
                    SectionCard(
                        title = "SQM QoS",
                        trailing = {
                            if (sqm.installed) {
                                Switch(
                                    checked = enabled,
                                    onCheckedChange = {
                                        enabled = it
                                        scope.launch {
                                            val ok = client.updateSqmConfig(
                                                it,
                                                (downMbps.toIntOrNull() ?: 0) * 1000,
                                                (upMbps.toIntOrNull() ?: 0) * 1000
                                            )
                                            statusMsg = if (ok) "SQM updated & restarted" else "Failed to update SQM"
                                            onRefreshSnap()
                                        }
                                    }
                                )
                            }
                        }
                    ) {
                        if (!sqm.installed) {
                            Text("SQM is not installed on this router.", color = c.text3, fontSize = 12.sp)
                        } else {
                            KvRow("Interface", sqm.iface)
                            KvRow("Queue discipline", sqm.qdisc, showDivider = false)
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(downMbps, { downMbps = it }, label = { Text("Download limit (Mbps)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(upMbps, { upMbps = it }, label = { Text("Upload limit (Mbps)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    scope.launch {
                                        val ok = client.updateSqmConfig(
                                            enabled,
                                            (downMbps.toIntOrNull() ?: 0) * 1000,
                                            (upMbps.toIntOrNull() ?: 0) * 1000
                                        )
                                        statusMsg = if (ok) "SQM limits saved & restarted" else "Failed to save SQM limits"
                                        onRefreshSnap()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                                shape = RoundedCornerShape(10.dp)
                            ) { Text("Save & Restart SQM") }
                        }
                    }
                }
            }

            NativeTool.SYSTEM_ADMIN -> {
                item {
                    var host by remember(snap.board.hostname) { mutableStateOf(snap.board.hostname) }
                    var tz by remember { mutableStateOf("") }
                    SectionCard(title = "System Identity") {
                        OutlinedTextField(host, { host = it }, label = { Text("Hostname") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(tz, { tz = it }, label = { Text("Timezone (optional, e.g. IST-5:30)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    val ok = client.updateSystemConfig(host.trim(), tz.trim())
                                    statusMsg = if (ok) "System settings saved" else "Failed to save system settings"
                                    onRefreshSnap()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.blue)
                        ) { Text("Save Settings") }
                        Spacer(Modifier.height(10.dp))
                        KvRow("Model", snap.board.model.ifBlank { "-" })
                        KvRow("Firmware", snap.board.release.ifBlank { "-" })
                        KvRow("Kernel", snap.board.kernel.ifBlank { "-" })
                        KvRow("Uptime", fmtUptime(snap.board.uptimeSec), showDivider = false)
                    }
                }
            }

            else -> {
                item {
                    OutlinedTextField(searchQ, { searchQ = it }, placeholder = { Text("Filter output…", fontSize = 13.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    val filtered = remember(rawText, searchQ) {
                        if (searchQ.isBlank()) rawText
                        else rawText.lineSequence().filter { it.contains(searchQ, ignoreCase = true) }.joinToString("\n")
                    }
                    SectionCard(
                        title = tool.title,
                        trailing = {
                            TextButton(onClick = { loadTool() }, contentPadding = PaddingValues(0.dp)) {
                                Text("Refresh", color = c.blue, fontSize = 12.sp)
                            }
                        }
                    ) {
                        if (loading) Text("Loading…", color = c.text3, fontSize = 12.sp)
                        else MonoBlock(filtered.ifBlank { "No output." })
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val c = LocalEasyWRTColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = c.surface,
        border = androidx.compose.foundation.BorderStroke(0.75.dp, c.border)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, color = c.text3, fontSize = 11.sp)
            Text(value, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MonoBlock(text: String) {
    val c = LocalEasyWRTColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.surfaceAlt, RoundedCornerShape(8.dp))
            .padding(10.dp)
    ) {
        Text(
            text = text,
            color = c.text1,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
