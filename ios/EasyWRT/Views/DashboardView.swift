import SwiftUI

struct DashboardView: View {
    @Environment(\.palette) private var p
    let snap: DashboardSnapshot
    let onToggleAdblock: () -> Void
    let onRefresh: () -> Void

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                // Hero live speeds
                card {
                    HStack(spacing: 0) {
                        VStack(alignment: .leading, spacing: 4) {
                            Label("Download", systemImage: "arrow.down")
                                .font(.caption.weight(.medium))
                                .foregroundColor(p.green)
                            Text(fmtRate(snap.downBps))
                                .font(.title2.weight(.bold))
                                .foregroundColor(p.text1)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)

                        Divider().frame(height: 36).background(p.border)

                        VStack(alignment: .leading, spacing: 4) {
                            Label("Upload", systemImage: "arrow.up")
                                .font(.caption.weight(.medium))
                                .foregroundColor(p.red)
                            Text(fmtRate(snap.upBps))
                                .font(.title2.weight(.bold))
                                .foregroundColor(p.text1)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.leading, 14)
                    }
                    Divider().background(p.border).padding(.vertical, 10)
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
                                        Circle()
                                            .fill(port.up ? p.green : p.text3.opacity(0.4))
                                            .frame(width: 8, height: 8)
                                        Text(port.device).font(.caption.weight(.semibold)).foregroundColor(p.text1)
                                        Text(port.up ? (port.speedMbps >= 1000 ? "\(port.speedMbps / 1000)G" : "\(port.speedMbps)M") : "—")
                                            .font(.caption2).foregroundColor(p.text2)
                                        Text("↓\(fmtBytes(port.rxBytes))").font(.system(size: 9)).foregroundColor(p.green)
                                        Text("↑\(fmtBytes(port.txBytes))").font(.system(size: 9)).foregroundColor(p.red)
                                    }
                                    .frame(width: 72)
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
                            HStack {
                                Text(app.name).font(.subheadline).foregroundColor(p.text1)
                                Spacer()
                                Text(app.sharePct > 0 ? "\(app.sharePct)%" : fmtCount(app.count))
                                    .font(.caption.weight(.semibold)).foregroundColor(p.blue)
                            }
                            .padding(.vertical, 4)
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
    }

    private func metric(_ label: String, _ value: String) -> some View {
        VStack(spacing: 2) {
            Text(value).font(.subheadline.weight(.bold)).foregroundColor(p.text1)
            Text(label).font(.caption2).foregroundColor(p.text3)
        }
        .frame(maxWidth: .infinity)
    }

    private func card<Content: View>(@ViewBuilder _ content: () -> Content) -> some View {
        VStack(spacing: 0, content: content)
            .padding(14)
            .background(p.surface)
            .cornerRadius(16)
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(p.border, lineWidth: 0.8))
    }
}
