import SwiftUI

struct SettingsView: View {
    @Environment(\.palette) private var p
    let snap: DashboardSnapshot
    let client: UbusClient
    @Binding var themeMode: ThemeMode
    let onThemeChange: (ThemeMode) -> Void
    let onToggleWifi: (String, Bool) -> Void
    let onReboot: () -> Void
    let onLogout: () -> Void

    @State private var confirmReboot = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    // Appearance
                    section("Appearance") {
                        Picker("Theme", selection: $themeMode) {
                            ForEach(ThemeMode.allCases) { m in
                                Text(m.rawValue).tag(m)
                            }
                        }
                        .pickerStyle(.segmented)
                        .onChange(of: themeMode) { next in onThemeChange(next) }
                    }

                    // WiFi SSIDs
                    if !snap.wifiIfaces.isEmpty {
                        section("WiFi & SSIDs") {
                            ForEach(snap.wifiIfaces) { iface in
                                Toggle(isOn: Binding(
                                    get: { !iface.disabled },
                                    set: { onToggleWifi(iface.section, $0) }
                                )) {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(iface.ssid.isEmpty ? iface.ifname : iface.ssid)
                                            .font(.subheadline.weight(.medium)).foregroundColor(p.text1)
                                        Text("\(iface.band.uppercased()) · Ch \(iface.channel) · \(iface.encryption)")
                                            .font(.caption2).foregroundColor(p.text3)
                                    }
                                }
                                .tint(p.blue)
                                .padding(.vertical, 4)
                            }
                        }
                    }

                    // Tools
                    section("Tools") {
                        NavigationLink {
                            DataMapView(client: client)
                        } label: {
                            HStack {
                                Image(systemName: "globe.americas.fill").foregroundColor(p.blue)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text("Data Map").font(.subheadline.weight(.medium)).foregroundColor(p.text1)
                                    Text("Where your data goes").font(.caption2).foregroundColor(p.text3)
                                }
                                Spacer()
                                Image(systemName: "chevron.right").foregroundColor(p.text3)
                            }
                            .padding(.vertical, 4)
                        }
                    }

                    // System actions
                    section("Router") {
                        HStack {
                            Text("Model").font(.subheadline).foregroundColor(p.text2)
                            Spacer()
                            Text(snap.board.model.isEmpty ? "OpenWrt" : snap.board.model)
                                .font(.caption.weight(.medium)).foregroundColor(p.text1)
                        }
                        HStack {
                            Text("Kernel").font(.subheadline).foregroundColor(p.text2)
                            Spacer()
                            Text(snap.board.kernel.isEmpty ? "—" : snap.board.kernel)
                                .font(.caption.weight(.medium)).foregroundColor(p.text1)
                        }
                        Divider().background(p.border).padding(.vertical, 4)
                        Button {
                            confirmReboot = true
                        } label: {
                            Text("Reboot Router")
                                .font(.subheadline.weight(.semibold))
                                .foregroundColor(p.amber)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 8)
                        }
                        Divider().background(p.border)
                        Button(action: onLogout) {
                            Text("Sign Out")
                                .font(.subheadline.weight(.semibold))
                                .foregroundColor(p.red)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 8)
                        }
                    }
                }
                .padding(16)
            }
            .background(p.bg.ignoresSafeArea())
            .navigationBarHidden(true)
            .alert("Reboot router?", isPresented: $confirmReboot) {
                Button("Cancel", role: .cancel) {}
                Button("Reboot", role: .destructive, action: onReboot)
            } message: {
                Text("Network access will drop briefly while the router restarts.")
            }
        }
    }

    private func section<Content: View>(_ title: String, @ViewBuilder _ content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title)
                .font(.caption.weight(.semibold))
                .foregroundColor(p.text2)
                .padding(.horizontal, 4)
            VStack(alignment: .leading, spacing: 8, content: content)
                .padding(14)
                .background(p.surface)
                .cornerRadius(16)
                .overlay(RoundedRectangle(cornerRadius: 16).stroke(p.border, lineWidth: 0.8))
        }
    }
}
