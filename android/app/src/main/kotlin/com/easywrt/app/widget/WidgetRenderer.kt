package com.easywrt.app.widget

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextUtils
import android.text.TextPaint
import com.easywrt.app.ui.theme.SYSTEM_FONT_NAME
import com.easywrt.app.ui.theme.loadCachedTypeface

data class WidgetRenderData(
    val host: String = "EasyWRT",
    val uptime: String = "",
    val ping: String = "",
    val isRemote: Boolean = false,
    val updated: String = "",
    val down: String = "0 bps",
    val up: String = "0 bps",
    val downActive: Boolean = false,
    val upActive: Boolean = false,
    val flashPhase: Boolean = false,
    val abInstalled: Boolean = false,
    val abActive: Boolean = false,
    val abPct: Int = 0,
    val abLabel: String = "—",
    val abDetail: String = "Open app to sync stats",
    val dataSplit: String = "↓ — · ↑ —",
    val dataTotal: String = "—",
    val clients: String = "0 online",
    val clientsSub: String = "",
    val ram: String = "—",
    val load: String = "",
    val wanIp: String = "—",
    val isp: String = ""
)

data class WidgetStyle(
    val theme: String = "auto",         // "auto" | "light" | "dark"
    val transparency: Int = 0,          // 0 (opaque) .. 85 (% transparent)
    val fontName: String = SYSTEM_FONT_NAME
)

object WidgetRenderer {

    private var cachedFontName: String? = null
    private var cachedRegular: Typeface = Typeface.DEFAULT
    private var cachedBold: Typeface = Typeface.DEFAULT_BOLD

    private fun resolveDark(context: Context, theme: String): Boolean = when (theme.lowercase()) {
        "dark" -> true
        "light" -> false
        else -> {
            val uim = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
            when (uim?.nightMode) {
                UiModeManager.MODE_NIGHT_YES -> true
                UiModeManager.MODE_NIGHT_NO -> false
                else -> {
                    val sysMask = Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                    if (sysMask != Configuration.UI_MODE_NIGHT_UNDEFINED) {
                        sysMask == Configuration.UI_MODE_NIGHT_YES
                    } else {
                        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                    }
                }
            }
        }
    }

    private fun getFonts(context: Context, fontName: String): Pair<Typeface, Typeface> {
        val key = fontName.ifBlank { SYSTEM_FONT_NAME }
        if (key == cachedFontName) return cachedRegular to cachedBold
        val base = loadCachedTypeface(context, key) ?: Typeface.DEFAULT
        val reg = Typeface.create(base, Typeface.NORMAL)
        val bold = Typeface.create(base, Typeface.BOLD)
        cachedFontName = key
        cachedRegular = reg
        cachedBold = bold
        return reg to bold
    }

    private fun withAlpha(color: Int, alpha01: Float): Int {
        val a = (Color.alpha(color) * alpha01.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun ellipsize(text: String, paint: TextPaint, maxWidth: Float): String =
        if (maxWidth <= 0f) "" else TextUtils.ellipsize(text, paint, maxWidth, TextUtils.TruncateAt.END).toString()

    /**
     * Renders the UniFi-style widget card onto a crisp Bitmap using the chosen
     * theme (Auto/Light/Dark), transparency (0..85%), and AppFonts Typeface.
     * Logical size is 360dp x 244dp (matches clickable hotspots in widget_easywrt.xml).
     */
    fun render(context: Context, data: WidgetRenderData, style: WidgetStyle): Bitmap {
        val density = context.resources.displayMetrics.density.coerceIn(2f, 3.25f)
        val wDp = 360f
        val hDp = 244f
        val w = (wDp * density).toInt()
        val h = (hDp * density).toInt()
        val dp = { v: Float -> v * density }

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val dark = resolveDark(context, style.theme)
        val trans = style.transparency.coerceIn(0, 85)
        val opacity = 1f - trans / 100f
        val highContrast = trans >= 20

        // High-contrast UniFi palette (stays crisp even at high transparency over busy wallpapers)
        val bgBase = if (dark) 0xFF0E131A.toInt() else 0xFFFFFFFF.toInt()
        val borderBase = if (dark) 0xFF334155.toInt() else 0xFFCBD5E1.toInt()
        val dividerBase = if (dark) {
            if (highContrast) 0x45FFFFFF else 0xFF1D2630.toInt()
        } else {
            if (highContrast) 0x350F172A else 0xFFEDF1F5.toInt()
        }
        val text1 = if (dark) 0xFFFFFFFF.toInt() else 0xFF090F1A.toInt()
        val text2 = if (dark) {
            if (highContrast) 0xFFE2E8F0.toInt() else 0xFFB0BDD0.toInt()
        } else {
            if (highContrast) 0xFF1E293B.toInt() else 0xFF475569.toInt()
        }
        val text3 = if (dark) {
            if (highContrast) 0xFFCBD5E1.toInt() else 0xFF8C9BB0.toInt()
        } else {
            if (highContrast) 0xFF283548.toInt() else 0xFF5A6878.toInt()
        }
        val accent = if (dark) 0xFF5AA9FF.toInt() else 0xFF005EDB.toInt()
        val accentSoft = if (dark) {
            if (highContrast) 0x443B93FF else 0x263B93FF
        } else {
            if (highContrast) 0x33006FFF else 0x1A006FFF
        }
        val downCol = if (dark) 0xFF34D399.toInt() else 0xFF047857.toInt()
        val downFlash = if (dark) 0x3B10B981 else 0x2B10B981
        val upCol = if (dark) 0xFFF87171.toInt() else 0xFFDC2626.toInt()
        val upFlash = if (dark) 0x3BEF4444 else 0x26EF4444
        val warnCol = if (dark) 0xFFFBBF24.toInt() else 0xFFB45309.toInt()
        val trackCol = if (dark) {
            if (highContrast) 0x55FFFFFF else 0xFF222C38.toInt()
        } else {
            if (highContrast) 0x440F172A else 0xFFE2E8F0.toInt()
        }

        val (regTf, boldTf) = getFonts(context, style.fontName)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE }
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            isSubpixelText = true
            if (highContrast) {
                setShadowLayer(
                    dp(2.2f),
                    0f,
                    dp(0.8f),
                    if (dark) 0xAA000000.toInt() else 0xBBFFFFFF.toInt()
                )
            }
        }

        // Outer card with transparency
        val cardRect = RectF(dp(0.5f), dp(0.5f), w - dp(0.5f), h - dp(0.5f))
        fillPaint.color = withAlpha(bgBase, opacity)
        canvas.drawRoundRect(cardRect, dp(24f), dp(24f), fillPaint)
        strokePaint.color = withAlpha(borderBase, (opacity * 0.9f + 0.1f).coerceAtMost(1f))
        strokePaint.strokeWidth = dp(1f)
        canvas.drawRoundRect(cardRect, dp(24f), dp(24f), strokePaint)

        val padX = dp(16f)
        val innerR = w - padX

        // --- Row 1: Header (y center = 27dp) ---
        val headerY = dp(27f)
        fillPaint.color = downCol
        canvas.drawCircle(padX + dp(3.5f), headerY, dp(3.5f), fillPaint)

        var hx = padX + dp(14f)
        tp.typeface = boldTf
        tp.textSize = dp(14f)
        tp.color = text1
        val hostStr = ellipsize(data.host, tp, dp(130f))
        canvas.drawText(hostStr, hx, headerY + dp(4.8f), tp)
        hx += tp.measureText(hostStr) + dp(8f)

        if (data.uptime.isNotBlank()) {
            tp.typeface = regTf
            tp.textSize = dp(11f)
            tp.color = text3
            canvas.drawText(data.uptime, hx, headerY + dp(4f), tp)
            hx += tp.measureText(data.uptime) + dp(8f)
        }
        if (data.ping.isNotBlank()) {
            tp.typeface = boldTf
            tp.textSize = dp(11f)
            tp.color = downCol
            canvas.drawText(data.ping, hx, headerY + dp(4f), tp)
            hx += tp.measureText(data.ping) + dp(6f)
        }
        if (data.isRemote) {
            tp.typeface = boldTf
            tp.textSize = dp(9f)
            val tw = tp.measureText("TS") + dp(8f)
            val tsRect = RectF(hx, headerY - dp(6.5f), hx + tw, headerY + dp(6.5f))
            fillPaint.color = accentSoft
            canvas.drawRoundRect(tsRect, dp(4f), dp(4f), fillPaint)
            tp.color = accent
            canvas.drawText("TS", tsRect.left + dp(4f), headerY + dp(3.3f), tp)
        }

        // Refresh pill button (right edge, center = innerR - 13dp, headerY)
        val refCx = innerR - dp(13f)
        fillPaint.color = accentSoft
        canvas.drawCircle(refCx, headerY, dp(13f), fillPaint)
        tp.typeface = boldTf
        tp.textSize = dp(14f)
        tp.color = accent
        val refGlyph = "↻"
        canvas.drawText(refGlyph, refCx - tp.measureText(refGlyph) / 2f, headerY + dp(5f), tp)

        // Subtle settings gear button (just left of Refresh — works on all launchers including OxygenOS)
        val setCx = refCx - dp(30f)
        fillPaint.color = withAlpha(text3, 0.14f)
        canvas.drawCircle(setCx, headerY, dp(13f), fillPaint)
        strokePaint.color = text2
        strokePaint.strokeWidth = dp(1.4f)
        canvas.drawCircle(setCx, headerY, dp(3.1f), strokePaint)
        for (i in 0 until 8) {
            val ang = i * Math.PI / 4.0
            val r0 = dp(4.5f)
            val r1 = dp(6.2f)
            canvas.drawLine(
                (setCx + kotlin.math.cos(ang) * r0).toFloat(),
                (headerY + kotlin.math.sin(ang) * r0).toFloat(),
                (setCx + kotlin.math.cos(ang) * r1).toFloat(),
                (headerY + kotlin.math.sin(ang) * r1).toFloat(),
                strokePaint
            )
        }

        if (data.updated.isNotBlank()) {
            tp.typeface = regTf
            tp.textSize = dp(10f)
            tp.color = text3
            val uw = tp.measureText(data.updated)
            canvas.drawText(data.updated, setCx - dp(21f) - uw, headerY + dp(3.5f), tp)
        }

        // --- Row 2: Hero Download / Upload (y = 48..100dp) ---
        val speedTop = dp(49f)
        val speedBot = dp(101f)
        val midX = w / 2f

        val downBox = RectF(padX, speedTop, midX - dp(6f), speedBot)
        if (data.downActive && data.flashPhase) {
            fillPaint.color = downFlash
            canvas.drawRoundRect(downBox, dp(12f), dp(12f), fillPaint)
        }
        tp.typeface = boldTf
        tp.textSize = dp(11f)
        tp.color = downCol
        canvas.drawText("↓", downBox.left + dp(8f), speedTop + dp(17f), tp)
        tp.typeface = regTf
        tp.color = text2
        canvas.drawText("Download", downBox.left + dp(19f), speedTop + dp(17f), tp)
        tp.typeface = boldTf
        tp.textSize = dp(21.5f)
        tp.color = if (data.downActive) downCol else text1
        canvas.drawText(
            ellipsize(data.down, tp, downBox.width() - dp(16f)),
            downBox.left + dp(8f),
            speedTop + dp(43f),
            tp
        )

        // Vertical divider
        fillPaint.color = dividerBase
        canvas.drawRect(midX - dp(0.5f), speedTop + dp(10f), midX + dp(0.5f), speedBot - dp(8f), fillPaint)

        val upBox = RectF(midX + dp(6f), speedTop, innerR, speedBot)
        if (data.upActive && data.flashPhase) {
            fillPaint.color = upFlash
            canvas.drawRoundRect(upBox, dp(12f), dp(12f), fillPaint)
        }
        tp.typeface = boldTf
        tp.textSize = dp(11f)
        tp.color = upCol
        canvas.drawText("↑", upBox.left + dp(8f), speedTop + dp(17f), tp)
        tp.typeface = regTf
        tp.color = text2
        canvas.drawText("Upload", upBox.left + dp(19f), speedTop + dp(17f), tp)
        tp.typeface = boldTf
        tp.textSize = dp(21.5f)
        tp.color = if (data.upActive) upCol else text1
        canvas.drawText(
            ellipsize(data.up, tp, upBox.width() - dp(16f)),
            upBox.left + dp(8f),
            speedTop + dp(43f),
            tp
        )

        // Horizontal divider 1
        fillPaint.color = dividerBase
        canvas.drawRect(padX, dp(111f), innerR, dp(112f), fillPaint)

        // --- Row 3: Adblock (y = 122..163dp) ---
        tp.typeface = boldTf
        tp.textSize = dp(12f)
        tp.color = text1
        canvas.drawText("Adblock", padX, dp(133f), tp)

        var abRight = innerR
        if (data.abInstalled) {
            val pillLabel = if (data.abActive) "Pause" else "Resume"
            tp.typeface = boldTf
            tp.textSize = dp(10f)
            val pillW = tp.measureText(pillLabel) + dp(20f)
            val pillRect = RectF(innerR - pillW, dp(119f), innerR, dp(138f))
            fillPaint.color = accentSoft
            canvas.drawRoundRect(pillRect, dp(999f), dp(999f), fillPaint)
            tp.color = accent
            canvas.drawText(pillLabel, pillRect.left + dp(10f), dp(132f), tp)
            abRight = pillRect.left - dp(8f)
        }

        tp.typeface = boldTf
        tp.textSize = dp(12f)
        tp.color = if (data.abActive) accent else warnCol
        val abW = tp.measureText(data.abLabel)
        canvas.drawText(data.abLabel, abRight - abW, dp(133f), tp)

        // Progress bar
        val barRect = RectF(padX, dp(144f), innerR, dp(147.5f))
        fillPaint.color = trackCol
        canvas.drawRoundRect(barRect, dp(2f), dp(2f), fillPaint)
        val pct = data.abPct.coerceIn(0, 100) / 100f
        if (pct > 0f) {
            val fillRect = RectF(padX, dp(144f), padX + barRect.width() * pct, dp(147.5f))
            fillPaint.color = accent
            canvas.drawRoundRect(fillRect, dp(2f), dp(2f), fillPaint)
        }

        tp.typeface = regTf
        tp.textSize = dp(10f)
        tp.color = text3
        canvas.drawText(ellipsize(data.abDetail, tp, innerR - padX), padX, dp(161f), tp)

        // Horizontal divider 2
        fillPaint.color = dividerBase
        canvas.drawRect(padX, dp(169f), innerR, dp(170f), fillPaint)

        // --- Row 4: Data usage (y = 179..192dp) ---
        tp.typeface = regTf
        tp.textSize = dp(11f)
        tp.color = text2
        canvas.drawText("Data", padX, dp(188f), tp)
        val dataLabelW = tp.measureText("Data") + dp(10f)
        tp.typeface = boldTf
        tp.textSize = dp(12f)
        tp.color = text1
        val totalW = tp.measureText(data.dataTotal)
        canvas.drawText(data.dataTotal, innerR - totalW, dp(188f), tp)
        tp.typeface = regTf
        tp.textSize = dp(10.5f)
        tp.color = text3
        canvas.drawText(
            ellipsize(data.dataSplit, tp, innerR - totalW - dp(10f) - (padX + dataLabelW)),
            padX + dataLabelW,
            dp(188f),
            tp
        )

        // Horizontal divider 3
        fillPaint.color = dividerBase
        canvas.drawRect(padX, dp(196f), innerR, dp(197f), fillPaint)

        // --- Row 5: Bottom 3 columns (Clients | Memory | WAN IP) ---
        val col1W = (innerR - padX) * 0.355f
        val col2W = (innerR - padX) * 0.275f
        val c1X = padX
        val c2X = padX + col1W
        val c3X = c2X + col2W

        // Dividers
        fillPaint.color = dividerBase
        canvas.drawRect(c2X - dp(0.5f), dp(205f), c2X + dp(0.5f), dp(232f), fillPaint)
        canvas.drawRect(c3X - dp(0.5f), dp(205f), c3X + dp(0.5f), dp(232f), fillPaint)

        fun drawMetric(x: Float, maxW: Float, label: String, value: String, sub: String, valSize: Float = 13f) {
            tp.typeface = regTf
            tp.textSize = dp(10f)
            tp.color = text3
            canvas.drawText(label, x, dp(211f), tp)
            tp.typeface = boldTf
            tp.textSize = dp(valSize)
            tp.color = text1
            canvas.drawText(ellipsize(value, tp, maxW), x, dp(226f), tp)
            if (sub.isNotBlank()) {
                tp.typeface = regTf
                tp.textSize = dp(9f)
                tp.color = text3
                canvas.drawText(ellipsize(sub, tp, maxW), x, dp(237f), tp)
            }
        }

        drawMetric(c1X, col1W - dp(8f), "Clients", data.clients, data.clientsSub)
        drawMetric(c2X + dp(10f), col2W - dp(18f), "Memory", data.ram, data.load)
        drawMetric(c3X + dp(10f), innerR - (c3X + dp(10f)), "WAN IP", data.wanIp, data.isp, 12f)

        return bmp
    }
}
