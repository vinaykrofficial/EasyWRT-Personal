import SwiftUI

struct AirViewView: View {
    @Environment(\.palette) private var p
    let snap: DashboardSnapshot
    let client: UbusClient
    @State private var selectedIdx = 0
    @State private var aps: [AirViewAp] = []
    @State private var scanning = false
    @State private var hasScanned = false

    private var activeIfaces: [WifiIface] {
        snap.wifiIfaces.filter { !$0.ifname.isEmpty }
    }

    private var channelCounts: [(Int, Int)] {
        let grouped = Dictionary(grouping: aps) { $0.channel }
        return grouped.map { ($0.key, $0.value.count) }.sorted { $0.0 < $1.0 }
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                if !activeIfaces.isEmpty {
                    Picker("Radio", selection: $selectedIdx) {
                        ForEach(Array(activeIfaces.enumerated()), id: \.offset) { idx, iface in
                            Text("\(iface.band.uppercased()) · \(iface.ssid.isEmpty ? iface.ifname : iface.ssid)").tag(idx)
                        }
                    }
                    .pickerStyle(.segmented)
                }

                Button {
                    guard selectedIdx < activeIfaces.count else { return }
                    let dev = activeIfaces[selectedIdx].ifname
                    Task {
                        scanning = true
                        aps = await client.scanWifi(device: dev)
                        hasScanned = true
                        scanning = false
                    }
                } label: {
                    HStack(spacing: 8) {
                        if scanning { ProgressView().tint(.white) }
                        Text(scanning ? "Scanning channels…" : "Scan Nearby Networks")
                            .font(.subheadline.weight(.semibold))
                    }
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 46)
                    .background(p.blue)
                    .cornerRadius(12)
                }
                .disabled(scanning || activeIfaces.isEmpty)

                if !channelCounts.isEmpty {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Channel Congestion").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                        let maxCnt = max(1, channelCounts.map { $0.1 }.max() ?? 1)
                        HStack(alignment: .bottom, spacing: 8) {
                            ForEach(channelCounts, id: \.0) { ch, cnt in
                                VStack(spacing: 4) {
                                    Text("\(cnt)").font(.system(size: 10, weight: .bold)).foregroundColor(p.text2)
                                    RoundedRectangle(cornerRadius: 4)
                                        .fill(cnt >= 3 ? p.red : (cnt == 2 ? p.amber : p.green))
                                        .frame(width: 24, height: max(12, CGFloat(cnt) / CGFloat(maxCnt) * 70))
                                    Text("Ch \(ch)").font(.system(size: 9)).foregroundColor(p.text3)
                                }
                                .frame(maxWidth: .infinity)
                            }
                        }
                    }
                    .padding(14)
                    .background(p.surface)
                    .cornerRadius(16)
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(p.border, lineWidth: 0.8))
                }

                if hasScanned {
                    VStack(alignment: .leading, spacing: 8) {
                        Text("Nearby Networks (\(aps.count))").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                        if aps.isEmpty {
                            Text("No networks found.").font(.caption).foregroundColor(p.text3)
                        } else {
                            ForEach(aps) { ap in
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(ap.ssid).font(.subheadline.weight(.medium)).foregroundColor(p.text1)
                                        Text("Ch \(ap.channel) · \(ap.encryption) · \(ap.bssid)")
                                            .font(.caption2).foregroundColor(p.text3)
                                    }
                                    Spacer()
                                    Text("\(ap.signalDbm) dBm")
                                        .font(.caption.weight(.semibold))
                                        .foregroundColor(ap.signalDbm >= -60 ? p.green : (ap.signalDbm >= -75 ? p.amber : p.red))
                                }
                                .padding(.vertical, 4)
                                Divider().background(p.border)
                            }
                        }
                    }
                    .padding(14)
                    .background(p.surface)
                    .cornerRadius(16)
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(p.border, lineWidth: 0.8))
                }
            }
            .padding(16)
        }
        .background(p.bg.ignoresSafeArea())
        .navigationTitle("AirView")
    }
}
