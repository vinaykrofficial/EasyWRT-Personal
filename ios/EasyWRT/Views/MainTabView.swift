import SwiftUI

struct MainTabView: View {
    @Environment(\.palette) private var p
    let client: UbusClient
    let store: EasyWrtStore
    @Binding var themeMode: ThemeMode
    let onThemeChange: (ThemeMode) -> Void
    let onLogout: () -> Void

    @State private var tab = 0
    @State private var snap = DashboardSnapshot()
    @State private var history: [ThroughputPoint] = []
    @State private var flows: [ConntrackFlow] = []

    var body: some View {
        ZStack {
            if snap.updatedAt == nil {
                ConnectingView(routerLabel: client.config.profileName, isRemote: false)
            } else {
                VStack(spacing: 0) {
                    // Clean top bar
                    HStack {
                        HStack(spacing: 8) {
                            Image(systemName: "wifi.router").foregroundColor(p.blue)
                            Text(snap.board.hostname)
                                .font(.headline.weight(.semibold))
                                .foregroundColor(p.text1)
                            if snap.isRemote {
                                Text("TS")
                                    .font(.caption2.weight(.bold))
                                    .foregroundColor(p.blue)
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(p.blue.opacity(0.14))
                                    .cornerRadius(6)
                            }
                        }
                        Spacer()
                        Button { Task { await refresh() } } label: {
                            Image(systemName: "arrow.clockwise").foregroundColor(p.text2)
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .background(p.surface.opacity(0.92))
                    .overlay(Divider().background(p.border), alignment: .bottom)

                    Group {
                        switch tab {
                        case 0:
                            DashboardView(
                                snap: snap,
                                client: client,
                                onToggleAdblock: {
                                    Task {
                                        await client.runAdblockAction(snap.adblock.running ? "pause" : "resume")
                                        await refresh()
                                    }
                                },
                                onRefresh: { Task { await refresh() } }
                            )
                        case 1:
                            TopologyView(snap: snap)
                        case 2:
                            ClientsView(
                                clients: snap.clients,
                                onWake: { cl in Task { await client.wakeOnLan(mac: cl.mac) } },
                                onStaticLease: { cl in Task { await client.addStaticLease(name: cl.name, mac: cl.mac, ip: cl.ip) } },
                                onDisconnect: { cl in
                                    let ifs = snap.wifiIfaces.filter { !$0.ifname.isEmpty }.map { $0.ifname }
                                    Task { await client.disconnectWifiClient(mac: cl.mac, ifnames: ifs); await refresh() }
                                },
                                onBlock: { cl in Task { await client.blockClientMac(name: cl.name, mac: cl.mac) } }
                            )
                        case 3:
                            TrafficView(
                                snap: snap,
                                history: history,
                                flows: flows,
                                onToggleSqm: { on in
                                    Task { await client.setSqmEnabled(on); await refresh() }
                                }
                            )
                        default:
                            SettingsView(
                                snap: snap,
                                client: client,
                                store: store,
                                themeMode: $themeMode,
                                onThemeChange: onThemeChange,
                                onToggleWifi: { section, on in
                                    Task { await client.setWifiEnabled(section: section, enabled: on); await refresh() }
                                },
                                onRefresh: { Task { await refresh() } },
                                onReboot: { Task { await client.reboot() } },
                                onLogout: onLogout
                            )
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)

                    // Floating 5-tab UniFi pill bottom bar
                    HStack(spacing: 0) {
                        tabButton(0, "Dashboard", "gauge.with.dots.needle.67percent")
                        tabButton(1, "Topology", "network")
                        tabButton(2, "Clients", "desktopcomputer")
                        tabButton(3, "Traffic", "chart.xyaxis.line")
                        tabButton(4, "Settings", "gearshape")
                    }
                    .padding(6)
                    .background(p.surface.opacity(0.94))
                    .cornerRadius(28)
                    .overlay(RoundedRectangle(cornerRadius: 28).stroke(p.border, lineWidth: 0.8))
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                }
                .background(p.bg.ignoresSafeArea())
            }
        }
        .task {
            while !Task.isCancelled {
                await refresh()
                if tab == 3 {
                    flows = await client.fetchConntrack()
                }
                try? await Task.sleep(nanoseconds: 3_000_000_000)
            }
        }
    }

    private func refresh() async {
        let next = await client.fetchSnapshot()
        snap = next
        if next.updatedAt != nil {
            history.append(ThroughputPoint(time: Date(), downBps: next.downBps, upBps: next.upBps))
            if history.count > 45 { history.removeFirst(history.count - 45) }
        }
        store.pushWidgetSnapshot(next)
    }

    private func tabButton(_ idx: Int, _ label: String, _ icon: String) -> some View {
        let active = tab == idx
        return Button {
            withAnimation(.spring(response: 0.25, dampingFraction: 0.8)) { tab = idx }
        } label: {
            VStack(spacing: 3) {
                Image(systemName: icon)
                    .font(.system(size: 16, weight: active ? .semibold : .regular))
                Text(label).font(.system(size: 9.5, weight: active ? .semibold : .regular))
            }
            .foregroundColor(active ? p.blue : p.text3)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 7)
            .background(active ? p.blue.opacity(0.12) : .clear)
            .cornerRadius(22)
        }
    }
}
