package com.easywrt.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.*
import com.easywrt.app.ui.theme.LocalEasyWRTColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun AppUpdaterCard() {
    val c = LocalEasyWRTColors.current
    val ctx = LocalContext.current
    val installedVersion = remember(ctx) { installedAppVersion(ctx) }
    val scope = rememberCoroutineScope()

    var checking by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var release by remember { mutableStateOf<AppRelease?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var cachedFile by remember { mutableStateOf(AppUpdater.downloadedApk(ctx)) }

    val updateAvailable = release != null && compareSemver(release!!.versionClean, installedVersion) > 0

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = c.surface,
        border = BorderStroke(0.75.dp, c.border)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header row with title, installed version & status pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Updates",
                        color = c.text1,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Installed: v$installedVersion",
                        color = c.text2,
                        fontSize = 12.sp
                    )
                }
                val (pillText, pillColor) = when {
                    checking -> "Checking…" to c.amber
                    release == null -> "Not checked" to c.text3
                    updateAvailable -> "v${release!!.versionClean} ready" to c.blue
                    else -> "Up to date" to c.green
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = c.surfaceAlt,
                    border = BorderStroke(0.6.dp, c.border)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusDot(pillColor, 6)
                        Text(
                            text = pillText,
                            color = c.text1,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Full-width Check for Updates button
            OutlinedButton(
                onClick = {
                    scope.launch {
                        checking = true
                        errorText = null
                        val res = AppUpdater.checkLatestAndroidRelease()
                        checking = false
                        res.onSuccess { release = it }
                            .onFailure { errorText = it.message ?: "Could not check for updates" }
                    }
                },
                enabled = !checking && !downloading,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.8.dp, c.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = c.blue
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Checking GitHub Releases…", fontSize = 13.sp, color = c.text1)
                } else {
                    Text("Check for Updates", fontSize = 13.sp, color = c.blue, fontWeight = FontWeight.Medium)
                }
            }

            if (!errorText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(errorText.orEmpty(), color = c.red, fontSize = 12.sp)
            }

            release?.let { rel ->
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = c.border, thickness = 0.6.dp)
                Spacer(modifier = Modifier.height(10.dp))

                UpdateMetaRow("Latest Release", rel.name)
                if (rel.publishedAt.length >= 10) {
                    UpdateMetaRow("Published", rel.publishedAt.take(10))
                }
                if (rel.sizeBytes > 0L) {
                    UpdateMetaRow("APK Size", fmtBytes(rel.sizeBytes))
                }

                if (rel.notes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Latest Build Changes (${rel.tag})",
                        color = c.blue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.surfaceAlt,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(modifier = Modifier.padding(12.dp)) {
                            LookoutStyleReleaseNotes(rel.notes)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                when {
                    downloading -> {
                        val pct = (progress * 100f).roundToInt().coerceIn(0, 100)
                        val downloadedBytes = (rel.sizeBytes * progress).toLong()
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Downloading ${rel.tag}…",
                                    color = c.blue,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (rel.sizeBytes > 0L) {
                                        "$pct% • ${fmtBytes(downloadedBytes)} / ${fmtBytes(rel.sizeBytes)}"
                                    } else {
                                        "$pct%"
                                    },
                                    color = c.text2,
                                    fontSize = 11.sp
                                )
                            }
                            LinearProgressIndicator(
                                progress = { progress },
                                color = c.blue,
                                trackColor = c.border,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }

                    cachedFile != null -> {
                        val file = cachedFile!!
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { AppUpdater.installApk(ctx, file) },
                                colors = ButtonDefaults.buttonColors(containerColor = c.green),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Upgrade Now", color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    AppUpdater.deleteDownloadedApk(ctx)
                                    cachedFile = null
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.8.dp, c.border),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Delete APK", color = c.red, maxLines = 1)
                            }
                        }
                    }

                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (rel.apkUrl.isNotBlank()) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            downloading = true
                                            progress = 0f
                                            errorText = null
                                            val res = AppUpdater.downloadApk(ctx, rel.apkUrl) { p -> progress = p }
                                            downloading = false
                                            res.onSuccess { file ->
                                                cachedFile = file
                                                AppUpdater.installApk(ctx, file)
                                            }.onFailure {
                                                errorText = it.message ?: "Download failed"
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = if (updateAvailable) "Download ${rel.tag}" else "Download APK",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val url = "https://github.com/vinaykrofficial/EasyWRT-Personal/releases/tag/${rel.tag}"
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.8.dp, c.border)
                            ) {
                                Text("GitHub", color = c.text1, maxLines = 1)
                            }
                        }
                    }
                }
            } ?: run {
                // If no release checked yet but a downloaded APK exists on phone
                cachedFile?.let { file ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { AppUpdater.installApk(ctx, file) },
                            colors = ButtonDefaults.buttonColors(containerColor = c.green),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Install (${fmtBytes(file.length())})", color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                AppUpdater.deleteDownloadedApk(ctx)
                                cachedFile = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.8.dp, c.border)
                        ) {
                            Text("Delete APK", color = c.red, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateMetaRow(label: String, value: String) {
    val c = LocalEasyWRTColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = c.text2, fontSize = 12.sp)
        Text(
            text = value,
            color = c.text1,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LookoutStyleReleaseNotes(notes: String) {
    val c = LocalEasyWRTColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        notes.lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.isBlank() || line.startsWith("**SHA-256:") -> Unit
                line.startsWith("#") -> {
                    val heading = line.trimStart('#', ' ')
                    if (!heading.startsWith("EasyWRT Android", ignoreCase = true)) {
                        Text(
                            text = heading,
                            color = c.blue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                line.startsWith("- ") || line.startsWith("* ") -> {
                    val body = line.drop(2).replace("`", "").trim()
                    val boldMatch = Regex("""^\*\*(.+?)\*\*:?\s*(.*)$""").find(body)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(c.blue)
                        )
                        Text(
                            text = buildAnnotatedString {
                                if (boldMatch != null) {
                                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = c.text1)) {
                                        append(boldMatch.groupValues[1])
                                        if (boldMatch.groupValues[2].isNotBlank()) append(": ")
                                    }
                                    withStyle(SpanStyle(color = c.text1.copy(alpha = 0.86f))) {
                                        append(boldMatch.groupValues[2])
                                    }
                                } else {
                                    withStyle(SpanStyle(color = c.text1.copy(alpha = 0.86f))) {
                                        append(body.replace("**", ""))
                                    }
                                }
                            },
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                else -> {
                    Text(
                        text = line.replace("**", "").replace("`", ""),
                        color = c.text2,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }
    }
}
