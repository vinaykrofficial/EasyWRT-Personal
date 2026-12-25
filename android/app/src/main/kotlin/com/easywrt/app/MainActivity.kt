package com.easywrt.app

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.*
import com.easywrt.app.ui.*
import com.easywrt.app.ui.theme.EasyWRTTheme
import com.easywrt.app.ui.theme.LocalEasyWRTColors
import com.easywrt.app.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class NavTab(val label: String, val icon: ImageVector) {
    Dashboard("Dashboard", UnifiIcons.Dashboard),
    Topology("Topology", UnifiIcons.Topology),
    Clients("Clients", UnifiIcons.Clients),
    Traffic("Traffic", UnifiIcons.Traffic),
    Settings("Settings", UnifiIcons.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        preferHighestRefreshRate()
        val store = EasyWrtStore(applicationContext)
        setContent {
            EasyWRTApp(store)
        }
    }

    private fun preferHighestRefreshRate() {
        val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
        val supported = currentDisplay?.supportedModes ?: return
        val active = currentDisplay.mode
        val best = supported
            .filter { it.physicalWidth == active.physicalWidth && it.physicalHeight == active.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply {
            preferredDisplayModeId = best.modeId
        }
    }
}

@Composable
private fun EasyWRTApp(store: EasyWrtStore) {
    var themeMode by remember { mutableStateOf(store.loadThemeMode()) }
    var config by remember { mutableStateOf(store.loadConfig()) }
    var client by remember { mutableStateOf<UbusClient?>(null) }
    var isConnecting by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (config.password.isNotBlank() && client == null) {
            isConnecting = true
            val u = UbusClient(config)
            val res = u.login()
            isConnecting = false
            res.onSuccess { client = u }
                .onFailure { loginError = it.message }
        }
    }

    EasyWRTTheme(mode = themeMode) {
        val c = LocalEasyWRTColors.current
        Surface(modifier = Modifier.fillMaxSize(), color = c.bg) {
            val activeClient = client
            if (activeClient == null) {
                LoginScreen(
                    initial = config,
                    isConnecting = isConnecting,
                    error = loginError,
                    onConnect = { next ->
                        scope.launch {
                            isConnecting = true
                            loginError = null
                            val u = UbusClient(next)
                            val res = u.login()
                            isConnecting = false
                            res.onSuccess {
                                config = next
                                store.saveConfig(next)
                                client = u
                            }.onFailure {
                                loginError = it.message ?: "Connection failed"
                            }
                        }
                    }
                )
            } else {
                MainShell(
                    config = config,
                    client = activeClient,
                    themeMode = themeMode,
                    onThemeMode = {
                        themeMode = it
                        store.saveThemeMode(it)
                    },
                    onLogout = {
                        store.clearSession()
                        client = null
                        loginError = null
                    }
                )
            }
        }
    }
}

@Composable
private fun MainShell(
    config: RouterConfig,
    client: UbusClient,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    onLogout: () -> Unit
) {
    val c = LocalEasyWRTColors.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(NavTab.Dashboard) }
    var showAirView by remember { mutableStateOf(false) }
    var activeTool by remember { mutableStateOf<NativeTool?>(null) }
    var settingsTab by remember { mutableIntStateOf(0) } // 0 = Admin Settings, 1 = Advanced (LuCI)
    var snap by remember { mutableStateOf(DashboardSnapshot()) }
    var sourceTab by remember { mutableIntStateOf(0) }
    var rangeTab by remember { mutableIntStateOf(0) }
    var metricTab by remember { mutableIntStateOf(0) }
    var selectedWifiDev by remember { mutableStateOf("") }
    var selectedTrafficDev by remember { mutableStateOf("") }
    var chartPoints by remember { mutableStateOf<List<ThroughputPoint>>(emptyList()) }
    var trafficPoints by remember { mutableStateOf<List<ThroughputPoint>>(emptyList()) }
    var flows by remember { mutableStateOf<List<ConntrackFlow>>(emptyList()) }

    // AirView state
    var airViewAps by remember { mutableStateOf<List<AirViewAp>>(emptyList()) }
    var airViewScanning by remember { mutableStateOf(false) }
    var airViewHasScanned by remember { mutableStateOf(false) }
    var airViewIf by remember { mutableStateOf("") }

    val rangeKey = when (rangeTab) {
        1 -> "1h"
        2 -> "1d"
        3 -> "1w"
        4 -> "1m"
        else -> "live"
    }

    val chartDev = remember(snap, sourceTab, selectedWifiDev) {
        if (sourceTab == 1) {
            selectedWifiDev.ifBlank { snap.wifiIfaces.firstOrNull { it.ifname.isNotBlank() }?.ifname.orEmpty() }
        } else {
            snap.wan.device.ifBlank { "wan" }
        }
    }

    val trafficDev = remember(snap, selectedTrafficDev) {
        selectedTrafficDev.ifBlank { snap.wan.device.ifBlank { snap.liveDevices.firstOrNull() ?: "br-lan" } }
    }

    LaunchedEffect(client) {
        while (true) {
            runCatching { snap = client.fetchSnapshot() }
            delay(4000)
        }
    }

    LaunchedEffect(client, chartDev, rangeKey, metricTab, snap.board.hostname) {
        if (chartDev.isBlank()) return@LaunchedEffect
        val cf = if (metricTab == 1) "MAX" else "AVERAGE"
        if (rangeKey == "live") {
            chartPoints = client.fetchLiveHistory(chartDev)
            while (true) {
                delay(2000)
                val pt = client.computeLiveRates(chartDev)
                if (pt != null) chartPoints = (chartPoints + pt).takeLast(150)
            }
        } else {
            chartPoints = client.fetchRrdHistory(snap.board.hostname, chartDev, rangeKey, cf)
        }
    }

    LaunchedEffect(client, tab, trafficDev) {
        if (tab != NavTab.Traffic) return@LaunchedEffect
        trafficPoints = client.fetchLiveHistory(trafficDev)
        while (true) {
            val pt = client.computeLiveRates(trafficDev)
            if (pt != null) trafficPoints = (trafficPoints + pt).takeLast(90)
            flows = client.fetchConntrack()
            delay(2500)
        }
    }

    // Handle Android back gesture/button cleanly inside the app
    BackHandler(enabled = showAirView || activeTool != null || tab != NavTab.Dashboard) {
        when {
            showAirView -> showAirView = false
            activeTool != null -> activeTool = null
            tab != NavTab.Dashboard -> tab = NavTab.Dashboard
        }
    }

    Scaffold(
        containerColor = c.bg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.surface)
                    .statusBarsPadding()
                    .height(52.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (showAirView || activeTool != null) {
                        TextButton(
                            onClick = { showAirView = false; activeTool = null },
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text("‹ Back", color = c.blue, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                        Text(
                            text = if (showAirView) "AirView" else activeTool?.title.orEmpty(),
                            color = c.text1,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Icon(UnifiIcons.Router, contentDescription = null, tint = c.blue, modifier = Modifier.size(22.dp))
                        Text(
                            text = snap.board.hostname.ifBlank { "EasyWRT" },
                            color = c.text1,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { scope.launch { snap = client.fetchSnapshot() } }) {
                        Icon(UnifiIcons.Refresh, contentDescription = "Refresh", tint = c.text2, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                        val next = when (themeMode) {
                            ThemeMode.LIGHT -> ThemeMode.DARK
                            ThemeMode.DARK -> ThemeMode.AMOLED
                            ThemeMode.AMOLED -> ThemeMode.LIGHT
                            ThemeMode.SYSTEM -> ThemeMode.DARK
                        }
                        onThemeMode(next)
                    }) {
                        Icon(
                            if (c.isDark) UnifiIcons.Sun else UnifiIcons.Moon,
                            contentDescription = "Toggle theme",
                            tint = c.text2,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onLogout) {
                        Icon(UnifiIcons.Logout, contentDescription = "Log out", tint = c.text2, modifier = Modifier.size(20.dp))
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = c.surface, tonalElevation = 0.dp) {
                NavTab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = !showAirView && activeTool == null && tab == t,
                        onClick = { showAirView = false; activeTool = null; tab = t },
                        icon = { Icon(t.icon, contentDescription = t.label, modifier = Modifier.size(21.dp)) },
                        label = { Text(t.label, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = c.blue,
                            selectedTextColor = c.blue,
                            unselectedIconColor = c.text3,
                            unselectedTextColor = c.text3,
                            indicatorColor = c.blue.copy(alpha = 0.12f)
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        val routeKey = when {
            showAirView -> "airview"
            activeTool != null -> "tool:${activeTool!!.name}"
            else -> "tab:${tab.ordinal}"
        }
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            AnimatedContent(
                targetState = routeKey,
                transitionSpec = {
                    val isForward = targetState.startsWith("tool:") || targetState == "airview" ||
                        (initialState.startsWith("tab:") && targetState.startsWith("tab:") && targetState > initialState)
                    val dir = if (isForward) 1 else -1
                    (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 5 * dir } + fadeIn(tween(180, easing = FastOutSlowInEasing))) togetherWith
                        (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 6 * dir } + fadeOut(tween(130)))
                },
                label = "navTransition"
            ) { state ->
                when {
                    state == "airview" -> AirViewScreen(
                        snap = snap,
                        aps = airViewAps,
                        scanning = airViewScanning,
                        hasScanned = airViewHasScanned,
                        selectedIf = airViewIf,
                        onSelectIf = { airViewIf = it; airViewHasScanned = false },
                        onScan = { ifname, radio ->
                            scope.launch {
                                airViewScanning = true
                                airViewAps = client.scanWifi(ifname, radio)
                                airViewHasScanned = true
                                airViewScanning = false
                            }
                        }
                    )
                    state.startsWith("tool:") -> {
                        val tool = NativeTool.entries.firstOrNull { "tool:${it.name}" == state } ?: NativeTool.SYSTEM_ADMIN
                        NativeToolScreen(
                            tool = tool,
                            snap = snap,
                            client = client,
                            onRefreshSnap = { scope.launch { snap = client.fetchSnapshot() } }
                        )
                    }
                    else -> when (tab) {
                        NavTab.Dashboard -> DashboardScreen(
                            snap = snap,
                            chartPoints = chartPoints,
                            sourceTab = sourceTab,
                            onSourceTab = { sourceTab = it },
                            rangeTab = rangeTab,
                            onRangeTab = { rangeTab = it },
                            metricTab = metricTab,
                            onMetricTab = { metricTab = it },
                            selectedDev = chartDev,
                            onSelectDev = { selectedWifiDev = it },
                            onOpenAirView = { showAirView = true },
                            onOpenTool = { activeTool = it }
                        )
                        NavTab.Topology -> TopologyScreen(snap = snap)
                        NavTab.Clients -> ClientsScreen(clients = snap.clients)
                        NavTab.Traffic -> TrafficScreen(
                            snap = snap,
                            livePoints = trafficPoints,
                            selectedDev = trafficDev,
                            onSelectDev = { selectedTrafficDev = it },
                            flows = flows,
                            onToggleSqm = { enabled ->
                                scope.launch {
                                    client.setSqmEnabled(enabled)
                                    snap = client.fetchSnapshot()
                                }
                            }
                        )
                        NavTab.Settings -> SettingsScreen(
                            snap = snap,
                            sectionTab = settingsTab,
                            onSectionTab = { settingsTab = it },
                            themeMode = themeMode,
                            onThemeMode = onThemeMode,
                            onToggleWifi = { section, enabled ->
                                scope.launch {
                                    client.setWifiEnabled(section, enabled)
                                    snap = client.fetchSnapshot()
                                }
                            },
                            onOpenAirView = { showAirView = true },
                            onOpenTool = { activeTool = it },
                            onReboot = { scope.launch { client.reboot() } },
                            onLogout = onLogout
                        )
                    }
                }
            }
        }
    }
}
