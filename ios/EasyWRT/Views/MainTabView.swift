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

    var body: some View {
        ZStack {
            if snap.updatedAt == nil {
                ConnectingView(routerLabel: client.config.profileName, isRemote: false)
            } else {
                VStack(spacing: 0) {
                    // Clean floating top header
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
                        Button {
                            Task { await refresh() }
                        } label: {
                            Image(systemName: "arrow.clockwise").foregroundColor(p.text2)
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .background(p.surface.opacity(0.9))
                    .overlay(Divider().background(p.border), alignment: .bottom)

                    Group {
                        switch tab {
                        case 0:
                            DashboardView(
                                snap: snap,
                                onToggleAdblock: {
                                    Task {
                                        await client.runAdblockAction(snap.adblock.running ? "pause" : "resume")
                                        await refresh()
                                    }
                                },
                                onRefresh: { Task { await refresh() } }
                            )
                        case 1:
                            ClientsView(clients: snap.clients)
                        case 2:
                            DataMapView(client: client)
                        default:
                            SettingsView(
                                snap: snap,
                                client: client,
                                themeMode: $themeMode,
                                onThemeChange: onThemeChange,
                                onToggleWifi: { section, on in
                                    Task {
                                        await client.setWifiEnabled(section: section, enabled: on)
                                        await refresh()
                                    }
                                },
                                onReboot: { Task { await client.reboot() } },
                                onLogout: onLogout
                            )
                        }
                    }
                    .frame(maxWidth: .infinity, maxHeight: .infinity)

                    // Floating UniFi pill bottom bar
                    HStack(spacing: 0) {
                        tabButton(0, "Dashboard", "gauge.with.dots.needle.67percent")
                        tabButton(1, "Clients", "desktopcomputer")
                        tabButton(2, "Map", "globe.americas.fill")
                        tabButton(3, "Settings", "gearshape")
                    }
                    .padding(6)
                    .background(p.surface.opacity(0.92))
                    .cornerRadius(28)
                    .overlay(RoundedRectangle(cornerRadius: 28).stroke(p.border, lineWidth: 0.8))
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                }
                .background(p.bg.ignoresSafeArea())
            }
        }
        .task {
            while !Task.isCancelled {
                await refresh()
                try? await Task.sleep(nanoseconds: 3_500_000_000)
            }
        }
    }

    private func refresh() async {
        let next = await client.fetchSnapshot()
        snap = next
        store.pushWidgetSnapshot(next)
    }

    private func tabButton(_ idx: Int, _ label: String, _ icon: String) -> some View {
        let active = tab == idx
        return Button {
            withAnimation(.spring(response: 0.25, dampingFraction: 0.8)) { tab = idx }
        } label: {
            VStack(spacing: 3) {
                Image(systemName: icon)
                    .font(.system(size: 17, weight: active ? .semibold : .regular))
                Text(label).font(.system(size: 10, weight: active ? .semibold : .regular))
            }
            .foregroundColor(active ? p.blue : p.text3)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 8)
            .background(active ? p.blue.opacity(0.12) : .clear)
            .cornerRadius(22)
        }
    }
}
