import SwiftUI

struct SettingsView: View {
    @Environment(\.palette) private var p
    let snap: DashboardSnapshot
    let client: UbusClient
    let store: EasyWrtStore
    @Binding var themeMode: ThemeMode
    let onThemeChange: (ThemeMode) -> Void
    let onToggleWifi: (String, Bool) -> Void
    let onRefresh: () -> Void
    let onReboot: () -> Void
    let onLogout: () -> Void

    @State private var sectionTab = 0 // 0 = Admin, 1 = Advanced (LuCI)
    @State private var query = ""
    @State private var confirmReboot = false
    @State private var widgetTheme = "auto"
    @State private var widgetTrans: Double = 0

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    Picker("Section", selection: $sectionTab) {
                        Text("Admin Settings").tag(0)
                        Text("Advanced (LuCI)").tag(1)
                    }
                    .pickerStyle(.segmented)

                    if sectionTab == 0 {
                        // Appearance
                        section("Appearance") {
                            Picker("Theme", selection: $themeMode) {
                                ForEach(ThemeMode.allCases) { m in
                                    Text(m.rawValue).tag(m)
                                }
                            }
                            .pickerStyle(.segmented)
                            .onChange(of: themeMode) { next in onThemeChange(next) }

                            Divider().background(p.border).padding(.vertical, 4)

                            Text("Home Screen Widget").font(.caption.weight(.semibold)).foregroundColor(p.text2)
                            Picker("Widget Theme", selection: $widgetTheme) {
                                Text("Auto").tag("auto")
                                Text("Light").tag("light")
                                Text("Dark").tag("dark")
                            }
                            .pickerStyle(.segmented)
                            .onChange(of: widgetTheme) { _ in store.saveWidgetStyle(theme: widgetTheme, transparency: widgetTrans) }

                            HStack {
                                Text("Widget transparency").font(.caption).foregroundColor(p.text2)
                                Spacer()
                                Text("\(Int(widgetTrans * 100))%").font(.caption.weight(.semibold)).foregroundColor(p.blue)
                            }
                            Slider(value: $widgetTrans, in: 0...0.85)
                                .tint(p.blue)
                                .onChange(of: widgetTrans) { _ in store.saveWidgetStyle(theme: widgetTheme, transparency: widgetTrans) }
                        }

                        // WiFi quick toggles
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
                                }
                            }
                        }

                        section("Network & Wireless") {
                            toolLink("Data Map", "Where your data goes", "globe.americas.fill") { DataMapView(client: client) }
                            toolLink("AirView Scan", "Channel congestion analyzer", "wifi") { AirViewView(snap: snap, client: client) }
                            toolLink("Interfaces", "IPv4, proto & restart", "cable.connector") { toolView(.interfaces) }
                            toolLink("MultiWAN (mwan3)", "Failover & link tracking", "arrow.triangle.branch") { toolView(.mwan) }
                            toolLink("SQM / QoS", "Bandwidth limits & queue", "speedometer") { toolView(.sqm) }
                        }

                        section("Protection & VPN") {
                            toolLink("Adblock-lean-plus", "Pause, lists & statistics", "shield.lefthalf.filled") { toolView(.adblock) }
                            toolLink("VPN Status", "WireGuard & Tailscale", "lock.shield") { toolView(.vpn) }
                        }
                    } else {
                        section("Advanced (LuCI)") {
                            toolLink("Interfaces", "Manage WAN/LAN links", "cable.connector") { toolView(.interfaces) }
                            toolLink("DHCP & Leases", "Static IP reservations", "list.bullet.rectangle") { toolView(.dhcp) }
                            toolLink("Firewall", "Port & MAC rules", "flame") { toolView(.firewall) }
                            toolLink("Software & Packages", "Installed & available", "shippingbox") { toolView(.packages) }
                            toolLink("System Logs", "Live router logread", "doc.text.magnifyingglass") { toolView(.logs) }
                            toolLink("System Admin", "Device info & reboot", "cpu") { toolView(.systemAdmin) }
                        }
                    }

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
                                .padding(.vertical, 6)
                        }
                        Divider().background(p.border)
                        Button(action: onLogout) {
                            Text("Sign Out")
                                .font(.subheadline.weight(.semibold))
                                .foregroundColor(p.red)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 6)
                        }
                    }
                }
                .padding(16)
            }
            .background(p.bg.ignoresSafeArea())
            .navigationBarHidden(true)
            .onAppear {
                widgetTheme = store.loadWidgetTheme()
                widgetTrans = store.loadWidgetTransparency()
            }
            .alert("Reboot router?", isPresented: $confirmReboot) {
                Button("Cancel", role: .cancel) {}
                Button("Reboot", role: .destructive, action: onReboot)
            } message: {
                Text("Network access will drop briefly while the router restarts.")
            }
        }
    }

    private func toolView(_ tool: NativeTool) -> some View {
        NativeToolView(tool: tool, snap: snap, client: client, onRefresh: onRefresh)
    }

    private func toolLink<Dest: View>(_ title: String, _ subtitle: String, _ icon: String, @ViewBuilder dest: () -> Dest) -> some View {
        NavigationLink(destination: dest()) {
            HStack(spacing: 12) {
                ZStack {
                    RoundedRectangle(cornerRadius: 9)
                        .fill(p.blue.opacity(0.12))
                        .frame(width: 34, height: 34)
                    Image(systemName: icon).foregroundColor(p.blue).font(.system(size: 15))
                }
                VStack(alignment: .leading, spacing: 1) {
                    Text(title).font(.subheadline.weight(.medium)).foregroundColor(p.text1)
                    Text(subtitle).font(.caption2).foregroundColor(p.text3)
                }
                Spacer()
                Image(systemName: "chevron.right").font(.caption).foregroundColor(p.text3)
            }
            .padding(.vertical, 4)
        }
    }

    private func section<Content: View>(_ title: String, @ViewBuilder _ content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 8) {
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
