package com.easywrt.app.ui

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.data.*
import com.easywrt.app.ui.theme.LocalEasyWRTColors
import kotlinx.coroutines.launch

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
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var cachedFile by remember { mutableStateOf(AppUpdater.downloadedApk(ctx)) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = c.surface,
        border = BorderStroke(0.75.dp, c.border)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("App Updates", color = c.text1, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Installed: v$installedVersion", color = c.text2, fontSize = 12.sp)
                }
                OutlinedButton(
                    enabled = !checking && !downloading,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp),
                    onClick = {
                        scope.launch {
                            checking = true
                            errorText = null
                            statusText = null
                            val res = AppUpdater.checkLatestAndroidRelease()
                            checking = false
                            res.onSuccess {
                                release = it
                                val cmp = compareSemver(it.versionClean, installedVersion)
                                statusText = when {
                                    cmp > 0 -> "Update available: ${it.tag}"
                                    cmp == 0 -> "You're on the latest version (${it.tag})."
                                    else -> "You're ahead of latest release (${it.tag})."
                                }
                            }.onFailure {
                                errorText = it.message ?: "Could not check for updates"
                            }
                        }
                    }
                ) {
                    Text(if (checking) "Checking…" else "Check Updates", fontSize = 12.sp, color = c.blue)
                }
            }

            if (!errorText.isNullOrBlank()) {
                Text(errorText.orEmpty(), color = c.red, fontSize = 12.sp)
            }

            if (!statusText.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusDot(if (release != null && compareSemver(release!!.versionClean, installedVersion) > 0) c.blue else c.green, 7)
                    Text(statusText.orEmpty(), color = c.text1, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }

            // Styled Release Notes Card
            release?.let { rel ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = c.surfaceAlt
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(rel.name, color = c.text1, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            if (rel.publishedAt.isNotBlank()) {
                                Text(rel.publishedAt, color = c.text3, fontSize = 11.sp)
                            }
                        }
                        if (rel.sizeBytes > 0) {
                            Text(
                                "${rel.apkName} · ${fmtBytes(rel.sizeBytes)}",
                                color = c.blue,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        HorizontalDivider(color = c.border, thickness = 0.6.dp)
                        StyledReleaseNotes(rel.notes)
                    }
                }

                if (downloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = c.blue
                        )
                        Text("Downloading… ${(progress * 100).toInt()}%", color = c.text2, fontSize = 11.sp)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !downloading && rel.apkUrl.isNotBlank(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.blue),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            scope.launch {
                                downloading = true
                                progress = 0f
                                errorText = null
                                val res = AppUpdater.downloadApk(ctx, rel.apkUrl) { p -> progress = p }
                                downloading = false
                                res.onSuccess { file ->
                                    cachedFile = file
                                    statusText = "Downloaded ${rel.apkName}"
                                    AppUpdater.installApk(ctx, file)
                                }.onFailure {
                                    errorText = it.message ?: "Download failed"
                                }
                            }
                        }
                    ) {
                        Text(if (downloading) "Downloading…" else "Download & Install", fontSize = 12.sp)
                    }
                }
            }

            // Cached APK actions (Install again / Delete from phone)
            cachedFile?.let { file ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { AppUpdater.installApk(ctx, file) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Install (${fmtBytes(file.length())})", fontSize = 11.sp, color = c.green)
                    }
                    OutlinedButton(
                        onClick = {
                            AppUpdater.deleteDownloadedApk(ctx)
                            cachedFile = null
                            statusText = "Deleted downloaded APK from phone."
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Delete APK", fontSize = 11.sp, color = c.red)
                    }
                }
            }
        }
    }
}

@Composable
private fun StyledReleaseNotes(notes: String) {
    val c = LocalEasyWRTColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        notes.lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.isBlank() -> Spacer(Modifier.height(2.dp))
                line.startsWith("#") -> {
                    Text(
                        text = line.trimStart('#', ' '),
                        color = c.blue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                line.startsWith("- ") || line.startsWith("* ") -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.padding(start = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(c.blue)
                        )
                        Text(
                            text = line.drop(2).replace("**", "").replace("`", ""),
                            color = c.text1,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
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
