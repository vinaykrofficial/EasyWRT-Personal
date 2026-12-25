package com.easywrt.app.data

import android.content.Context
import com.easywrt.app.ui.theme.ThemeMode

class EasyWrtStore(context: Context) {
    private val prefs = context.getSharedPreferences("easywrt_prefs", Context.MODE_PRIVATE)

    fun loadConfig(): RouterConfig = RouterConfig(
        host = prefs.getString("host", "192.168.1.1") ?: "192.168.1.1",
        username = prefs.getString("username", "root") ?: "root",
        password = prefs.getString("password", "") ?: "",
        useHttps = prefs.getBoolean("use_https", false),
        trustSelfSigned = prefs.getBoolean("trust_self_signed", true)
    )

    fun saveConfig(cfg: RouterConfig) {
        prefs.edit()
            .putString("host", cfg.host)
            .putString("username", cfg.username)
            .putString("password", cfg.password)
            .putBoolean("use_https", cfg.useHttps)
            .putBoolean("trust_self_signed", cfg.trustSelfSigned)
            .apply()
    }

    fun clearSession() {
        prefs.edit().remove("password").apply()
    }

    fun loadThemeMode(): ThemeMode {
        val raw = prefs.getString("theme_mode", ThemeMode.AMOLED.name) ?: ThemeMode.AMOLED.name
        return runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.AMOLED)
    }

    fun saveThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.name).apply()
    }
}
