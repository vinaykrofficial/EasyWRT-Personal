package com.easywrt.app.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface as ComposeTypeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

const val SYSTEM_FONT_NAME = "System"

val POPULAR_GOOGLE_FONTS: List<String> = listOf(
    "Google Sans Flex",
    "Inter",
    "Poppins",
    "Plus Jakarta Sans",
    "DM Sans",
    "Manrope",
    "Outfit",
    "Rubik",
    "Nunito Sans",
    "Work Sans",
    "Space Grotesk",
    "Lato",
    "Open Sans",
    "Montserrat",
    "Raleway",
    "Sora",
    "Urbanist",
    "Figtree",
    "Lexend",
    "Source Sans 3",
    "Noto Sans",
    "Ubuntu",
    "JetBrains Mono",
    "Fira Code",
    "Roboto Mono"
)

private fun fontSlug(name: String): String =
    name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

private fun cachedFontFile(context: Context, name: String): File =
    File(File(context.filesDir, "fonts").apply { mkdirs() }, "${fontSlug(name)}.ttf")

fun loadCachedTypeface(context: Context, name: String): Typeface? {
    if (name.isBlank() || name.equals(SYSTEM_FONT_NAME, ignoreCase = true)) return Typeface.DEFAULT
    val file = cachedFontFile(context, name)
    if (!file.exists() || file.length() < 1024L) return null
    return runCatching { Typeface.createFromFile(file) }.getOrNull()
}

fun loadCachedFontFamily(context: Context, name: String): FontFamily? {
    if (name.isBlank() || name.equals(SYSTEM_FONT_NAME, ignoreCase = true)) return FontFamily.Default
    val tf = loadCachedTypeface(context, name) ?: return null
    return FontFamily(ComposeTypeface(tf))
}

suspend fun fetchGoogleFontFamily(context: Context, rawName: String): Result<FontFamily> =
    withContext(Dispatchers.IO) {
        val name = rawName.trim()
        if (name.isBlank() || name.equals(SYSTEM_FONT_NAME, ignoreCase = true)) {
            return@withContext Result.success(FontFamily.Default)
        }
        loadCachedFontFamily(context, name)?.let {
            return@withContext Result.success(it)
        }
        runCatching {
            val encoded = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
            val candidates = listOf(
                "https://fonts.googleapis.com/css2?family=$encoded:wght@400;500;600;700&display=swap",
                "https://fonts.googleapis.com/css2?family=$encoded&display=swap"
            )
            var css = ""
            var lastCode = 0
            for (cssUrl in candidates) {
                val conn = (URL(cssUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 10000
                    // Legacy UA causes Google Fonts CSS2 to serve direct TTF URLs (not WOFF2).
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; U; Android 4.1.1; en-us)")
                }
                lastCode = conn.responseCode
                if (lastCode in 200..299) {
                    css = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()
                    break
                }
                conn.disconnect()
            }
            if (css.isBlank()) {
                error("Font \"$name\" not found on Google Fonts (HTTP $lastCode)")
            }

            val ttfUrl = Regex("""url\((https://fonts\.gstatic\.com/[^)]+\.ttf)\)""")
                .find(css)?.groupValues?.get(1)
                ?: error("Could not resolve TTF URL for \"$name\"")

            val fConn = (URL(ttfUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 15000
            }
            val bytes = fConn.inputStream.use { it.readBytes() }
            fConn.disconnect()
            if (bytes.size < 1024) error("Downloaded font file for \"$name\" is invalid")

            val out = cachedFontFile(context, name)
            out.writeBytes(bytes)
            FontFamily(ComposeTypeface(Typeface.createFromFile(out)))
        }
    }
