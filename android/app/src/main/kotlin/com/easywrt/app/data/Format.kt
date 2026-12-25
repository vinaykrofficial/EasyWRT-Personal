package com.easywrt.app.data

import java.util.Locale

fun fmtRate(bps: Double): String {
    if (!bps.isFinite() || bps <= 0.0) return "0 bps"
    return when {
        bps >= 1_000_000_000.0 -> String.format(Locale.US, "%.2f Gbps", bps / 1_000_000_000.0)
        bps >= 1_000_000.0 -> String.format(Locale.US, "%.1f Mbps", bps / 1_000_000.0)
        bps >= 1_000.0 -> String.format(Locale.US, "%.0f Kbps", bps / 1_000.0)
        else -> String.format(Locale.US, "%.0f bps", bps)
    }
}

fun fmtBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val d = bytes.toDouble()
    return when {
        d >= 1_099_511_627_776.0 -> String.format(Locale.US, "%.2f TB", d / 1_099_511_627_776.0)
        d >= 1_073_741_824.0 -> String.format(Locale.US, "%.2f GB", d / 1_073_741_824.0)
        d >= 1_048_576.0 -> String.format(Locale.US, "%.1f MB", d / 1_048_576.0)
        d >= 1_024.0 -> String.format(Locale.US, "%.0f KB", d / 1_024.0)
        else -> "$bytes B"
    }
}

fun fmtUptime(sec: Long): String {
    if (sec <= 0) return "-"
    val d = sec / 86400
    val h = (sec % 86400) / 3600
    val m = (sec % 3600) / 60
    return when {
        d > 0 -> "${d}d ${h}h"
        h > 0 -> "${h}h ${m}m"
        else -> "${m}m"
    }
}

fun brandFromHost(host: String, existingVendor: String = ""): String {
    if (existingVendor.isNotBlank() && !existingVendor.equals("Private", ignoreCase = true)) {
        return existingVendor
    }
    val h = host.lowercase(Locale.US)
    return when {
        Regex("samsung|galaxy|\\bs(8|9|10|2[0-9])\\b|zflip|zfold|note(8|9|10|20)").containsMatchIn(h) -> "Samsung"
        Regex("oneplus|nord").containsMatchIn(h) -> "OnePlus"
        Regex("iphone|ipad|macbook|\\bmbp\\b|\\bmba\\b|imac|\\bmac\\b|airpods").containsMatchIn(h) -> "Apple"
        Regex("pixel").containsMatchIn(h) -> "Google"
        Regex("xiaomi|redmi|poco|miwifi").containsMatchIn(h) -> "Xiaomi"
        Regex("archer|tp-link|tplink|deco|tl-").containsMatchIn(h) -> "TP-Link"
        Regex("laptop-|desktop-|win-|windows|ryzen-pc").containsMatchIn(h) -> "Windows"
        Regex("settopbox|jio|jmsb").containsMatchIn(h) -> "Jio"
        Regex("raspberry|rpi").containsMatchIn(h) -> "Raspberry Pi"
        else -> existingVendor
    }
}
