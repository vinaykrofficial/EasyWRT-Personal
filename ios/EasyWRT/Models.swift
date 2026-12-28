import Foundation

struct RouterConfig: Codable, Identifiable, Equatable {
    var id: String = "default"
    var profileName: String = "Home Router"
    var host: String = "192.168.1.1"
    var remoteHost: String = ""
    var username: String = "root"
    var password: String = ""
    var useHttps: Bool = false
    var trustSelfSigned: Bool = true

    func url(for targetHost: String) -> URL? {
        var clean = targetHost.trimmingCharacters(in: .whitespacesAndNewlines)
        clean = clean.replacingOccurrences(of: "https://", with: "")
        clean = clean.replacingOccurrences(of: "http://", with: "")
        if clean.hasSuffix("/") { clean.removeLast() }
        let scheme = useHttps ? "https" : "http"
        return URL(string: "\(scheme)://\(clean)/ubus")
    }
}

struct BoardInfo: Equatable {
    var hostname: String = "Router"
    var model: String = ""
    var release: String = ""
    var kernel: String = ""
    var uptimeSec: Int64 = 0
    var memTotal: Int64 = 0
    var memFree: Int64 = 0
    var rootTotal: Int64 = 0
    var rootFree: Int64 = 0
    var load1m: Double = 0
}

struct WanInfo: Equatable {
    var iface: String = "wan"
    var device: String = ""
    var proto: String = ""
    var ipv4: String = ""
    var gateway: String = ""
    var up: Bool = false
    var uptimeSec: Int64 = 0
    var ispName: String = ""
    var pingMs: Double = 0
}

struct NetInterfaceInfo: Identifiable, Equatable {
    var id: String { name }
    var name: String
    var device: String
    var proto: String
    var ipv4: String
    var up: Bool
    var uptimeSec: Int64
}

struct WifiIface: Identifiable, Equatable {
    var id: String { section.isEmpty ? ifname : section }
    var section: String = ""
    var radio: String = ""
    var ifname: String = ""
    var ssid: String = ""
    var band: String = ""
    var channel: Int = 0
    var up: Bool = false
    var disabled: Bool = false
    var encryption: String = ""
    var clientsCount: Int = 0
}

struct PortInfo: Identifiable, Equatable {
    var id: String { device }
    var device: String = ""
    var label: String = ""
    var up: Bool = false
    var speedMbps: Int = 0
    var rxBytes: Int64 = 0
    var txBytes: Int64 = 0
}

struct ClientInfo: Identifiable, Equatable {
    var id: String { mac.isEmpty ? ip : mac }
    var name: String = ""
    var ip: String = ""
    var mac: String = ""
    var online: Bool = true
    var wireless: Bool = false
    var ssid: String = ""
    var signalDbm: Int = 0
    var downBps: Double = 0
    var upBps: Double = 0
}

struct AdblockInfo: Equatable {
    var installed: Bool = false
    var running: Bool = false
    var version: String = ""
    var totalQueries: Int64 = 0
    var blockedQueries: Int64 = 0
    var blockedPct: Int = 0
    var blocklistEntries: Int64 = 0
    var lists: [AdblockListItem] = []
}

struct AdblockListItem: Identifiable, Equatable {
    var id: String { name }
    var name: String
    var entries: Int64
    var ok: Bool
}

struct SqmInfo: Equatable {
    var installed: Bool = false
    var enabled: Bool = false
    var downloadKbps: Int = 0
    var uploadKbps: Int = 0
    var iface: String = "wan"
}

struct TopAppItem: Identifiable, Equatable {
    var id: String { name }
    var name: String
    var count: Int64
    var sharePct: Int
}

struct AirViewAp: Identifiable, Equatable {
    var id: String { "\(bssid)-\(channel)" }
    var ssid: String
    var bssid: String
    var channel: Int
    var signalDbm: Int
    var encryption: String
}

struct ConntrackFlow: Identifiable, Equatable {
    var id: String { "\(proto)-\(src)-\(dst)-\(dstPort)" }
    var proto: String
    var src: String
    var dst: String
    var dstPort: Int
    var bytes: Int64
}

struct MwanMember: Identifiable, Equatable {
    var id: String { name }
    var name: String
    var online: Bool
    var tracking: String
}

struct PackageItem: Identifiable, Equatable {
    var id: String { name }
    var name: String
    var version: String
}

struct DataMapCountry: Identifiable, Equatable {
    var id: String { code }
    var code: String
    var name: String
    var sharePct: Double
}

struct DataMapProbe: Identifiable, Equatable {
    var id: String { domain }
    var domain: String
    var country: String
    var ms: Double?
    var method: String
}

struct DataMapSnapshot {
    var countries: [DataMapCountry] = []
    var carriers: [(String, Int)] = []
    var probes: [DataMapProbe] = []
}

struct DashboardSnapshot: Equatable {
    var updatedAt: Date? = nil
    var board = BoardInfo()
    var wan = WanInfo()
    var interfaces: [NetInterfaceInfo] = []
    var wifiIfaces: [WifiIface] = []
    var ports: [PortInfo] = []
    var clients: [ClientInfo] = []
    var adblock = AdblockInfo()
    var sqm = SqmInfo()
    var topApps: [TopAppItem] = []
    var downBps: Double = 0
    var upBps: Double = 0
    var isRemote: Bool = false

    static func == (lhs: DashboardSnapshot, rhs: DashboardSnapshot) -> Bool {
        lhs.updatedAt == rhs.updatedAt &&
        lhs.board == rhs.board &&
        lhs.wan == rhs.wan &&
        lhs.downBps == rhs.downBps &&
        lhs.upBps == rhs.upBps &&
        lhs.isRemote == rhs.isRemote
    }
}

struct ThroughputPoint: Identifiable {
    let id = UUID()
    let time: Date
    let downBps: Double
    let upBps: Double
}

enum NativeTool: String, Identifiable, CaseIterable {
    case wifi, airview, interfaces, mwan, sqm, adblock, vpn, dhcp, firewall, packages, logs, systemAdmin, dataMap
    var id: String { rawValue }
    var title: String {
        switch self {
        case .wifi: return "WiFi & SSIDs"
        case .airview: return "AirView Scan"
        case .interfaces: return "Interfaces"
        case .mwan: return "MultiWAN (mwan3)"
        case .sqm: return "SQM / QoS"
        case .adblock: return "Adblock-lean-plus"
        case .vpn: return "VPN Status"
        case .dhcp: return "DHCP & Leases"
        case .firewall: return "Firewall"
        case .packages: return "Software & Packages"
        case .logs: return "System Logs"
        case .systemAdmin: return "System Admin"
        case .dataMap: return "Data Map"
        }
    }
}

enum ThemeMode: String, CaseIterable, Identifiable {
    case system = "System"
    case light = "Light"
    case dark = "Dark"
    case amoled = "AMOLED"
    var id: String { rawValue }
}

func fmtBytes(_ bytes: Int64) -> String {
    let b = Double(max(0, bytes))
    if b >= 1_073_741_824 { return String(format: "%.2f GB", b / 1_073_741_824) }
    if b >= 1_048_576 { return String(format: "%.1f MB", b / 1_048_576) }
    if b >= 1_024 { return String(format: "%.0f KB", b / 1_024) }
    return "\(max(0, bytes)) B"
}

func fmtRate(_ bps: Double) -> String {
    let v = max(0, bps)
    if v >= 1_000_000_000 { return String(format: "%.2f Gbps", v / 1_000_000_000) }
    if v >= 1_000_000 { return String(format: "%.1f Mbps", v / 1_000_000) }
    if v >= 1_000 { return String(format: "%.0f Kbps", v / 1_000) }
    return String(format: "%.0f bps", v)
}

func fmtUptime(_ seconds: Int64) -> String {
    let s = max(0, seconds)
    let d = s / 86_400
    let h = (s % 86_400) / 3_600
    let m = (s % 3_600) / 60
    if d > 0 { return "\(d)d \(h)h" }
    if h > 0 { return "\(h)h \(m)m" }
    return "\(m)m"
}

func fmtCount(_ n: Int64) -> String {
    if n >= 1_000_000 { return String(format: "%.1fM", Double(n) / 1_000_000) }
    if n >= 1_000 { return "\(n / 1_000)K" }
    return "\(n)"
}
