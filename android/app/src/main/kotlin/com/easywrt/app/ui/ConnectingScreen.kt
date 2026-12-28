package com.easywrt.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.ui.theme.LocalEasyWRTColors

/**
 * Animated UniFi-style networking splash displayed while auto-connecting
 * and syncing initial telemetry from the OpenWrt router.
 */
@Composable
fun ConnectingScreen(
    routerLabel: String,
    isRemote: Boolean = false
) {
    val c = LocalEasyWRTColors.current
    val inf = rememberInfiniteTransition(label = "routerSync")

    // Three staggered radar/signal pulse rings expanding from the router emblem
    val pulse1 by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2100, easing = FastOutSlowInEasing)),
        label = "pulse1"
    )
    val pulse2 by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2100, delayMillis = 700, easing = FastOutSlowInEasing)),
        label = "pulse2"
    )
    val pulse3 by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2100, delayMillis = 1400, easing = FastOutSlowInEasing)),
        label = "pulse3"
    )

    // Data packet sweep across the sync rail
    val packetPos by inf.animateFloat(
        initialValue = -0.25f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "packetPos"
    )

    // Step indicator cycling smoothly between Handshake -> Authenticate -> Sync
    val stepPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "stepPhase"
    )
    val activeStep = stepPhase.toInt().coerceIn(0, 2)

    val blue = c.blue
    val green = c.green

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .safeDrawingPadding()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Radar pulse rings + centered UniFi router emblem
        Box(
            modifier = Modifier.size(180.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseR = 36.dp.toPx()
                val maxR = size.minDimension / 2f - 4.dp.toPx()

                listOf(pulse1, pulse2, pulse3).forEachIndexed { idx, p ->
                    val r = baseR + (maxR - baseR) * p
                    val alpha = (1f - p) * 0.42f
                    val col = if (idx == 1) green else blue
                    drawCircle(
                        color = col.copy(alpha = alpha),
                        radius = r,
                        center = center,
                        style = Stroke(width = (1.6f * (1f - p * 0.4f)).dp.toPx())
                    )
                }

                // Orbiting telemetry node dot on middle ring
                val orbitR = baseR + (maxR - baseR) * 0.62f
                val angle = (packetPos * 2f * Math.PI).toDouble()
                val node = Offset(
                    x = center.x + (kotlin.math.cos(angle) * orbitR).toFloat(),
                    y = center.y + (kotlin.math.sin(angle) * orbitR).toFloat()
                )
                drawCircle(color = blue.copy(alpha = 0.9f), radius = 3.5.dp.toPx(), center = node)
            }

            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(c.surface),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(blue.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = UnifiIcons.Router,
                        contentDescription = null,
                        tint = blue,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Text(
            text = "Syncing with router",
            color = c.text1,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (isRemote) "$routerLabel · Tailscale" else routerLabel,
            color = c.text2,
            fontSize = 13.sp
        )

        Spacer(Modifier.height(26.dp))

        // Animated horizontal data-packet sync rail
        Canvas(
            modifier = Modifier
                .width(196.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
        ) {
            drawRoundRect(
                color = c.border,
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
            )
            val segW = size.width * 0.34f
            val x = (size.width * packetPos) - segW / 2f
            drawRoundRect(
                color = blue,
                topLeft = Offset(x, 0f),
                size = Size(segW, size.height),
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
            )
            // Secondary subtle green ACK pulse trailing behind
            val x2 = x - segW * 0.55f
            drawRoundRect(
                color = green.copy(alpha = 0.85f),
                topLeft = Offset(x2, 0f),
                size = Size(segW * 0.35f, size.height),
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
            )
        }

        Spacer(Modifier.height(22.dp))

        // Minimal 3-step live connection state row
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SyncStepPill("Link", active = activeStep >= 0, done = activeStep > 0, activeCol = blue, doneCol = green, mutedCol = c.text3)
            SyncStepPill("Auth", active = activeStep >= 1, done = activeStep > 1, activeCol = blue, doneCol = green, mutedCol = c.text3)
            SyncStepPill("Telemetry", active = activeStep >= 2, done = false, activeCol = blue, doneCol = green, mutedCol = c.text3)
        }
    }
}

@Composable
private fun SyncStepPill(
    label: String,
    active: Boolean,
    done: Boolean,
    activeCol: Color,
    doneCol: Color,
    mutedCol: Color
) {
    val dotCol = when {
        done -> doneCol
        active -> activeCol
        else -> mutedCol.copy(alpha = 0.4f)
    }
    val textCol = when {
        done || active -> if (done) doneCol else activeCol
        else -> mutedCol
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotCol)
        )
        Text(
            text = label,
            color = textCol,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}
