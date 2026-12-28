package com.easywrt.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.easywrt.app.ui.theme.EasyWRTTheme
import com.easywrt.app.ui.theme.ThemeMode
import com.easywrt.app.ui.theme.POPULAR_GOOGLE_FONTS
import com.easywrt.app.ui.theme.SYSTEM_FONT_NAME
import com.easywrt.app.ui.theme.fetchGoogleFontFamily
import com.easywrt.app.ui.theme.loadCachedFontFamily
import kotlinx.coroutines.launch

class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        setResult(
            RESULT_CANCELED,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        )

        val prefs = getSharedPreferences("easywrt_widget", Context.MODE_PRIVATE)
        val initialTheme = prefs.getString("widget_theme", "auto") ?: "auto"
        val initialTransparency = prefs.getInt("widget_transparency", 0)
        val initialFont = prefs.getString("widget_font", SYSTEM_FONT_NAME) ?: SYSTEM_FONT_NAME
        val previewData = EasyWrtWidgetProvider.readData(this)

        setContent {
            EasyWRTTheme(mode = ThemeMode.SYSTEM) {
                WidgetConfigScreen(
                    initialTheme = initialTheme,
                    initialTransparency = initialTransparency,
                    initialFont = initialFont,
                    previewData = previewData,
                    onCancel = { finish() },
                    onSave = { theme, transparency, fontName ->
                        prefs.edit()
                            .putString("widget_theme", theme)
                            .putInt("widget_transparency", transparency)
                            .putString("widget_font", fontName)
                            .apply()

                        val mgr = AppWidgetManager.getInstance(this)
                        val allIds = mgr.getAppWidgetIds(ComponentName(this, EasyWrtWidgetProvider::class.java))
                        if (allIds.isNotEmpty()) {
                            EasyWrtWidgetProvider.renderWidgets(this, mgr, allIds)
                        }
                        WidgetLiveService.start(this)

                        val res = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        setResult(RESULT_OK, res)
                        finish()
                    }
                )
            }
        }
    }
}

@Composable
private fun WidgetConfigScreen(
    initialTheme: String,
    initialTransparency: Int,
    initialFont: String,
    previewData: WidgetRenderData,
    onCancel: () -> Unit,
    onSave: (theme: String, transparency: Int, fontName: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var theme by remember { mutableStateOf(initialTheme) }
    var transparency by remember { mutableIntStateOf(initialTransparency.coerceIn(0, 85)) }
    var fontName by remember { mutableStateOf(initialFont) }
    var fontLoading by remember { mutableStateOf(false) }
    var fontError by remember { mutableStateOf<String?>(null) }
    var fontMenuOpen by remember { mutableStateOf(false) }
    var previewTick by remember { mutableIntStateOf(0) }

    val allFonts = remember { listOf(SYSTEM_FONT_NAME) + POPULAR_GOOGLE_FONTS }

    // Ensure initial font is downloaded if cached wasn't present yet.
    LaunchedEffect(fontName) {
        if (fontName != SYSTEM_FONT_NAME && loadCachedFontFamily(context, fontName) == null) {
            fontLoading = true
            fontError = null
            fetchGoogleFontFamily(context, fontName)
                .onSuccess { previewTick++ }
                .onFailure { fontError = it.message }
            fontLoading = false
        }
    }

    val previewBmp = remember(theme, transparency, fontName, previewTick) {
        val sample = if (previewData.host == "EasyWRT" && previewData.down == "0 bps") {
            previewData.copy(
                host = "JIDU-AX6000",
                uptime = "3d 2h",
                ping = "4.2 ms",
                updated = "8:20 PM",
                down = "14.5 Mbps",
                up = "3.3 Mbps",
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
                clients = "6 online",
                clientsSub = "4 WiFi · 2 LAN",
                ram = "59%",
                load = "L 0.27",
                wanIp = "10.17.155.125",
                isp = "PPPOE"
            )
        } else {
            previewData
        }
        WidgetRenderer.render(context, sample, WidgetStyle(theme, transparency, fontName))
    }

    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface
    val border = MaterialTheme.colorScheme.outlineVariant
    val primary = Color(0xFF006FFF)
    val text1 = MaterialTheme.colorScheme.onSurface
    val text2 = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Widget Settings",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = text1
            )
            Text(
                text = "Cancel",
                fontSize = 14.sp,
                color = text2,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onCancel() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Live preview on subtle backdrop so transparency is clearly visible
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(if (theme == "light") Color(0xFFCBD5E1) else Color(0xFF1E293B))
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = previewBmp.asImageBitmap(),
                contentDescription = "Widget preview",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Theme selector: Auto / Light / Dark
        Text("Appearance", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = text2)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(surface)
                .border(1.dp, border, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("auto" to "Auto", "light" to "Light", "dark" to "Dark").forEach { (key, label) ->
                val selected = theme == key
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) primary else Color.Transparent)
                        .clickable { theme = key }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) Color.White else text1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Transparency slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Transparency", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = text2)
            Text(
                text = if (transparency == 0) "Solid (0%)" else "$transparency%",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = primary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(surface)
                .border(1.dp, border, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Slider(
                value = transparency.toFloat(),
                onValueChange = { transparency = it.toInt().coerceIn(0, 85) },
                valueRange = 0f..85f,
                colors = SliderDefaults.colors(
                    thumbColor = primary,
                    activeTrackColor = primary,
                    inactiveTrackColor = primary.copy(alpha = 0.16f)
                )
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Font selector (reuses AppFonts list)
        Text("Widget Font", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = text2)
        Spacer(modifier = Modifier.height(8.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            val activeFamily = remember(fontName, previewTick) {
                loadCachedFontFamily(context, fontName) ?: FontFamily.Default
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(surface)
                    .border(1.dp, border, RoundedCornerShape(14.dp))
                    .clickable { fontMenuOpen = true }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Aa",
                        fontFamily = activeFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = primary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = fontName,
                        fontFamily = activeFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = text1
                    )
                    Text(
                        text = if (fontName == SYSTEM_FONT_NAME) "Default device font" else "Google Font",
                        fontSize = 11.sp,
                        color = text2
                    )
                }
                if (fontLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = primary
                    )
                } else {
                    Text("▾", fontSize = 16.sp, color = text2)
                }
            }

            DropdownMenu(
                expanded = fontMenuOpen,
                onDismissRequest = { fontMenuOpen = false },
                modifier = Modifier.fillMaxWidth(0.9f)
            ) {
                allFonts.forEach { f ->
                    val fam = remember(f, previewTick) {
                        loadCachedFontFamily(context, f) ?: FontFamily.Default
                    }
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = f,
                                    fontFamily = fam,
                                    fontWeight = if (f == fontName) FontWeight.Bold else FontWeight.Normal,
                                    color = if (f == fontName) primary else text1,
                                    modifier = Modifier.weight(1f)
                                )
                                if (f == fontName) {
                                    Text("✓", color = primary, fontWeight = FontWeight.Bold)
                                }
                            }
                        },
                        onClick = {
                            fontMenuOpen = false
                            fontName = f
                            fontError = null
                            if (f != SYSTEM_FONT_NAME && loadCachedFontFamily(context, f) == null) {
                                scope.launch {
                                    fontLoading = true
                                    fetchGoogleFontFamily(context, f)
                                        .onSuccess { previewTick++ }
                                        .onFailure { fontError = it.message }
                                    fontLoading = false
                                }
                            } else {
                                previewTick++
                            }
                        }
                    )
                }
            }
        }

        if (!fontError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = fontError ?: "",
                fontSize = 12.sp,
                color = Color(0xFFDC2626)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = { onSave(theme, transparency, fontName) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = primary)
        ) {
            Text("Apply to Widget", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    }
}
