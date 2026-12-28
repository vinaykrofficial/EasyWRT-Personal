package com.easywrt.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.ui.theme.LocalEasyWRTColors
import com.easywrt.app.widget.WidgetRenderData
import com.easywrt.app.widget.WidgetRenderer
import com.easywrt.app.widget.WidgetStyle
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val c = LocalEasyWRTColors.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 4 })

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        // Top row: quiet Skip button
        Row(
            modifier = Modifier.fillMaxWidth().height(40.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (pagerState.currentPage < 3) {
                Text(
                    text = "Skip",
                    color = c.text2,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onFinish() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        // Swipeable intro pages
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { page ->
            when (page) {
                0 -> IntroPageDashboard()
                1 -> IntroPageTools()
                2 -> IntroPageDataMap()
                else -> IntroPageWidget()
            }
        }

        // Bottom dots + primary button
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) { idx ->
                    val active = pagerState.currentPage == idx
                    val width by animateDpAsState(
                        targetValue = if (active) 24.dp else 7.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "dotWidth"
                    )
                    val color by animateColorAsState(
                        targetValue = if (active) c.blue else c.border,
                        label = "dotColor"
                    )
                    Box(
                        modifier = Modifier
                            .height(7.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            val isLast = pagerState.currentPage == 3
            Button(
                onClick = {
                    if (isLast) {
                        onFinish()
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text(
                    text = if (isLast) "Connect to Router" else "Next",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun IntroPageDashboard() {
    val c = LocalEasyWRTColors.current
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(c.blue.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = UnifiIcons.Router,
                contentDescription = null,
                tint = c.blue,
                modifier = Modifier.size(38.dp)
            )
        }
        Spacer(Modifier.height(26.dp))
        Text(
            text = "Your router, in one view",
            color = c.text1,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Track live download and upload speeds, Ethernet ports, WiFi signal strength, and every connected device from your phone.",
            color = c.text2,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Spacer(Modifier.height(28.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                IntroStatRow("Throughput", "Live WAN & WiFi graphs", UnifiIcons.Traffic, c.blue)
                HorizontalDivider(color = c.border, modifier = Modifier.padding(vertical = 10.dp))
                IntroStatRow("Ports", "Link speed, totals & live rate", UnifiIcons.Port, c.green)
                HorizontalDivider(color = c.border, modifier = Modifier.padding(vertical = 10.dp))
                IntroStatRow("Clients", "Signal, IP, Wake-on-LAN & block", UnifiIcons.Clients, c.blue)
            }
        }
    }
}

@Composable
private fun IntroPageTools() {
    val c = LocalEasyWRTColors.current
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(c.blue.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = UnifiIcons.Shield,
                contentDescription = null,
                tint = c.blue,
                modifier = Modifier.size(38.dp)
            )
        }
        Spacer(Modifier.height(26.dp))
        Text(
            text = "Control without the browser",
            color = c.text1,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Edit WiFi, firewall, DHCP, SQM, packages, and Adblock settings directly in the app — no router login page needed.",
            color = c.text2,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Spacer(Modifier.height(28.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                IntroStatRow("Adblock", "Pause, resume, stats & blocklists", UnifiIcons.Shield, c.blue)
                HorizontalDivider(color = c.border, modifier = Modifier.padding(vertical = 10.dp))
                IntroStatRow("AirView", "Scan nearby channels & switch", UnifiIcons.Wifi, c.green)
                HorizontalDivider(color = c.border, modifier = Modifier.padding(vertical = 10.dp))
                IntroStatRow("Admin & LuCI", "Interfaces, VPN, packages & logs", UnifiIcons.Settings, c.blue)
            }
        }
    }
}

@Composable
private fun IntroPageDataMap() {
    val c = LocalEasyWRTColors.current
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(c.blue.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = UnifiIcons.Globe,
                contentDescription = null,
                tint = c.blue,
                modifier = Modifier.size(38.dp)
            )
        }
        Spacer(Modifier.height(26.dp))
        Text(
            text = "See where your data goes",
            color = c.text1,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Spin an interactive 3D globe to inspect which countries, carriers, and services handle your network traffic.",
            color = c.text2,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Spacer(Modifier.height(28.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                IntroStatRow("Interactive globe", "Rotate to view countries & arcs", UnifiIcons.Globe, c.blue)
                HorizontalDivider(color = c.border, modifier = Modifier.padding(vertical = 10.dp))
                IntroStatRow("Top Apps", "Recognized services with logos", UnifiIcons.Dashboard, c.green)
                HorizontalDivider(color = c.border, modifier = Modifier.padding(vertical = 10.dp))
                IntroStatRow("Custom fonts", "System or any Google Font", UnifiIcons.Sun, c.blue)
            }
        }
    }
}

@Composable
private fun IntroPageWidget() {
    val c = LocalEasyWRTColors.current
    val context = LocalContext.current
    val previewBmp = remember(c.isDark) {
        WidgetRenderer.render(
            context,
            WidgetRenderData(
                host = "Home-Router",
                uptime = "4d 6h",
                ping = "4.2 ms",
                updated = "Live",
                down = "24.8 Mbps",
                up = "6.1 Mbps",
                downActive = true,
                upActive = true,
                flashPhase = true,
                abInstalled = true,
                abActive = true,
                abPct = 63,
                abLabel = "63% blocked",
                abDetail = "46,937 / 73,596 queries · 719K rules",
                dataSplit = "↓ 18.9 GB · ↑ 6.8 GB",
                dataTotal = "25.7 GB",
                clients = "12 online",
                clientsSub = "8 WiFi · 4 LAN",
                ram = "54%",
                load = "L 0.24",
                wanIp = "10.17.155.125",
                isp = "PPPOE"
            ),
            WidgetStyle(
                theme = if (c.isDark) "dark" else "light",
                transparency = 0
            )
        )
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Live home screen widget",
            color = c.text1,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Pin the widget to watch real-time speeds, Adblock stats, and total data right from your home screen.",
            color = c.text2,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Spacer(Modifier.height(20.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, c.border, RoundedCornerShape(24.dp))
        ) {
            Image(
                bitmap = previewBmp.asImageBitmap(),
                contentDescription = "EasyWRT home screen widget preview",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(18.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "Auto-refreshes while screen is on with subtle green and red activity flashes.",
                    color = c.text2,
                    fontSize = 12.sp
                )
                Text(
                    "Long-press the widget to change Light/Dark theme, transparency, and font.",
                    color = c.text2,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun IntroStatRow(title: String, subtitle: String, icon: ImageVector, tint: Color) {
    val c = LocalEasyWRTColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = c.text1, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = c.text2, fontSize = 12.sp)
        }
    }
}
