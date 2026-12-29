package com.easywrt.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.ClientInfo
import com.easywrt.app.data.DashboardSnapshot
import com.easywrt.app.data.UsbDeviceInfo
import com.easywrt.app.data.fmtBytes
import com.easywrt.app.data.fmtRate
import com.easywrt.app.ui.theme.LocalEasyWRTColors
import kotlin.math.log10
import kotlin.math.max

private data class FlowSpec(val strokeWidth: Float, val color: Color, val speedFactor: Float)

private fun flowSpecFor(bps: Double, blue: Color, green: Color, amber: Color): FlowSpec? {
    if (bps <= 0.0) return null
    val norm = ((log10(max(bps, 1000.0)) - 3.0) / 5.0).toFloat().coerceIn(0f, 1f)
    val width = 2.4f + norm * 4.2f
    val color = when {
        bps >= 20_000_000.0 -> amber
        bps >= 1_000_000.0 -> green
        else -> blue
    }
    val speed = 0.6f + norm * 2.8f
    return FlowSpec(width, color, speed)
}

@Composable
fun TopologyScreen(snap: DashboardSnapshot) {
    val c = LocalEasyWRTColors.current
    var scale by remember { mutableFloatStateOf(0.92f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val inf = rememberInfiniteTransition(label = "topoFlow")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 36f,
        animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart),
        label = "dashPhase"
    )

    val onlineClients = remember(snap.clients) { snap.clients.filter { it.online } }
    val wiredClients = remember(onlineClients) { onlineClients.filter { !it.wireless } }
    val wifi24 = remember(onlineClients) { onlineClients.filter { it.wireless && it.via.contains("2.4") } }
    val wifi5 = remember(onlineClients) { onlineClients.filter { it.wireless && (it.via.contains("5 ") || it.via.contains("5G")) } }
    val wifiOther = remember(onlineClients) { onlineClients.filter { it.wireless && it !in wifi24 && it !in wifi5 } }
    val totalRate = remember(onlineClients) { onlineClients.sumOf { it.totalBps } }

    val groups = buildList {
        if (wiredClients.isNotEmpty()) add("Wired" to wiredClients)
        if (wifi24.isNotEmpty()) add("2.4 GHz" to wifi24)
        if (wifi5.isNotEmpty()) add("5 GHz" to wifi5)
        if (wifiOther.isNotEmpty()) add("WiFi" to wifiOther)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(0.45f, 2.2f)
                    offset += pan
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(rememberScrollState())
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 56.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier.graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Internet
                TopoNode(
                    title = snap.wan.ispName.ifBlank { "Internet" },
                    subtitle = snap.wan.ipv4.ifBlank { "WAN" },
                    rateText = if (totalRate > 0) fmtRate(totalRate) else "",
                    accent = if (snap.wan.up) c.green else c.red
                )
                FlowStem(totalRate, phase, 42, c.border, c.blue, c.green, c.amber)

                // Router
                TopoNode(
                    title = snap.board.hostname,
                    subtitle = snap.board.model.ifBlank { "EasyWRT" },
                    rateText = "${onlineClients.size} online",
                    accent = c.blue
                )

                if (groups.isNotEmpty() || snap.usbDevices.isNotEmpty()) {
                    FlowStem(totalRate, phase, 26, c.border, c.blue, c.green, c.amber)
                    // Horizontal branch columns (UniFi style)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        groups.forEach { (label, list) ->
                            val branchRate = list.sumOf { it.totalBps }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                TopoNode(
                                    title = label,
                                    subtitle = "${list.size} devices",
                                    rateText = if (branchRate > 0) fmtRate(branchRate) else "",
                                    accent = if (label == "Wired") c.blue else c.green,
                                    compact = true
                                )
                                FlowStem(branchRate, phase, 22, c.border, c.blue, c.green, c.amber)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    list.forEach { client ->
                                        TopoClientCard(client, phase, c.border, c.blue, c.green, c.amber)
                                    }
                                }
                            }
                        }
                        if (snap.usbDevices.isNotEmpty()) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                TopoNode(
                                    title = "USB",
                                    subtitle = "${snap.usbDevices.size} attached",
                                    rateText = "",
                                    accent = c.amber,
                                    compact = true
                                )
                                FlowStem(0.0, phase, 22, c.border, c.blue, c.green, c.amber)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    snap.usbDevices.forEach { usb ->
                                        TopoUsbCard(usb)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top legend pill
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .background(c.surface.copy(alpha = 0.94f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusDot(c.blue, 6); Text("<1M", color = c.text2, fontSize = 11.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusDot(c.green, 6); Text("1–20M", color = c.text2, fontSize = 11.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusDot(c.amber, 6); Text(">20M", color = c.text2, fontSize = 11.sp)
            }
        }

        // Reset view button
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .clickable { scale = 0.92f; offset = Offset.Zero },
            shape = RoundedCornerShape(10.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Text(
                text = "Reset",
                color = c.blue,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun FlowStem(
    bps: Double,
    phase: Float,
    heightDp: Int,
    baseColor: Color,
    blue: Color, green: Color, amber: Color
) {
    val spec = flowSpecFor(bps, blue, green, amber)
    Canvas(modifier = Modifier.width(14.dp).height(heightDp.dp)) {
        val cx = size.width / 2f
        drawLine(baseColor, Offset(cx, 0f), Offset(cx, size.height), 2.dp.toPx())
        if (spec != null) {
            drawLine(
                color = spec.color,
                start = Offset(cx, 0f),
                end = Offset(cx, size.height),
                strokeWidth = spec.strokeWidth.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), -phase * spec.speedFactor)
            )
        }
    }
}

@Composable
private fun TopoClientCard(
    client: ClientInfo,
    phase: Float,
    baseColor: Color,
    blue: Color, green: Color, amber: Color
) {
    val c = LocalEasyWRTColors.current
    val spec = flowSpecFor(client.totalBps, blue, green, amber)
    Surface(
        modifier = Modifier.width(148.dp),
        shape = RoundedCornerShape(10.dp),
        color = c.surface,
        border = BorderStroke(1.dp, spec?.color?.copy(alpha = 0.55f) ?: c.border)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(modifier = Modifier.fillMaxWidth().height(5.dp)) {
                val cy = size.height / 2f
                drawLine(baseColor, Offset(0f, cy), Offset(size.width, cy), 1.5.dp.toPx())
                if (spec != null) {
                    drawLine(
                        color = spec.color,
                        start = Offset(0f, cy),
                        end = Offset(size.width, cy),
                        strokeWidth = spec.strokeWidth.coerceAtMost(4.5f).dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), -phase * spec.speedFactor)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(client.name, color = c.text1, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            if (client.vendor.isNotBlank()) {
                Text(client.vendor, color = c.text3, fontSize = 9.sp, maxLines = 1)
            }
            if (client.totalBps > 0) {
                Text(
                    "↓${fmtRate(client.downBps)} ↑${fmtRate(client.upBps)}",
                    color = spec?.color ?: c.text2,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            } else {
                Text(client.ip.ifBlank { client.mac }, color = c.text3, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun TopoNode(
    title: String,
    subtitle: String,
    rateText: String,
    accent: Color,
    compact: Boolean = false
) {
    val c = LocalEasyWRTColors.current
    Surface(
        modifier = Modifier.width(if (compact) 136.dp else 164.dp),
        shape = RoundedCornerShape(12.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.border)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            StatusDot(accent, 9)
            Spacer(Modifier.height(4.dp))
            Text(title, color = c.text1, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, color = c.text2, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (rateText.isNotBlank()) Text(rateText, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
private fun TopoUsbCard(usb: UsbDeviceInfo) {
    val c = LocalEasyWRTColors.current
    Surface(
        modifier = Modifier.width(174.dp),
        shape = RoundedCornerShape(10.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.amber.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = usb.className,
                    color = c.amber,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (usb.speedMbps > 0.0) {
                    val sp = if (usb.speedMbps >= 1000.0) "${(usb.speedMbps / 1000.0).toInt()} Gbps" else "${usb.speedMbps.toInt()} Mbps"
                    Text(
                        text = sp,
                        color = c.blue,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = usb.name,
                color = c.text1,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (usb.sizeBytes > 0L) {
                Spacer(Modifier.height(5.dp))
                val frac = (usb.usedPct / 100f).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(c.surfaceAlt, RoundedCornerShape(2.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (usb.usedBytes > 0L) frac.coerceAtLeast(0.03f) else 0f)
                            .height(4.dp)
                            .background(if (usb.usedPct >= 85) c.red else c.blue, RoundedCornerShape(2.dp))
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (usb.usedBytes > 0L) "${fmtBytes(usb.usedBytes)} / ${fmtBytes(usb.sizeBytes)} (${usb.usedPct}%)"
                    else "Capacity: ${fmtBytes(usb.sizeBytes)}",
                    color = c.text2,
                    fontSize = 9.sp
                )
                if (usb.freeBytes > 0L) {
                    Text("Free: ${fmtBytes(usb.freeBytes)}", color = c.green, fontSize = 9.sp)
                }
            }
            if (usb.mounts.isNotEmpty()) {
                val m = usb.mounts.first()
                Text(
                    text = "${m.mountpoint} (${m.fstype})",
                    color = c.text3,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (usb.readBytes > 0L || usb.writtenBytes > 0L) {
                Text(
                    text = "R ${fmtBytes(usb.readBytes)} · W ${fmtBytes(usb.writtenBytes)}",
                    color = c.text3,
                    fontSize = 9.sp
                )
            }
            val meta = listOfNotNull(
                usb.block.takeIf { it.isNotBlank() }?.let { "/dev/$it" },
                usb.maxPower.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(meta, color = c.text3, fontSize = 9.sp)
            }
        }
    }
}
