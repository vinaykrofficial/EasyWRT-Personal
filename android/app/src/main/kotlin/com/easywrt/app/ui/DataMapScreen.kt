package com.easywrt.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.DataMapSnapshot
import com.easywrt.app.data.UbusClient
import com.easywrt.app.ui.theme.LocalBarPadding
import com.easywrt.app.ui.theme.LocalEasyWRTColors
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.*

private const val HOME_CC = "IN"
private const val HOME_NAME = "India"
private const val RAD = PI / 180.0

private fun countryFlag(cc: String): String {
    if (cc.length != 2 || !cc.all { it in 'A'..'Z' }) return "🌐"
    val first = 0x1F1E6 + (cc[0] - 'A')
    val second = 0x1F1E6 + (cc[1] - 'A')
    return String(Character.toChars(first)) + String(Character.toChars(second))
}

private fun countryName(cc: String): String =
    if (cc.length == 2 && cc.all { it in 'A'..'Z' }) Locale("", cc).displayCountry.ifBlank { cc }
    else "Unknown"

private fun fmtPct(p: Double): String = when {
    p >= 10 -> "${p.roundToInt()}%"
    p >= 1 -> "${String.format(Locale.US, "%.1f", p).removeSuffix(".0")}%"
    p > 0 -> "<1%"
    else -> "0%"
}

private data class MapAggregate(
    val countries: Map<String, Double> = emptyMap(),
    val operators: Map<String, Double> = emptyMap(),
    val ispBytes: Double = 0.0,
    val total: Double = 0.0
)

private fun parseAggregate(snap: DataMapSnapshot, rangeIdx: Int): MapAggregate {
    val c = mutableMapOf<String, Double>()
    val o = mutableMapOf<String, Double>()
    var isp = 0.0
    fun take(g: JSONObject?) {
        if (g == null) return
        g.optJSONObject("c")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) { val k = keys.next(); c[k] = (c[k] ?: 0.0) + obj.optDouble(k, 0.0) }
        }
        g.optJSONObject("o")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) { val k = keys.next(); o[k] = (o[k] ?: 0.0) + obj.optDouble(k, 0.0) }
        }
        isp += g.optDouble("ai", 0.0)
    }
    if (rangeIdx == 0) {
        if (snap.nowJson.isNotBlank()) runCatching { take(JSONObject(snap.nowJson)) }
    } else if (snap.daysJson.isNotBlank()) {
        val days = runCatching { JSONObject(snap.daysJson) }.getOrNull()
        val span = when (rangeIdx) { 1 -> 1; 2 -> 7; else -> 30 }
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        repeat(span) {
            val key = fmt.format(cal.time)
            take(days?.optJSONObject(key)?.optJSONObject("geo"))
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
    }
    return MapAggregate(c, o, isp, c.values.sum())
}

@Composable
fun InteractiveDataGlobe(
    countries: List<Pair<String, Double>>,
    total: Double,
    lam: Float,
    phi: Float,
    onRotate: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEasyWRTColors.current
    val dots = remember { WorldMapData.landDots }
    val homeLL = remember { WorldMapData.countryCoords[HOME_CC] ?: (79.6f to 22.9f) }
    val currentLam by rememberUpdatedState(lam)
    val currentPhi by rememberUpdatedState(phi)
    val currentOnRotate by rememberUpdatedState(onRotate)

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            detectDragGestures { change, drag ->
                change.consume()
                val r = minOf(size.width, size.height) / 2f
                val k = if (r > 0f) (180f / (PI.toFloat() * r)) else 0.5f
                val nextLam = currentLam - drag.x * k
                val nextPhi = (currentPhi + drag.y * k).coerceIn(-60f, 70f)
                currentOnRotate(nextLam, nextPhi)
            }
        }
    ) {
        val R = minOf(size.width, size.height) * 0.45f
        val cx = size.width / 2f
        val cy = size.height / 2f
        val sea1 = if (c.isDark) Color(0xFF202631) else Color(0xFFF4F7FB)
        val sea2 = if (c.isDark) Color(0xFF161B23) else Color(0xFFE6ECF4)
        val land = if (c.isDark) Color(0xFF5B6678) else Color(0xFFB7C2D0)

        drawCircle(
            brush = Brush.radialGradient(listOf(sea1, sea2), center = Offset(cx - R * 0.35f, cy - R * 0.4f), radius = R * 1.4f),
            radius = R,
            center = Offset(cx, cy)
        )
        drawCircle(color = c.border, radius = R, center = Offset(cx, cy), style = Stroke(1.2f))

        val l0 = lam * RAD
        val f0 = phi * RAD
        val sf = sin(f0)
        val cf = cos(f0)
        val ds = (R * WorldMapData.STEP * RAD * 0.32).toFloat()

        for (d in dots) {
            val l = d.lonRad - l0
            val cl = cos(l)
            val z = sf * d.sinLat + cf * d.cosLat * cl
            if (z <= 0.0) continue
            val x = d.cosLat * sin(l)
            val y = cf * d.sinLat - sf * d.cosLat * cl
            drawCircle(
                color = land.copy(alpha = (0.25 + 0.75 * z).toFloat()),
                radius = (ds * (0.55 + 0.45 * z)).toFloat(),
                center = Offset(cx + (R * x).toFloat(), cy - (R * y).toFloat())
            )
        }

        fun proj(lon: Float, lat: Float, h: Float = 1f): Triple<Float, Float, Float> {
            val l = lon * RAD - l0
            val p = lat * RAD
            val cp = cos(p); val sp = sin(p)
            val x = cp * sin(l)
            val y = cf * sp - sf * cp * cos(l)
            val z = sf * sp + cf * cp * cos(l)
            return Triple(cx + (R * h * x).toFloat(), cy - (R * h * y).toFloat(), z.toFloat())
        }

        val hp = proj(homeLL.first, homeLL.second)
        if (hp.third > 0.08f) {
            for ((cc, v) in countries.take(10)) {
                if (cc == HOME_CC) continue
                val ll = WorldMapData.countryCoords[cc] ?: continue
                val tp = proj(ll.first, ll.second)
                if (tp.third <= 0.08f) continue
                val share = if (total > 0) (v / total * 100.0).toFloat() else 0f
                val path = Path().apply {
                    moveTo(hp.first, hp.second)
                    val mx = (hp.first + tp.first) / 2f
                    val my = (hp.second + tp.second) / 2f - R * 0.14f
                    quadraticTo(mx, my, tp.first, tp.second)
                }
                drawPath(
                    path = path,
                    color = c.blue.copy(alpha = (0.35f + minOf(0.6f, share / 25f))),
                    style = Stroke(width = 1.6f + minOf(4f, share / 10f), cap = StrokeCap.Round)
                )
                drawCircle(color = c.blue, radius = 4.2f, center = Offset(tp.first, tp.second))
            }
            drawCircle(color = c.green.copy(alpha = 0.25f), radius = 10f, center = Offset(hp.first, hp.second))
            drawCircle(color = c.green, radius = 5f, center = Offset(hp.first, hp.second))
        }
    }
}

@Composable
fun DataMapScreen(
    client: UbusClient,
    ispName: String
) {
    val c = LocalEasyWRTColors.current
    val scope = rememberCoroutineScope()
    val barPad = LocalBarPadding.current
    var snap by remember { mutableStateOf(DataMapSnapshot()) }
    var loading by remember { mutableStateOf(true) }
    var rangeIdx by remember { mutableIntStateOf(1) } // 0=Now, 1=Today, 2=7d, 3=30d
    val lamAnim = remember { Animatable(78f) }
    val phiAnim = remember { Animatable(18f) }

    fun load() {
        scope.launch {
            loading = true
            snap = client.fetchDataMap()
            loading = false
        }
    }
    LaunchedEffect(Unit) { load() }

    val agg = remember(snap, rangeIdx) { parseAggregate(snap, rangeIdx) }
    val realCountries = remember(agg) {
        agg.countries.entries
            .filter { it.value > 0 && it.key.length == 2 && it.key.all { ch -> ch in 'A'..'Z' } }
            .sortedByDescending { it.value }
            .map { it.key to it.value }
    }
    val homeVal = agg.countries[HOME_CC] ?: 0.0
    val homePct = if (agg.total > 0) homeVal / agg.total * 100.0 else 0.0
    val cMax = realCountries.firstOrNull()?.second ?: 1.0
    val ops = remember(agg) {
        agg.operators.entries
            .filter { it.value > 0 && it.key != "~" }
            .sortedByDescending { it.value }
            .take(8)
            .map { it.key to it.value }
    }
    val oMax = ops.firstOrNull()?.second ?: 1.0

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(
            top = barPad.calculateTopPadding() + 12.dp,
            bottom = barPad.calculateBottomPadding() + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SegmentedBar(
                options = listOf("Now", "Today", "7 days", "30 days"),
                selectedIndex = rangeIdx,
                onSelect = { rangeIdx = it },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            SectionCard(
                title = "Where Your Data Goes",
                trailing = {
                    TextButton(onClick = { load() }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Text(if (loading) "Loading…" else "Refresh", color = c.blue, fontSize = 12.sp)
                    }
                }
            ) {
                InteractiveDataGlobe(
                    countries = realCountries,
                    total = agg.total,
                    lam = lamAnim.value,
                    phi = phiAnim.value,
                    onRotate = { nextLam, nextPhi ->
                        scope.launch {
                            lamAnim.snapTo(nextLam)
                            phiAnim.snapTo(nextPhi)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(250.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text("Drag globe to turn · Tap a country below to focus", color = c.text3, fontSize = 11.sp)
            }
        }
        item {
            SectionCard(title = "Summary") {
                if (agg.total > 0) {
                    Text(fmtPct(homePct), color = c.text1, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Text("of data stays in $HOME_NAME · ${realCountries.size} countries reached", color = c.text2, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    val insideIsp = minOf(agg.ispBytes, homeVal)
                    val restIndia = (homeVal - insideIsp).coerceAtLeast(0.0)
                    val abroad = realCountries.filter { it.first != HOME_CC }.sumOf { it.second }
                    ProgressMetric("Inside ${ispName.ifBlank { "ISP" }}", fmtPct(insideIsp / agg.total * 100.0), (insideIsp / agg.total).toFloat(), c.blue)
                    ProgressMetric("Rest of $HOME_NAME", fmtPct(restIndia / agg.total * 100.0), (restIndia / agg.total).toFloat(), c.green)
                    ProgressMetric("Abroad", fmtPct(abroad / agg.total * 100.0), (abroad / agg.total).toFloat(), c.amber)
                } else {
                    Text(
                        if (snap.source == "conntrack") "LOOKOUT-JIDU GeoIP archive not found yet — showing live conntrack endpoints below."
                        else "No traffic measured for this period yet.",
                        color = c.text2,
                        fontSize = 12.sp
                    )
                }
            }
        }
        if (realCountries.isNotEmpty()) {
            item {
                SectionCard(title = "Countries") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        realCountries.take(10).forEach { (cc, v) ->
                            val ll = WorldMapData.countryCoords[cc]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = ll != null) {
                                        ll?.let { (lon, lat) ->
                                            scope.launch {
                                                launch { lamAnim.animateTo(lon, tween(600)) }
                                                launch { phiAnim.animateTo(lat.coerceIn(-35f, 45f) * 0.7f, tween(600)) }
                                            }
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("${countryFlag(cc)} ${countryName(cc)}", color = c.text1, fontSize = 12.sp, modifier = Modifier.weight(1.2f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Box(modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(99.dp)).background(c.border)) {
                                    Box(modifier = Modifier.fillMaxHeight().fillMaxWidth((v / cMax).toFloat().coerceIn(0f, 1f)).background(c.blue))
                                }
                                Text(fmtPct(if (agg.total > 0) v / agg.total * 100.0 else 0.0), color = c.text2, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
        if (ops.isNotEmpty()) {
            item {
                SectionCard(title = "Who runs the servers") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ops.forEach { (name, v) ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(name, color = c.text1, fontSize = 12.sp, modifier = Modifier.weight(1.2f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Box(modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(99.dp)).background(c.border)) {
                                    Box(modifier = Modifier.fillMaxHeight().fillMaxWidth((v / oMax).toFloat().coerceIn(0f, 1f)).background(c.blue))
                                }
                                Text(fmtPct(if (agg.total > 0) v / agg.total * 100.0 else 0.0), color = c.text2, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
        if (snap.placements.isNotEmpty()) {
            item {
                SectionCard(title = "Check the placements") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        snap.placements.take(15).forEachIndexed { idx, p ->
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(p.domain, color = c.text1, fontSize = 12.sp, modifier = Modifier.weight(1.4f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${countryFlag(p.countryCode)} ${countryName(p.countryCode)}", color = c.text2, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(p.ms?.let { "${it.roundToInt()} ms" } ?: "—", color = c.text1, fontSize = 11.sp)
                            }
                            if (idx < minOf(snap.placements.lastIndex, 14)) HorizontalDivider(color = c.border, thickness = 0.5.dp)
                        }
                    }
                }
            }
        }
    }
}
