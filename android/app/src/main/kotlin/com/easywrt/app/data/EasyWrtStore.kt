package com.easywrt.app.data

import android.content.Context
import com.easywrt.app.ui.theme.ThemeMode
import org.json.JSONArray
import org.json.JSONObject

class EasyWrtStore(context: Context) {
    private val prefs = context.getSharedPreferences("easywrt_prefs", Context.MODE_PRIVATE)

    fun loadConfig(): RouterConfig {
        val list = loadProfiles()
        val activeId = prefs.getString("active_profile", null)
        return list.firstOrNull { it.id == activeId } ?: list.firstOrNull() ?: RouterConfig(
            host = prefs.getString("host", "192.168.1.1") ?: "192.168.1.1",
            remoteHost = prefs.getString("remote_host", "") ?: "",
            username = prefs.getString("username", "root") ?: "root",
            password = SecurePrefs.decrypt(prefs.getString("password", "") ?: ""),
            useHttps = prefs.getBoolean("use_https", false),
            trustSelfSigned = prefs.getBoolean("trust_self_signed", true)
        )
    }

    fun loadProfiles(): List<RouterConfig> {
        val raw = prefs.getString("profiles_json", null)
        if (raw.isNullOrBlank()) {
            val legacyHost = prefs.getString("host", null)
            return if (!legacyHost.isNullOrBlank()) {
                listOf(
                    RouterConfig(
                        id = "default",
                        profileName = legacyHost,
                        host = legacyHost,
                        username = prefs.getString("username", "root") ?: "root",
                        password = SecurePrefs.decrypt(prefs.getString("password", "") ?: ""),
                        useHttps = prefs.getBoolean("use_https", false),
                        trustSelfSigned = prefs.getBoolean("trust_self_signed", true)
                    )
                )
            } else emptyList()
        }
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        RouterConfig(
                            id = o.optString("id", "p$i"),
                            profileName = o.optString("name", o.optString("host")),
                            host = o.optString("host"),
                            remoteHost = o.optString("remoteHost", ""),
                            username = o.optString("username", "root"),
                            password = SecurePrefs.decrypt(o.optString("password", "")),
                            useHttps = o.optBoolean("https", false),
                            trustSelfSigned = o.optBoolean("trustSelf", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveConfig(cfg: RouterConfig) {
        val current = loadProfiles().toMutableList()
        val id = cfg.id.ifBlank { cfg.host.ifBlank { "default" } }
        val normalized = cfg.copy(id = id, profileName = cfg.profileName.ifBlank { cfg.host })
        val idx = current.indexOfFirst { it.id == id || it.host == cfg.host }
        if (idx >= 0) current[idx] = normalized else current.add(normalized)
        saveProfiles(current)
        prefs.edit()
            .putString("active_profile", id)
            .putString("host", normalized.host)
            .putString("remote_host", normalized.remoteHost)
            .putString("username", normalized.username)
            .putString("password", SecurePrefs.encrypt(normalized.password))
            .putBoolean("use_https", normalized.useHttps)
            .putBoolean("trust_self_signed", normalized.trustSelfSigned)
            .apply()
    }

    fun deleteProfile(id: String) {
        val next = loadProfiles().filterNot { it.id == id }
        saveProfiles(next)
    }

    private fun saveProfiles(list: List<RouterConfig>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.profileName)
                    .put("host", p.host)
                    .put("remoteHost", p.remoteHost)
                    .put("username", p.username)
                    .put("password", SecurePrefs.encrypt(p.password))
                    .put("https", p.useHttps)
                    .put("trustSelf", p.trustSelfSigned)
            )
        }
        prefs.edit().putString("profiles_json", arr.toString()).apply()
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

    fun loadFontName(): String = prefs.getString("app_font", "System")?.ifBlank { "System" } ?: "System"
    fun saveFontName(name: String) {
        prefs.edit().putString("app_font", name.trim().ifBlank { "System" }).apply()
    }

    fun isAppLockEnabled(): Boolean = prefs.getBoolean("app_lock", false)
    fun setAppLockEnabled(enabled: Boolean) { prefs.edit().putBoolean("app_lock", enabled).apply() }

    fun isAlertsEnabled(): Boolean = prefs.getBoolean("alerts_enabled", false)
    fun setAlertsEnabled(enabled: Boolean) { prefs.edit().putBoolean("alerts_enabled", enabled).apply() }

    fun hasSeenOnboarding(): Boolean = prefs.getBoolean("onboarding_seen", false)
    fun setOnboardingSeen(seen: Boolean = true) { prefs.edit().putBoolean("onboarding_seen", seen).apply() }

    fun loadSpeedHistory(): List<SpeedTestResult> {
        val raw = prefs.getString("speed_history", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(SpeedTestResult(o.optLong("t"), o.optDouble("mbps"), o.optString("srv", "Cloudflare")))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addSpeedResult(res: SpeedTestResult) {
        val next = (listOf(res) + loadSpeedHistory()).take(15)
        val arr = JSONArray()
        next.forEach { r ->
            arr.put(JSONObject().put("t", r.timeMs).put("mbps", r.downMbps).put("srv", r.server))
        }
        prefs.edit().putString("speed_history", arr.toString()).apply()
    }
}
