import WidgetKit
import SwiftUI

private let appGroup = "group.com.easywrt.app"

struct EasyWRTEntry: TimelineEntry {
    let date: Date
    let host: String
    let uptime: String
    let ping: String
    let isRemote: Bool
    let down: String
    let up: String
    let abActive: Bool
    let abPct: Int
    let abDetail: String
    let dataSplit: String
    let dataTotal: String
    let clients: String
    let clientsSub: String
    let ram: String
    let load: String
    let wanIp: String
    let isp: String
    let themePref: String
    let transparency: Double
}

struct EasyWRTProvider: TimelineProvider {
    func placeholder(in context: Context) -> EasyWRTEntry { sample }
    func getSnapshot(in context: Context, completion: @escaping (EasyWRTEntry) -> Void) { completion(loadEntry()) }
    func getTimeline(in context: Context, completion: @escaping (Timeline<EasyWRTEntry>) -> Void) {
        let next = Calendar.current.date(byAdding: .minute, value: 15, to: Date()) ?? Date().addingTimeInterval(900)
        completion(Timeline(entries: [loadEntry()], policy: .after(next)))
    }

    private var sample: EasyWRTEntry {
        EasyWRTEntry(
            date: Date(), host: "EasyWRT", uptime: "3d 2h", ping: "4.2 ms", isRemote: false,
            down: "14.5 Mbps", up: "3.3 Mbps", abActive: true, abPct: 63,
            abDetail: "46K / 73K queries", dataSplit: "↓ 18.9 GB · ↑ 6.8 GB",
            dataTotal: "25.7 GB", clients: "12 online", clientsSub: "8 WiFi · 4 LAN",
            ram: "54%", load: "L 0.24", wanIp: "10.17.155.125", isp: "PPPOE",
            themePref: "auto", transparency: 0
        )
    }

    private func loadEntry() -> EasyWRTEntry {
        let d = UserDefaults(suiteName: appGroup) ?? .standard
        return EasyWRTEntry(
            date: Date(),
            host: d.string(forKey: "w_host") ?? "EasyWRT",
            uptime: d.string(forKey: "w_uptime") ?? "",
            ping: d.string(forKey: "w_ping") ?? "",
            isRemote: d.bool(forKey: "w_remote"),
            down: d.string(forKey: "w_down") ?? "0 bps",
            up: d.string(forKey: "w_up") ?? "0 bps",
            abActive: d.bool(forKey: "w_ab_active"),
            abPct: d.integer(forKey: "w_ab_pct"),
            abDetail: d.string(forKey: "w_ab_detail") ?? "Open app to sync",
            dataSplit: d.string(forKey: "w_data_split") ?? "↓ — · ↑ —",
            dataTotal: d.string(forKey: "w_data_total") ?? "—",
            clients: d.string(forKey: "w_clients") ?? "0 online",
            clientsSub: d.string(forKey: "w_clients_sub") ?? "",
            ram: d.string(forKey: "w_ram") ?? "—",
            load: d.string(forKey: "w_load") ?? "",
            wanIp: d.string(forKey: "w_wan_ip") ?? "—",
            isp: d.string(forKey: "w_isp") ?? "",
            themePref: d.string(forKey: "w_theme") ?? "auto",
            transparency: d.double(forKey: "w_transparency")
        )
    }
}

struct EasyWRTWidgetView: View {
    @Environment(\.colorScheme) private var scheme
    @Environment(\.widgetFamily) private var family
    let entry: EasyWRTEntry

    private var isDark: Bool {
        switch entry.themePref {
        case "dark": return true
        case "light": return false
        default: return scheme == .dark
        }
    }
    private var opacity: Double { max(0.15, 1.0 - entry.transparency) }
    private var bg: Color {
        (isDark ? Color(red: 0.07, green: 0.09, blue: 0.11) : .white).opacity(opacity)
    }
    private var text1: Color { isDark ? .white : Color(red: 0.04, green: 0.07, blue: 0.13) }
    private var text2: Color { isDark ? Color(white: 0.78) : Color(white: 0.28) }
    private var blue: Color { isDark ? Color(red: 0.35, green: 0.66, blue: 1.0) : Color(red: 0.0, green: 0.37, blue: 0.86) }
    private var green: Color { isDark ? Color(red: 0.20, green: 0.83, blue: 0.60) : Color(red: 0.02, green: 0.50, blue: 0.35) }
    private var red: Color { isDark ? Color(red: 0.97, green: 0.44, blue: 0.44) : Color(red: 0.86, green: 0.15, blue: 0.15) }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 6) {
                Circle().fill(green).frame(width: 7, height: 7)
                Text(entry.host).font(.caption.weight(.bold)).foregroundColor(text1).lineLimit(1)
                if !entry.uptime.isEmpty {
                    Text(entry.uptime).font(.system(size: 10)).foregroundColor(text2)
                }
                if !entry.ping.isEmpty {
                    Text(entry.ping).font(.system(size: 10, weight: .semibold)).foregroundColor(green)
                }
                if entry.isRemote {
                    Text("TS").font(.system(size: 9, weight: .bold)).foregroundColor(blue)
                        .padding(.horizontal, 4).padding(.vertical, 1)
                        .background(blue.opacity(0.16)).cornerRadius(4)
                }
                Spacer()
            }

            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 1) {
                    Text("↓ Download").font(.system(size: 10)).foregroundColor(green)
                    Text(entry.down).font(.headline.weight(.bold)).foregroundColor(text1).lineLimit(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                Divider().frame(height: 28)
                VStack(alignment: .leading, spacing: 1) {
                    Text("↑ Upload").font(.system(size: 10)).foregroundColor(red)
                    Text(entry.up).font(.headline.weight(.bold)).foregroundColor(text1).lineLimit(1)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }

            if family == .systemLarge {
                Divider()
                HStack {
                    Text("Adblock").font(.caption.weight(.semibold)).foregroundColor(text1)
                    Spacer()
                    Text(entry.abActive ? "\(entry.abPct)% blocked" : "Paused")
                        .font(.caption.weight(.bold)).foregroundColor(blue)
                }
                Text(entry.abDetail).font(.system(size: 10)).foregroundColor(text2)
                Divider()
                HStack {
                    Text("Data").font(.system(size: 11)).foregroundColor(text2)
                    Text(entry.dataSplit).font(.system(size: 10)).foregroundColor(text2)
                    Spacer()
                    Text(entry.dataTotal).font(.caption.weight(.bold)).foregroundColor(text1)
                }
                Divider()
                HStack {
                    metric("Clients", entry.clients, entry.clientsSub)
                    metric("Memory", entry.ram, entry.load)
                    metric("WAN IP", entry.wanIp, entry.isp)
                }
            } else {
                HStack {
                    Text("Adblock \(entry.abPct)%").font(.system(size: 10, weight: .semibold)).foregroundColor(blue)
                    Spacer()
                    Text(entry.clients).font(.system(size: 10)).foregroundColor(text2)
                    Text("·").foregroundColor(text2)
                    Text(entry.dataTotal).font(.system(size: 10, weight: .semibold)).foregroundColor(text1)
                }
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(bg)
    }

    private func metric(_ label: String, _ value: String, _ sub: String) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(label).font(.system(size: 9)).foregroundColor(text2)
            Text(value).font(.caption.weight(.bold)).foregroundColor(text1).lineLimit(1)
            Text(sub).font(.system(size: 9)).foregroundColor(text2).lineLimit(1)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

@main
struct EasyWRTWidget: Widget {
    let kind = "EasyWRTWidget"
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: EasyWRTProvider()) { entry in
            EasyWRTWidgetView(entry: entry)
        }
        .configurationDisplayName("EasyWRT")
        .description("Live router speeds, Adblock stats, data usage, and clients.")
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}
