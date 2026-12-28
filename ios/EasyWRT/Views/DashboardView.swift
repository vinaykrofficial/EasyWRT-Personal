import SwiftUI

struct DashboardView: View {
    @Environment(\.palette) private var p
    let snap: DashboardSnapshot
    let client: UbusClient
    let onToggleAdblock: () -> Void
    let onRefresh: () -> Void

    private var wifiClients: [ClientInfo] { snap.clients.filter { $0.wireless } }
    private var excCount: Int { wifiClients.filter { $0.signalDbm >= -55 }.count }
    private var goodCount: Int { wifiClients.filter { $0.signalDbm < -55 && $0.signalDbm >= -68 }.count }
    private var fairCount: Int { wifiClients.filter { $0.signalDbm < -68 && $0.signalDbm >= -78 }.count }
    private var weakCount: Int { wifiClients.filter { $0.signalDbm < -78 }.count }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    // Hero live speeds with subtle green/red activity tint
                    card {
                        HStack(spacing: 10) {
                            VStack(alignment: .leading, spacing: 4) {
                                Label("Download", systemImage: "arrow.down")
                                    .font(.caption.weight(.medium))
                                    .foregroundColor(p.green)
                                Text(fmtRate(snap.downBps))
                                    .font(.title2.weight(.bold))
                                    .foregroundColor(snap.downBps > 5_000 ? p.green : p.text1)
                            }
                            .padding(10)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(snap.downBps > 5_000 ? p.green.opacity(0.10) : .clear)
                            .cornerRadius(12)

                            VStack(alignment: .leading, spacing: 4) {
                                Label("Upload", systemImage: "arrow.up")
                                    .font(.caption.weight(.medium))
                                    .foregroundColor(p.red)
                                Text(fmtRate(snap.upBps))
                                    .font(.title2.weight(.bold))
                                    .foregroundColor(snap.upBps > 5_000 ? p.red : p.text1)
                            }
                            .padding(10)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(snap.upBps > 5_000 ? p.red.opacity(0.10) : .clear)
                            .cornerRadius(12)
                        }
                        Divider().background(p.border).padding(.vertical, 8)
                        HStack {
                            Label(snap.wan.ispName.isEmpty ? "WAN" : snap.wan.ispName, systemImage: "network")
                                .font(.caption).foregroundColor(p.text2)
                            Spacer()
                            if snap.wan.pingMs > 0 {
                                Text(String(format: "%.1f ms", snap.wan.pingMs))
                                    .font(.caption.weight(.semibold))
                                    .foregroundColor(p.green)
                            }
                            Text(snap.wan.ipv4.isEmpty ? "—" : snap.wan.ipv4)
                                .font(.caption.weight(.medium))
                                .foregroundColor(p.text1)
                        }
                    }

                    // Active WiFi channels + AirView link
                    if !snap.wifiIfaces.isEmpty {
                        card {
                            HStack {
                                Text("Active channels").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                                Spacer()
                                NavigationLink {
                                    AirViewView(snap: snap, client: client)
                                } label: {
                                    Text("AirView ›").font(.caption.weight(.semibold)).foregroundColor(p.blue)
                                }
                            }
                            .padding(.bottom, 6)
                            ForEach(snap.wifiIfaces) { iface in
                                HStack {
                                    Text("\(iface.band.uppercased()) · \(iface.ssid.isEmpty ? iface.ifname : iface.ssid)")
                                        .font(.caption).foregroundColor(p.text1)
                                    Spacer()
                                    Text("Ch \(iface.channel) · \(iface.clientsCount) clients")
                                        .font(.caption2.weight(.medium)).foregroundColor(p.green)
                                }
                                .padding(.vertical, 3)
                            }
                        }
                    }

                    // WiFi signal strength distribution
                    if !wifiClients.isEmpty {
                        card {
                            Text("WiFi signal strength (\(wifiClients.count))")
                                .font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                                .padding(.bottom, 8)
                            let tot = max(1, wifiClients.count)
                            GeometryReader { geo in
                                HStack(spacing: 2) {
                                    if excCount > 0 { Capsule().fill(p.green).frame(width: geo.size.width * CGFloat(excCount) / CGFloat(tot)) }
                                    if goodCount > 0 { Capsule().fill(p.blue).frame(width: geo.size.width * CGFloat(goodCount) / CGFloat(tot)) }
                                    if fairCount > 0 { Capsule().fill(p.amber).frame(width: geo.size.width * CGFloat(fairCount) / CGFloat(tot)) }
                                    if weakCount > 0 { Capsule().fill(p.red).frame(width: geo.size.width * CGFloat(weakCount) / CGFloat(tot)) }
                                }
                            }
                            .frame(height: 7)
                            HStack {
                                sigStat("Excellent", excCount, p.green)
                                sigStat("Good", goodCount, p.blue)
                                sigStat("Fair", fairCount, p.amber)
                                sigStat("Weak", weakCount, p.red)
                            }
                            .padding(.top, 8)
                        }
                    }

                    // Adblock card
                    if snap.adblock.installed {
                        card {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Adblock").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                                    Text("\(fmtCount(snap.adblock.blockedQueries)) / \(fmtCount(snap.adblock.totalQueries)) queries · \(fmtCount(snap.adblock.blocklistEntries)) rules")
                                        .font(.caption2).foregroundColor(p.text3)
                                }
                                Spacer()
                                Text(snap.adblock.running ? "\(snap.adblock.blockedPct)%" : "Paused")
                                    .font(.subheadline.weight(.bold))
                                    .foregroundColor(snap.adblock.running ? p.blue : p.amber)
                                Button(action: onToggleAdblock) {
                                    Text(snap.adblock.running ? "Pause" : "Resume")
                                        .font(.caption.weight(.semibold))
                                        .foregroundColor(p.blue)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 5)
                                        .background(p.blue.opacity(0.12))
                                        .cornerRadius(999)
                                }
                            }
                            GeometryReader { geo in
                                ZStack(alignment: .leading) {
                                    Capsule().fill(p.surfaceAlt)
                                    Capsule().fill(p.blue)
                                        .frame(width: geo.size.width * CGFloat(max(0, min(100, snap.adblock.blockedPct))) / 100)
                                }
                            }
                            .frame(height: 5)
                            .padding(.top, 8)
                        }
                    }

                    // Ports
                    if !snap.ports.isEmpty {
                        card {
                            Text("Ports").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                                .frame(maxWidth: .infinity, alignment: .leading)
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 10) {
                                    ForEach(snap.ports) { port in
                                        VStack(spacing: 4) {
                                            HStack(spacing: 4) {
                                                Circle().fill(port.up ? p.green : p.text3.opacity(0.35)).frame(width: 6, height: 6)
                                                Circle().fill(port.up ? p.amber : p.text3.opacity(0.2)).frame(width: 6, height: 6)
                                            }
                                            Image(systemName: "rectangle.connected.to.line.below")
                                                .font(.system(size: 18))
                                                .foregroundColor(port.up ? p.text1 : p.text3)
                                            Text(port.device).font(.caption.weight(.semibold)).foregroundColor(p.text1)
                                            Text(port.up ? (port.speedMbps >= 1000 ? "\(port.speedMbps / 1000)G" : "\(port.speedMbps)M") : "—")
                                                .font(.caption2).foregroundColor(p.text2)
                                            Text("↓\(fmtBytes(port.rxBytes))").font(.system(size: 9)).foregroundColor(p.green)
                                            Text("↑\(fmtBytes(port.txBytes))").font(.system(size: 9)).foregroundColor(p.red)
                                        }
                                        .frame(width: 76)
                                        .padding(.vertical, 8)
                                        .background(p.surfaceAlt)
                                        .cornerRadius(12)
                                    }
                                }
                            }
                            .padding(.top, 8)
                        }
                    }

                    // Top Apps
                    if !snap.topApps.isEmpty {
                        card {
                            Text("Top Apps").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(.bottom, 6)
                            ForEach(snap.topApps) { app in
                                VStack(spacing: 4) {
                                    HStack {
                                        Text(app.name).font(.subheadline.weight(.medium)).foregroundColor(p.text1)
                                        Spacer()
                                        Text(app.sharePct > 0 ? "\(app.sharePct)%" : fmtCount(app.count))
                                            .font(.caption.weight(.semibold)).foregroundColor(p.blue)
                                    }
                                    GeometryReader { geo in
                                        ZStack(alignment: .leading) {
                                            Capsule().fill(p.surfaceAlt)
                                            Capsule().fill(p.blue.opacity(0.85))
                                                .frame(width: geo.size.width * CGFloat(max(4, min(100, app.sharePct))) / 100)
                                        }
                                    }
                                    .frame(height: 4)
                                }
                                .padding(.vertical, 3)
                            }
                        }
                    }

                    // Data Map entry card
                    NavigationLink {
                        DataMapView(client: client)
                    } label: {
                        card {
                            HStack(spacing: 12) {
                                ZStack {
                                    Circle().fill(p.blue.opacity(0.12)).frame(width: 44, height: 44)
                                    Image(systemName: "globe.americas.fill").font(.title3).foregroundColor(p.blue)
                                }
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Data Map").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                                    Text("Where your data goes · countries & latency").font(.caption2).foregroundColor(p.text2)
                                }
                                Spacer()
                                Text("Open ›").font(.caption.weight(.semibold)).foregroundColor(p.blue)
                            }
                        }
                    }

                    // Router health
                    card {
                        Text("Router health").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.bottom, 8)
                        let memUsed = max(0, snap.board.memTotal - snap.board.memFree)
                        let memPct = snap.board.memTotal > 0 ? Int(memUsed * 100 / snap.board.memTotal) : 0
                        HStack {
                            metric("Memory", "\(memPct)%")
                            metric("Load", String(format: "%.2f", snap.board.load1m))
                            metric("Uptime", fmtUptime(snap.board.uptimeSec))
                            metric("Clients", "\(snap.clients.count)")
                        }
                    }
                }
                .padding(16)
            }
            .background(p.bg.ignoresSafeArea())
            .refreshable { onRefresh() }
            .navigationBarHidden(true)
        }
    }

    private func sigStat(_ label: String, _ count: Int, _ color: Color) -> some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(label).font(.system(size: 10)).foregroundColor(p.text3)
            Text("\(count)").font(.caption.weight(.bold)).foregroundColor(color)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func metric(_ label: String, _ value: String) -> some View {
        VStack(spacing: 2) {
            Text(value).font(.subheadline.weight(.bold)).foregroundColor(p.text1)
            Text(label).font(.caption2).foregroundColor(p.text3)
        }
        .frame(maxWidth: .infinity)
    }

    private func card<Content: View>(@ViewBuilder _ content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 0, content: content)
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(p.surface)
            .cornerRadius(16)
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(p.border, lineWidth: 0.8))
    }
}
