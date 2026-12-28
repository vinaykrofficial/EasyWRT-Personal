import SwiftUI

struct NativeToolView: View {
    @Environment(\.palette) private var p
    let tool: NativeTool
    let snap: DashboardSnapshot
    let client: UbusClient
    let onRefresh: () -> Void

    @State private var logs = ""
    @State private var mwan: [MwanMember] = []
    @State private var vpn: (wireguard: String, tailscale: String) = ("", "")
    @State private var packages: [PackageItem] = []
    @State private var pkgInstalled = true
    @State private var sqmDown = ""
    @State private var sqmUp = ""
    @State private var loading = false

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                switch tool {
                case .adblock:
                    adblockContent
                case .mwan:
                    mwanContent
                case .vpn:
                    vpnContent
                case .sqm:
                    sqmContent
                case .interfaces:
                    interfacesContent
                case .packages:
                    packagesContent
                case .logs:
                    logsContent
                case .systemAdmin:
                    systemAdminContent
                default:
                    placeholderInfo
                }
            }
            .padding(16)
        }
        .background(p.bg.ignoresSafeArea())
        .navigationTitle(tool.title)
        .task { await loadTool() }
    }

    private var adblockContent: some View {
        Group {
            card {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(snap.adblock.running ? "Running" : "Stopped")
                            .font(.headline.weight(.bold))
                            .foregroundColor(snap.adblock.running ? p.green : p.amber)
                        Text("\(fmtCount(snap.adblock.blocklistEntries)) entries · v\(snap.adblock.version)")
                            .font(.caption).foregroundColor(p.text2)
                    }
                    Spacer()
                    Text("\(snap.adblock.blockedPct)%")
                        .font(.title2.weight(.bold)).foregroundColor(p.blue)
                }
                HStack(spacing: 10) {
                    actionBtn(snap.adblock.running ? "Pause" : "Resume", p.blue) {
                        Task { await client.runAdblockAction(snap.adblock.running ? "pause" : "resume"); onRefresh() }
                    }
                    actionBtn("Restart", p.green) {
                        Task { await client.runAdblockAction("restart"); onRefresh() }
                    }
                    actionBtn("Stop", p.red) {
                        Task { await client.runAdblockAction("stop"); onRefresh() }
                    }
                }
                .padding(.top, 10)
            }
            if !snap.adblock.lists.isEmpty {
                card {
                    Text("Blocklists").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                    ForEach(snap.adblock.lists) { item in
                        HStack {
                            Text(item.name).font(.caption).foregroundColor(p.text1).lineLimit(1)
                            Spacer()
                            Text(fmtCount(item.entries)).font(.caption2.weight(.semibold)).foregroundColor(p.blue)
                        }
                        .padding(.vertical, 3)
                    }
                }
            }
        }
    }

    private var mwanContent: some View {
        card {
            Text("MultiWAN Members").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
            if mwan.isEmpty {
                Text(loading ? "Loading…" : "mwan3 not active or no members found.")
                    .font(.caption).foregroundColor(p.text3)
            } else {
                ForEach(mwan) { m in
                    HStack {
                        Circle().fill(m.online ? p.green : p.red).frame(width: 8, height: 8)
                        Text(m.name).font(.subheadline.weight(.medium)).foregroundColor(p.text1)
                        Spacer()
                        Text(m.online ? "Online" : "Offline")
                            .font(.caption.weight(.semibold))
                            .foregroundColor(m.online ? p.green : p.red)
                    }
                    .padding(.vertical, 4)
                }
            }
        }
    }

    private var vpnContent: some View {
        Group {
            card {
                Text("WireGuard").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                Text(vpn.wireguard.isEmpty ? "No active WireGuard interfaces." : vpn.wireguard)
                    .font(.system(.caption2, design: .monospaced))
                    .foregroundColor(p.text2)
            }
            card {
                Text("Tailscale").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                Text(vpn.tailscale.isEmpty ? "Tailscale not running." : vpn.tailscale)
                    .font(.system(.caption2, design: .monospaced))
                    .foregroundColor(p.text2)
            }
        }
    }

    private var sqmContent: some View {
        card {
            Toggle(isOn: Binding(
                get: { snap.sqm.enabled },
                set: { val in Task { await client.setSqmEnabled(val); onRefresh() } }
            )) {
                Text("Enable SQM").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
            }
            .tint(p.blue)
            Divider().background(p.border).padding(.vertical, 6)
            TextField("Download (Kbps)", text: $sqmDown)
                .keyboardType(.numberPad)
                .padding(10).background(p.surfaceAlt).cornerRadius(10)
            TextField("Upload (Kbps)", text: $sqmUp)
                .keyboardType(.numberPad)
                .padding(10).background(p.surfaceAlt).cornerRadius(10)
            actionBtn("Apply Limits", p.blue) {
                if let d = Int(sqmDown), let u = Int(sqmUp) {
                    Task { await client.setSqmLimits(downKbps: d, upKbps: u); onRefresh() }
                }
            }
            .padding(.top, 8)
        }
    }

    private var interfacesContent: some View {
        card {
            ForEach(snap.interfaces) { iface in
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(iface.name.uppercased()).font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                        Text("\(iface.proto) · \(iface.ipv4.isEmpty ? "No IP" : iface.ipv4) · \(fmtUptime(iface.uptimeSec))")
                            .font(.caption2).foregroundColor(p.text2)
                    }
                    Spacer()
                    Button("Restart") {
                        Task { await client.restartInterface(iface.name); onRefresh() }
                    }
                    .font(.caption.weight(.semibold))
                    .foregroundColor(p.blue)
                }
                .padding(.vertical, 4)
                Divider().background(p.border)
            }
        }
    }

    private var packagesContent: some View {
        Group {
            Picker("Mode", selection: $pkgInstalled) {
                Text("Installed").tag(true)
                Text("Available").tag(false)
            }
            .pickerStyle(.segmented)
            .onChange(of: pkgInstalled) { _ in Task { await loadPackages() } }

            card {
                if packages.isEmpty {
                    Text(loading ? "Loading packages…" : "No packages returned.")
                        .font(.caption).foregroundColor(p.text3)
                } else {
                    ForEach(packages) { pkg in
                        HStack {
                            Text(pkg.name).font(.caption.weight(.medium)).foregroundColor(p.text1)
                            Spacer()
                            Text(pkg.version).font(.caption2).foregroundColor(p.text3).lineLimit(1)
                        }
                        .padding(.vertical, 3)
                    }
                }
            }
        }
    }

    private var logsContent: some View {
        card {
            HStack {
                Text("Recent System Log").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                Spacer()
                Button("Refresh") { Task { logs = await client.fetchLogs() } }
                    .font(.caption.weight(.semibold)).foregroundColor(p.blue)
            }
            Text(logs.isEmpty ? (loading ? "Loading logs…" : "No log output.") : logs)
                .font(.system(.caption2, design: .monospaced))
                .foregroundColor(p.text2)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private var systemAdminContent: some View {
        card {
            metaRow("Hostname", snap.board.hostname)
            metaRow("Model", snap.board.model)
            metaRow("Release", snap.board.release)
            metaRow("Kernel", snap.board.kernel)
            metaRow("Uptime", fmtUptime(snap.board.uptimeSec))
            Divider().background(p.border).padding(.vertical, 6)
            actionBtn("Reboot Router", p.red) {
                Task { await client.reboot() }
            }
        }
    }

    private var placeholderInfo: some View {
        card {
            Text("Manage \(tool.title) directly from your router's live session.")
                .font(.caption).foregroundColor(p.text2)
        }
    }

    private func loadTool() async {
        loading = true
        sqmDown = "\(snap.sqm.downloadKbps)"
        sqmUp = "\(snap.sqm.uploadKbps)"
        switch tool {
        case .mwan: mwan = await client.fetchMwanStatus()
        case .vpn: vpn = await client.fetchVpnText()
        case .packages: await loadPackages()
        case .logs: logs = await client.fetchLogs()
        default: break
        }
        loading = false
    }

    private func loadPackages() async {
        loading = true
        packages = await client.fetchPackages(installed: pkgInstalled)
        loading = false
    }

    private func metaRow(_ k: String, _ v: String) -> some View {
        HStack {
            Text(k).font(.caption).foregroundColor(p.text2)
            Spacer()
            Text(v.isEmpty ? "—" : v).font(.caption.weight(.medium)).foregroundColor(p.text1)
        }
        .padding(.vertical, 2)
    }

    private func actionBtn(_ label: String, _ color: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.caption.weight(.semibold))
                .foregroundColor(.white)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 9)
                .background(color)
                .cornerRadius(10)
        }
    }

    private func card<Content: View>(@ViewBuilder _ content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 8, content: content)
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(p.surface)
            .cornerRadius(16)
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(p.border, lineWidth: 0.8))
    }
}
