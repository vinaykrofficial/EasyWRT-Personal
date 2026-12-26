package com.easywrt.app.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

const val CURRENT_APP_VERSION = "1.2.15"

fun compareSemver(a: String, b: String): Int {
    val pa = a.substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
    val pb = b.substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
    val len = maxOf(pa.size, pb.size)
    for (i in 0 until len) {
        val diff = (pa.getOrElse(i) { 0 }) - (pb.getOrElse(i) { 0 })
        if (diff != 0) return diff
    }
    return 0
}

fun installedAppVersion(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName?.ifBlank { null }
}.getOrNull() ?: CURRENT_APP_VERSION

data class AppRelease(
    val tag: String,
    val name: String,
    val notes: String,
    val apkName: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val publishedAt: String
) {
    val versionClean: String
        get() = tag.removePrefix("android-").removePrefix("v")
}

object AppUpdater {
    private const val RELEASES_API = "https://api.github.com/repos/vinaykrofficial/EasyWRT-Personal/releases?per_page=100"

    private fun updateFile(context: Context): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        return File(dir, "easywrt-android-latest.apk")
    }

    fun downloadedApk(context: Context): File? {
        val f = updateFile(context)
        return if (f.exists() && f.length() > 1024L) f else null
    }

    fun deleteDownloadedApk(context: Context): Boolean {
        val f = updateFile(context)
        return if (f.exists()) f.delete() else false
    }

    suspend fun checkLatestAndroidRelease(): Result<AppRelease> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "EasyWRT-Android/$CURRENT_APP_VERSION")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) throw IllegalStateException("GitHub API returned HTTP $code")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                val candidates = mutableListOf<AppRelease>()
                for (i in 0 until arr.length()) {
                    val rel = arr.optJSONObject(i) ?: continue
                    if (rel.optBoolean("draft", false)) continue
                    val tag = rel.optString("tag_name")
                    if (!tag.startsWith("android-", ignoreCase = true)) continue
                    val assets = rel.optJSONArray("assets") ?: continue
                    for (j in 0 until assets.length()) {
                        val a = assets.optJSONObject(j) ?: continue
                        val name = a.optString("name")
                        val isAndroidApk = name.endsWith(".apk", ignoreCase = true) &&
                            !name.startsWith("luci-theme-easywrt", ignoreCase = true)
                        if (isAndroidApk) {
                            candidates.add(
                                AppRelease(
                                    tag = tag,
                                    name = rel.optString("name").ifBlank { tag },
                                    notes = rel.optString("body").ifBlank { "No release notes provided." },
                                    apkName = name,
                                    apkUrl = a.optString("browser_download_url"),
                                    sizeBytes = a.optLong("size", 0L),
                                    publishedAt = rel.optString("published_at").take(10)
                                )
                            )
                            break
                        }
                    }
                }
                val best = candidates.maxWithOrNull { x, y -> compareSemver(x.versionClean, y.versionClean) }
                if (best != null) return@runCatching best
                throw IllegalStateException("No Android APK release found on GitHub yet.")
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadApk(
        context: Context,
        url: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dest = updateFile(context)
            val tmp = File(dest.parentFile, dest.name + ".part")
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 30000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "EasyWRT-Android/$CURRENT_APP_VERSION")
            }
            try {
                val total = conn.contentLengthLong.coerceAtLeast(1L)
                var copied = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            copied += read
                            onProgress((copied.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                if (dest.exists()) dest.delete()
                tmp.renameTo(dest)
                dest
            } finally {
                conn.disconnect()
            }
        }
    }

    fun installApk(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
