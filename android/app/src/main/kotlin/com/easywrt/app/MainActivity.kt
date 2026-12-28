package com.easywrt.app

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.*
import com.easywrt.app.ui.*
import com.easywrt.app.ui.theme.EasyWRTTheme
import com.easywrt.app.ui.theme.LocalBarPadding
import com.easywrt.app.ui.theme.LocalEasyWRTColors
import com.easywrt.app.ui.theme.SYSTEM_FONT_NAME
import com.easywrt.app.ui.theme.ThemeMode
import com.easywrt.app.ui.theme.fetchGoogleFontFamily
import com.easywrt.app.ui.theme.loadCachedFontFamily
import com.easywrt.app.widget.EasyWrtWidgetProvider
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
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var fontName by remember { mutableStateOf(store.loadFontName()) }
    var fontFamily by remember { mutableStateOf(loadCachedFontFamily(ctx, store.loadFontName()) ?: FontFamily.Default) }
    var fontLoading by remember { mutableStateOf(false) }
    var fontError by remember { mutableStateOf<String?>(null) }
    var config by remember { mutableStateOf(store.loadConfig()) }
    var profiles by remember { mutableStateOf(store.loadProfiles()) }
    var appLockEnabled by remember { mutableStateOf(store.isAppLockEnabled()) }
    var alertsEnabled by remember { mutableStateOf(store.isAlertsEnabled()) }
    var unlocked by remember { mutableStateOf(!store.isAppLockEnabled()) }
    var client by remember { mutableStateOf<UbusClient?>(null) }
    var isConnecting by remember { mutableStateOf(false) }
    var isAutoConnecting by remember { mutableStateOf(config.password.isNotBlank()) }
    var loginError by remember { mutableStateOf<String?>(null) }
    var showOnboarding by remember {
        mutableStateOf(!store.hasSeenOnboarding() && config.password.isBlank())
    }

    val selectFont: (String) -> Unit = { chosen ->
        scope.launch {
            fontError = null
            if (chosen.equals(SYSTEM_FONT_NAME, ignoreCase = true) || chosen.isBlank()) {
                fontName = SYSTEM_FONT_NAME
                fontFamily = FontFamily.Default
                store.saveFontName(SYSTEM_FONT_NAME)
            } else {
                fontLoading = true
                val res = fetchGoogleFontFamily(ctx, chosen)
                fontLoading = false
                res.onSuccess { fam ->
                    fontName = chosen.trim()
                    fontFamily = fam
                    store.saveFontName(fontName)
                }.onFailure { err ->
                    fontError = err.message ?: "Failed to load font"
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (fontName != SYSTEM_FONT_NAME && loadCachedFontFamily(ctx, fontName) == null) {
            fetchGoogleFontFamily(ctx, fontName).onSuccess { fontFamily = it }
        }
    }

    val unlockLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) unlocked = true
    }

    // Prompt biometric / PIN unlock if enabled
    LaunchedEffect(appLockEnabled, unlocked) {
        if (appLockEnabled && !unlocked) {
            val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            @Suppress("DEPRECATION")
            val intent = km?.createConfirmDeviceCredentialIntent("Unlock EasyWRT", "Verify your identity to access your router")
            if (intent != null) unlockLauncher.launch(intent) else unlocked = true
        }
    }

    LaunchedEffect(Unit) {
        if (config.password.isNotBlank() && client == null) {
            isConnecting = true
            isAutoConnecting = true
            val u = UbusClient(config)
            val res = u.login()
            isConnecting = false
            isAutoConnecting = false
            res.onSuccess { client = u }
                .onFailure { loginError = it.message }
        } else {
            isAutoConnecting = false
        }
    }

    EasyWRTTheme(mode = themeMode, fontFamily = fontFamily) {
        val c = LocalEasyWRTColors.current
        Surface(modifier = Modifier.fillMaxSize(), color = c.bg) {
            if (appLockEnabled && !unlocked) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(UnifiIcons.Shield, contentDescription = null, tint = c.blue, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("EasyWRT Locked", color = c.text1, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                            @Suppress("DEPRECATION")
                            val intent = km?.createConfirmDeviceCredentialIntent("Unlock EasyWRT", "Verify your identity to access your router")
                            if (intent != null) unlockLauncher.launch(intent) else unlocked = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.blue)
                    ) { Text("Unlock") }
                }
                return@Surface
            }
            val activeClient = client
            if (activeClient == null) {
                if (isAutoConnecting) {
                    ConnectingScreen(
                        routerLabel = config.profileName.ifBlank { config.host },
                        isRemote = false
                    )
                } else if (showOnboarding) {
                    OnboardingScreen(
                        onFinish = {
                            store.setOnboardingSeen(true)
                            showOnboarding = false
                        }
                    )
                } else {
                    LoginScreen(
                        initial = config,
                        savedProfiles = profiles,
                        isConnecting = isConnecting,
                        error = loginError,
                        onShowIntro = { showOnboarding = true },
                        onToggleTheme = {
                            val next = when (themeMode) {
                                ThemeMode.LIGHT -> ThemeMode.DARK
                                ThemeMode.DARK -> ThemeMode.AMOLED
                                ThemeMode.AMOLED -> ThemeMode.LIGHT
                                ThemeMode.SYSTEM -> ThemeMode.DARK
                            }
                            themeMode = next
                            store.saveThemeMode(next)
                        },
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
                                    profiles = store.loadProfiles()
                                    client = u
                                }.onFailure {
                                    loginError = it.message ?: "Connection failed"
                                }
                            }
                        }
                    )
                }
            } else {
                MainShell(
                    config = config,
                    profiles = profiles,
                    onSwitchProfile = { nextCfg ->
                        scope.launch {
                            val u = UbusClient(nextCfg)
                            u.login().onSuccess {
                                config = nextCfg
                                store.saveConfig(nextCfg)
                                client = u
                            }
                        }
                    },
                    onAddProfile = {
                        client = null
                        loginError = null
                    },
                    client = activeClient,
                    themeMode = themeMode,
                    onThemeMode = {
                        themeMode = it
                        store.saveThemeMode(it)
                    },
                    fontName = fontName,
                    fontLoading = fontLoading,
                    fontError = fontError,
                    onSelectFont = selectFont,
                    appLockEnabled = appLockEnabled,
                    onAppLockChange = {
                        appLockEnabled = it
                        store.setAppLockEnabled(it)
                    },
                    alertsEnabled = alertsEnabled,
                    onAlertsChange = {
                        alertsEnabled = it
                        store.setAlertsEnabled(it)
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
    profiles: List<RouterConfig>,
    onSwitchProfile: (RouterConfig) -> Unit,
    onAddProfile: () -> Unit,
    client: UbusClient,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    fontName: String,
    fontLoading: Boolean,
    fontError: String?,
    onSelectFont: (String) -> Unit,
    appLockEnabled: Boolean,
    onAppLockChange: (Boolean) -> Unit,
    alertsEnabled: Boolean,
    onAlertsChange: (Boolean) -> Unit,
    onLogout: () -> Unit
) {
    val c = LocalEasyWRTColors.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(NavTab.Dashboard) }
    var showAirView by remember { mutableStateOf(false) }
    var showProfiles by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var activeTool by remember { mutableStateOf<NativeTool?>(null) }
    var settingsTab by remember { mutableIntStateOf(0) } // 0 = Admin Settings, 1 = Advanced (LuCI)
    val adminListState = rememberLazyListState()
    val luciListState = rememberLazyListState()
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
            runCatching {
                val next = client.fetchSnapshot()
                snap = next
                EasyWrtWidgetProvider.pushSnapshot(ctx, next, isRemote = client.isRemote)
                AlertNotifier.evaluate(ctx, next, alertsEnabled)
            }
            delay(4000)
        }
    }

    val manualRefresh: () -> Unit = {
        scope.launch {
            isRefreshing = true
            runCatching {
                val next = client.fetchSnapshot()
                snap = next
                EasyWrtWidgetProvider.pushSnapshot(ctx, next, isRemote = client.isRemote)
            }
            isRefreshing = false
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .shadow(
                            elevation = 10.dp,
                            shape = RoundedCornerShape(28.dp),
                            ambientColor = c.text1.copy(alpha = 0.07f),
                            spotColor = c.text1.copy(alpha = 0.12f)
                        ),
                    shape = RoundedCornerShape(28.dp),
                    color = c.surface.copy(alpha = 0.78f),
                    border = BorderStroke(0.8.dp, c.border.copy(alpha = 0.85f)),
                    tonalElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (showAirView || activeTool != null) {
                                TextButton(
                                    onClick = { showAirView = false; activeTool = null },
                                    contentPadding = PaddingValues(horizontal = 6.dp)
                                ) {
                                    Text("‹ Back", color = c.blue, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                                Text(
                                    text = if (showAirView) "AirView" else activeTool?.title.orEmpty(),
                                    color = c.text1,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Box {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.clickable { showProfiles = true }.padding(start = 4.dp)
                                    ) {
                                        Icon(UnifiIcons.Router, contentDescription = null, tint = c.blue, modifier = Modifier.size(21.dp))
                                        Text(
                                            text = snap.board.hostname.ifBlank { config.profileName.ifBlank { "EasyWRT" } } + " ▾",
                                            color = c.text1,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (client.isRemote) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = c.blue.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    "TS",
                                                    color = c.blue,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    DropdownMenu(expanded = showProfiles, onDismissRequest = { showProfiles = false }) {
                                        profiles.forEach { p ->
                                            DropdownMenuItem(
                                                text = { Text("${p.profileName} (${p.host})") },
                                                onClick = { showProfiles = false; onSwitchProfile(p) }
                                            )
                                        }
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = { Text("+ Add router…", color = c.blue) },
                                            onClick = { showProfiles = false; onAddProfile() }
                                        )
                                    }
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { scope.launch { snap = client.fetchSnapshot() } }) {
                                Icon(UnifiIcons.Refresh, contentDescription = "Refresh", tint = c.text2, modifier = Modifier.size(19.dp))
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
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(onClick = onLogout) {
                                Icon(UnifiIcons.Logout, contentDescription = "Log out", tint = c.text2, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            val activeIdx = if (!showAirView && activeTool == null) tab.ordinal else -1
            val tabs = NavTab.entries
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .shadow(elevation = 12.dp, shape = RoundedCornerShape(32.dp), ambientColor = c.text1.copy(alpha = 0.08f), spotColor = c.text1.copy(alpha = 0.14f)),
                    shape = RoundedCornerShape(32.dp),
                    color = c.surface.copy(alpha = 0.78f),
                    border = BorderStroke(0.8.dp, c.border.copy(alpha = 0.85f)),
                    tonalElevation = 0.dp
                ) {
                    val haptics = LocalHapticFeedback.current
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .pointerInput(tabs.size) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    fun pick(x: Float): Int = ((x / w) * tabs.size).toInt().coerceIn(0, tabs.lastIndex)
                                    var lastIdx = pick(down.position.x)
                                    down.consume()
                                    if (showAirView || activeTool != null || tab.ordinal != lastIdx) {
                                        showAirView = false
                                        activeTool = null
                                        tab = tabs[lastIdx]
                                    }
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        val idx = pick(change.position.x)
                                        if (idx != lastIdx) {
                                            lastIdx = idx
                                            showAirView = false
                                            activeTool = null
                                            tab = tabs[idx]
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        change.consume()
                                    }
                                }
                            }
                    ) {
                        val itemWidth = maxWidth / tabs.size
                        if (activeIdx >= 0) {
                            val pillX by animateDpAsState(
                                targetValue = itemWidth * activeIdx,
                                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                                label = "navPillX"
                            )
                            Box(
                                modifier = Modifier
                                    .offset(x = pillX)
                                    .width(itemWidth)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(c.blue.copy(alpha = 0.13f))
                            )
                        }
                        Row(modifier = Modifier.fillMaxSize()) {
                            tabs.forEachIndexed { idx, t ->
                                val selected = idx == activeIdx
                                val tint by animateColorAsState(
                                    targetValue = if (selected) c.blue else c.text3,
                                    animationSpec = tween(200),
                                    label = "navTint"
                                )
                                val iconScale by animateFloatAsState(
                                    targetValue = if (selected) 1.12f else 1f,
                                    animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
                                    label = "navScale"
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(26.dp)),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        t.icon,
                                        contentDescription = t.label,
                                        tint = tint,
                                        modifier = Modifier.size(21.dp).scale(iconScale)
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        t.label,
                                        color = tint,
                                        fontSize = 10.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        val routeKey = when {
            showAirView -> "airview"
            activeTool != null -> "tool:${activeTool!!.name}"
            else -> "tab:${tab.ordinal}"
        }
        CompositionLocalProvider(LocalBarPadding provides innerPadding) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (snap.updatedAtMs == 0L) {
                ConnectingScreen(
                    routerLabel = config.profileName.ifBlank { client.activeHost },
                    isRemote = client.isRemote
                )
            } else {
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
                        },
                        onApplyChannel = { radio, ch ->
                            scope.launch {
                                client.applyWifiChannel(radio, ch)
                                manualRefresh()
                            }
                        }
                    )
                    state == "tool:DATA_MAP" -> DataMapScreen(
                        client = client,
                        ispName = snap.wan.ispName.ifBlank { "ISP" }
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
                            isRefreshing = isRefreshing,
                            onRefresh = manualRefresh,
                            onOpenAirView = { showAirView = true },
                            onOpenTool = { activeTool = it }
                        )
                        NavTab.Topology -> TopologyScreen(snap = snap)
                        NavTab.Clients -> ClientsScreen(
                            clients = snap.clients,
                            isRefreshing = isRefreshing,
                            onRefresh = manualRefresh,
                            onAssignFixedIp = { cl ->
                                scope.launch {
                                    client.addStaticLease(cl.name, cl.mac, cl.ip)
                                    manualRefresh()
                                }
                            },
                            onDisconnectWifi = { cl ->
                                scope.launch {
                                    val ifnames = snap.wifiIfaces.filter { it.up }.map { it.ifname }
                                    client.disconnectWifiClient(cl.mac, ifnames)
                                    manualRefresh()
                                }
                            },
                            onWakeClient = { cl ->
                                scope.launch { client.wakeOnLan(cl.mac) }
                            },
                            onBlockClient = { cl ->
                                scope.launch { client.blockClientMac(cl.name, cl.mac) }
                            }
                        )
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
                            adminListState = adminListState,
                            luciListState = luciListState,
                            themeMode = themeMode,
                            onThemeMode = onThemeMode,
                            fontName = fontName,
                            fontLoading = fontLoading,
                            fontError = fontError,
                            onSelectFont = onSelectFont,
                            onToggleWifi = { section, enabled ->
                                scope.launch {
                                    client.setWifiEnabled(section, enabled)
                                    snap = client.fetchSnapshot()
                                }
                            },
                            onOpenAirView = { showAirView = true },
                            onOpenTool = { activeTool = it },
                            appLockEnabled = appLockEnabled,
                            onAppLockChange = onAppLockChange,
                            alertsEnabled = alertsEnabled,
                            onAlertsChange = onAlertsChange,
                            onReboot = { scope.launch { client.reboot() } },
                            onLogout = onLogout
                        )
                    }
                }
            }
            }
        }
        }
    }
}
