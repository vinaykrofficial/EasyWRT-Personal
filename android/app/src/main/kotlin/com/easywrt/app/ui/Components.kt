package com.easywrt.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.ThroughputPoint
import com.easywrt.app.data.fmtRate
import com.easywrt.app.ui.theme.LocalEasyWRTColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SectionCard(
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalEasyWRTColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.border)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (title != null || trailing != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (title != null) {
                        Text(
                            text = title,
                            color = c.text1,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else Spacer(Modifier.width(1.dp))
                    trailing?.invoke()
                }
            }
            content()
        }
    }
}

@Composable
fun StatusDot(color: Color, sizeDp: Int = 8) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun KvRow(label: String, value: String, valueColor: Color? = null, showDivider: Boolean = true) {
    val c = LocalEasyWRTColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = c.text2, fontSize = 13.sp)
        Text(
            text = value,
            color = valueColor ?: c.text1,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
    if (showDivider) HorizontalDivider(color = c.border, thickness = 0.75.dp)
}

@Composable
fun ProgressMetric(label: String, valueText: String, fraction: Float, barColor: Color) {
    val c = LocalEasyWRTColors.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, color = c.text2, fontSize = 12.sp)
            Text(text = valueText, color = c.text1, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(c.surfaceAlt)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
fun SegmentedBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEasyWRTColors.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.surfaceAlt)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) c.surface else Color.Transparent)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(idx)
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) c.blue else c.text2,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Flux-inspired smooth quadratic Bezier throughput chart with gradient area fills
 * and endpoint dots.
 */
@Composable
fun ThroughputChart(
    points: List<ThroughputPoint>,
    modifier: Modifier = Modifier,
    emptyText: String = "Collecting samples…"
) {
    val c = LocalEasyWRTColors.current
    val downColor = c.download
    val upColor = c.upload
    val gridColor = c.border

    val maxBps = remember(points) {
        (points.maxOfOrNull { maxOf(it.downBps, it.upBps) } ?: 0.0).coerceAtLeast(1000.0) * 1.15
    }
    val downValues = remember(points) { points.map { it.downBps } }
    val upValues = remember(points) { points.map { it.upBps } }
    val linePath = remember { Path() }
    val fillPath = remember { Path() }
    var scrubIdx by remember { mutableStateOf<Int?>(null) }
    val displayPoint = scrubIdx?.let { points.getOrNull(it) } ?: points.lastOrNull()
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Column(modifier = modifier.fillMaxWidth()) {
        // Compact legend (switches live to scrubbed point when dragging!)
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    StatusDot(downColor, 7)
                    Text("↓ ${fmtRate(displayPoint?.downBps ?: 0.0)}", color = c.text1, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    StatusDot(upColor, 7)
                    Text("↑ ${fmtRate(displayPoint?.upBps ?: 0.0)}", color = c.text1, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
            Text(
                text = if (scrubIdx != null && displayPoint != null) {
                    timeFmt.format(Date(displayPoint.timeMs))
                } else {
                    "Peak ${fmtRate(maxBps / 1.15)}"
                },
                color = if (scrubIdx != null) c.blue else c.text3,
                fontSize = 11.sp,
                fontWeight = if (scrubIdx != null) FontWeight.SemiBold else FontWeight.Normal
            )
        }

        if (points.size < 2) {
            Box(
                modifier = Modifier.fillMaxWidth().height(160.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(emptyText, color = c.text3, fontSize = 12.sp)
            }
            return
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .pointerInput(points.size) {
                    detectTapGestures(
                        onPress = { offset ->
                            val idx = ((offset.x / size.width) * (points.size - 1)).toInt().coerceIn(0, points.lastIndex)
                            scrubIdx = idx
                            tryAwaitRelease()
                            scrubIdx = null
                        }
                    )
                }
                .pointerInput(points.size) {
                    detectHorizontalDragGestures(
                        onDragEnd = { scrubIdx = null },
                        onDragCancel = { scrubIdx = null }
                    ) { change, _ ->
                        val idx = ((change.position.x / size.width) * (points.size - 1)).toInt().coerceIn(0, points.lastIndex)
                        scrubIdx = idx
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val padTop = 6f
            val padBot = 6f
            val usableH = h - padTop - padBot

            // Horizontal guide lines
            for (i in 0..3) {
                val y = padTop + usableH * (i / 3f)
                drawLine(color = gridColor, start = Offset(0f, y), end = Offset(w, y), strokeWidth = 1f)
            }

            fun drawSeries(values: List<Double>, color: Color) {
                val n = values.size
                if (n < 2) return
                val pts = values.mapIndexed { idx, v ->
                    val x = w * idx / (n - 1).toFloat()
                    val y = padTop + usableH * (1f - (v / maxBps).toFloat().coerceIn(0f, 1f))
                    Offset(x, y)
                }
                linePath.reset()
                linePath.moveTo(pts.first().x, pts.first().y)
                for (i in 1 until pts.size) {
                    val prev = pts[i - 1]
                    val cur = pts[i]
                    val midX = (prev.x + cur.x) / 2f
                    linePath.quadraticTo(prev.x, prev.y, midX, (prev.y + cur.y) / 2f)
                }
                linePath.lineTo(pts.last().x, pts.last().y)

                fillPath.reset()
                fillPath.addPath(linePath)
                fillPath.lineTo(pts.last().x, h - padBot)
                fillPath.lineTo(pts.first().x, h - padBot)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0.02f)),
                        startY = padTop,
                        endY = h
                    )
                )
                drawPath(
                    path = linePath,
                    color = color,
                    style = Stroke(width = 2.5f.dp.toPx(), cap = StrokeCap.Round)
                )
                val dotIdx = scrubIdx?.coerceIn(0, pts.lastIndex) ?: pts.lastIndex
                drawCircle(color = color, radius = 4f.dp.toPx(), center = pts[dotIdx])
            }

            drawSeries(downValues, downColor)
            drawSeries(upValues, upColor)

            scrubIdx?.let { idx ->
                val x = w * idx / (points.size - 1).toFloat()
                drawLine(
                    color = gridColor,
                    start = Offset(x, padTop),
                    end = Offset(x, h - padBot),
                    strokeWidth = 1.5f.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
            }
        }
    }
}

@Composable
fun ShimmerCard(heightDp: Int = 96) {
    val c = LocalEasyWRTColors.current
    val inf = rememberInfiniteTransition(label = "shimmer")
    val alpha by inf.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "shimmerAlpha"
    )
    Surface(
        modifier = Modifier.fillMaxWidth().height(heightDp.dp),
        shape = RoundedCornerShape(14.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.border)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(modifier = Modifier.fillMaxWidth(0.45f).height(14.dp).clip(RoundedCornerShape(6.dp)).background(c.surfaceAlt.copy(alpha = alpha)))
            Box(modifier = Modifier.fillMaxWidth(0.85f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.surfaceAlt.copy(alpha = alpha)))
            Box(modifier = Modifier.fillMaxWidth(0.65f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.surfaceAlt.copy(alpha = alpha)))
        }
    }
}
