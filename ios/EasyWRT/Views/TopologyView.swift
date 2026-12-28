import SwiftUI

struct TopologyView: View {
    @Environment(\.palette) private var p
    let snap: DashboardSnapshot

    private var wifiGroups: [(ssid: String, clients: [ClientInfo])] {
        let grouped = Dictionary(grouping: snap.clients.filter { $0.wireless }) {
            $0.ssid.isEmpty ? "WiFi" : $0.ssid
        }
        return grouped.map { ($0.key, $0.value) }.sorted { $0.ssid < $1.ssid }
    }

    private var wiredClients: [ClientInfo] {
        snap.clients.filter { !$0.wireless }
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                nodeCard(
                    icon: "globe",
                    title: snap.wan.ispName.isEmpty ? "Internet" : snap.wan.ispName,
                    subtitle: "\(snap.wan.ipv4.isEmpty ? "—" : snap.wan.ipv4) · \(snap.wan.proto.uppercased())",
                    status: snap.wan.up ? p.green : p.red
                )
                connector()
                nodeCard(
                    icon: "wifi.router",
                    title: snap.board.hostname,
                    subtitle: "\(snap.board.model.isEmpty ? "OpenWrt" : snap.board.model) · \(fmtUptime(snap.board.uptimeSec))",
                    status: p.green
                )

                ForEach(wifiGroups, id: \.ssid) { group in
                    connector()
                    groupCard(
                        icon: "wifi",
                        title: group.ssid,
                        count: group.clients.count,
                        clients: group.clients
                    )
                }

                if !wiredClients.isEmpty {
                    connector()
                    groupCard(
                        icon: "cable.connector",
                        title: "Wired LAN",
                        count: wiredClients.count,
                        clients: wiredClients
                    )
                }
            }
            .padding(16)
        }
        .background(p.bg.ignoresSafeArea())
    }

    private func connector() -> some View {
        Rectangle()
            .fill(p.border)
            .frame(width: 2, height: 22)
    }

    private func nodeCard(icon: String, title: String, subtitle: String, status: Color) -> some View {
        HStack(spacing: 12) {
            ZStack {
                RoundedRectangle(cornerRadius: 12)
                    .fill(p.blue.opacity(0.12))
                    .frame(width: 42, height: 42)
                Image(systemName: icon)
                    .foregroundColor(p.blue)
                    .font(.system(size: 18, weight: .semibold))
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                Text(subtitle).font(.caption).foregroundColor(p.text2).lineLimit(1)
            }
            Spacer()
            Circle().fill(status).frame(width: 8, height: 8)
        }
        .padding(14)
        .background(p.surface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(p.border, lineWidth: 0.8))
    }

    private func groupCard(icon: String, title: String, count: Int, clients: [ClientInfo]) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                Image(systemName: icon).foregroundColor(p.blue)
                Text(title).font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                Spacer()
                Text("\(count)").font(.caption.weight(.bold)).foregroundColor(p.blue)
                    .padding(.horizontal, 8).padding(.vertical, 2)
                    .background(p.blue.opacity(0.12)).cornerRadius(999)
            }
            Divider().background(p.border)
            ForEach(clients.prefix(8)) { cl in
                HStack {
                    Text(cl.name).font(.caption).foregroundColor(p.text1).lineLimit(1)
                    Spacer()
                    if cl.wireless && cl.signalDbm != 0 {
                        Text("\(cl.signalDbm) dBm").font(.caption2).foregroundColor(signalColor(cl.signalDbm))
                    }
                    Text(cl.ip).font(.caption2).foregroundColor(p.text3)
                }
            }
            if clients.count > 8 {
                Text("+\(clients.count - 8) more").font(.caption2).foregroundColor(p.text3)
            }
        }
        .padding(14)
        .background(p.surface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(p.border, lineWidth: 0.8))
    }

    private func signalColor(_ dbm: Int) -> Color {
        if dbm >= -55 { return p.green }
        if dbm >= -68 { return p.blue }
        if dbm >= -78 { return p.amber }
        return p.red
    }
}
