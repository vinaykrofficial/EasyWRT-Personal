import Foundation
import WidgetKit

final class EasyWrtStore {
    static let appGroup = "group.com.easywrt.app"
    private let defaults = UserDefaults.standard
    private let shared = UserDefaults(suiteName: appGroup) ?? .standard

    func loadConfig() -> RouterConfig {
        let profiles = loadProfiles()
        if let activeId = defaults.string(forKey: "active_profile"),
           let match = profiles.first(where: { $0.id == activeId }) {
            return match
        }
        return profiles.first ?? RouterConfig()
    }

    func loadProfiles() -> [RouterConfig] {
        guard let data = defaults.data(forKey: "profiles_json"),
              let list = try? JSONDecoder().decode([RouterConfig].self, from: data) else {
            return []
        }
        return list
    }

    func saveConfig(_ cfg: RouterConfig) {
        var normalized = cfg
        if normalized.id.isEmpty { normalized.id = normalized.host }
        if normalized.profileName.isEmpty { normalized.profileName = normalized.host }
        var list = loadProfiles()
        if let idx = list.firstIndex(where: { $0.id == normalized.id || $0.host == normalized.host }) {
            list[idx] = normalized
        } else {
            list.append(normalized)
        }
        if let encoded = try? JSONEncoder().encode(list) {
            defaults.set(encoded, forKey: "profiles_json")
        }
        defaults.set(normalized.id, forKey: "active_profile")
    }

    func deleteProfile(id: String) {
        let next = loadProfiles().filter { $0.id != id }
        if let encoded = try? JSONEncoder().encode(next) {
            defaults.set(encoded, forKey: "profiles_json")
        }
    }

    func clearPassword() {
        var cfg = loadConfig()
        cfg.password = ""
        saveConfig(cfg)
    }

    func loadTheme() -> ThemeMode {
        ThemeMode(rawValue: defaults.string(forKey: "theme_mode") ?? "") ?? .system
    }

    func saveTheme(_ mode: ThemeMode) {
        defaults.set(mode.rawValue, forKey: "theme_mode")
    }

    func hasSeenOnboarding() -> Bool {
        defaults.bool(forKey: "onboarding_seen")
    }

    func setOnboardingSeen(_ seen: Bool = true) {
        defaults.set(seen, forKey: "onboarding_seen")
    }

    func loadWidgetTheme() -> String {
        shared.string(forKey: "w_theme") ?? "auto"
    }

    func loadWidgetTransparency() -> Double {
        shared.double(forKey: "w_transparency")
    }

    func saveWidgetStyle(theme: String, transparency: Double) {
        shared.set(theme, forKey: "w_theme")
        shared.set(max(0, min(0.85, transparency)), forKey: "w_transparency")
        WidgetCenter.shared.reloadAllTimelines()
    }

    func pushWidgetSnapshot(_ snap: DashboardSnapshot) {
        guard snap.updatedAt != nil else { return }
        let wanPort = snap.ports.first {
            $0.device.lowercased().hasPrefix("wan") || $0.label.lowercased() == "wan"
        } ?? snap.ports.max { ($0.rxBytes + $0.txBytes) < ($1.rxBytes + $1.txBytes) }
        let rx = wanPort?.rxBytes ?? 0
        let tx = wanPort?.txBytes ?? 0
        let memUsed = max(0, snap.board.memTotal - snap.board.memFree)
        let memPct = snap.board.memTotal > 0 ? "\(memUsed * 100 / snap.board.memTotal)%" : "—"
        let online = snap.clients.filter { $0.online }
        let wifi = online.filter { $0.wireless }.count
        let wired = online.count - wifi

        shared.set(snap.board.hostname, forKey: "w_host")
        shared.set(fmtUptime(snap.board.uptimeSec), forKey: "w_uptime")
        shared.set(snap.wan.pingMs > 0 ? String(format: "%.1f ms", snap.wan.pingMs) : "", forKey: "w_ping")
        shared.set(snap.isRemote, forKey: "w_remote")
        shared.set(fmtRate(snap.downBps), forKey: "w_down")
        shared.set(fmtRate(snap.upBps), forKey: "w_up")
        shared.set(snap.adblock.running, forKey: "w_ab_active")
        shared.set(snap.adblock.blockedPct, forKey: "w_ab_pct")
        shared.set("\(fmtCount(snap.adblock.blockedQueries)) / \(fmtCount(snap.adblock.totalQueries)) queries", forKey: "w_ab_detail")
        shared.set(rx + tx > 0 ? fmtBytes(rx + tx) : "—", forKey: "w_data_total")
        shared.set(rx + tx > 0 ? "↓ \(fmtBytes(rx)) · ↑ \(fmtBytes(tx))" : "↓ — · ↑ —", forKey: "w_data_split")
        shared.set("\(online.count) online", forKey: "w_clients")
        shared.set("\(wifi) WiFi · \(wired) LAN", forKey: "w_clients_sub")
        shared.set(memPct, forKey: "w_ram")
        shared.set(String(format: "L %.2f", snap.board.load1m), forKey: "w_load")
        shared.set(snap.wan.ipv4.isEmpty ? "—" : snap.wan.ipv4, forKey: "w_wan_ip")
        shared.set(snap.wan.ispName.isEmpty ? snap.wan.proto.uppercased() : snap.wan.ispName, forKey: "w_isp")
        shared.set(Date().timeIntervalSince1970, forKey: "w_ts")
        WidgetCenter.shared.reloadAllTimelines()
    }
}
