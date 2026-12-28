import SwiftUI

struct TrafficView: View {
    @Environment(\.palette) private var p
    let snap: DashboardSnapshot
    let history: [ThroughputPoint]
    let flows: [ConntrackFlow]
    let onToggleSqm: (Bool) -> Void

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                // Live throughput chart
                card {
                    HStack {
                        Text("Live Throughput").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                        Spacer()
                        HStack(spacing: 10) {
                            legendDot(p.green, "Down \(fmtRate(snap.downBps))")
                            legendDot(p.red, "Up \(fmtRate(snap.upBps))")
                        }
                    }
                    Spacer().frame(height: 12)
                    Canvas { ctx, size in
                        guard history.count > 1 else { return }
                        let maxVal = max(
                            history.map { max($0.downBps, $0.upBps) }.max() ?? 1,
                            10_000
                        )
                        let stepX = size.width / CGFloat(max(1, history.count - 1))

                        func drawSeries(_ values: [Double], color: Color) {
                            var path = Path()
                            for (idx, v) in values.enumerated() {
                                let x = CGFloat(idx) * stepX
                                let y = size.height - CGFloat(v / maxVal) * (size.height - 8) - 4
                                if idx == 0 { path.move(to: CGPoint(x: x, y: y)) }
                                else { path.addLine(to: CGPoint(x: x, y: y)) }
                            }
                            ctx.stroke(path, with: .color(color), lineWidth: 2)
                        }

                        // Subtle horizontal gridlines
                        for f in [0.25, 0.5, 0.75] {
                            let y = size.height * CGFloat(f)
                            var g = Path()
                            g.move(to: CGPoint(x: 0, y: y))
                            g.addLine(to: CGPoint(x: size.width, y: y))
                            ctx.stroke(g, with: .color(p.border), lineWidth: 0.6)
                        }

                        drawSeries(history.map { $0.downBps }, color: p.green)
                        drawSeries(history.map { $0.upBps }, color: p.red)
                    }
                    .frame(height: 140)
                }

                // SQM quick toggle
                if snap.sqm.installed {
                    card {
                        Toggle(isOn: Binding(
                            get: { snap.sqm.enabled },
                            set: { onToggleSqm($0) }
                        )) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("SQM / QoS").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                                Text("Down \(snap.sqm.downloadKbps / 1000) Mbps · Up \(snap.sqm.uploadKbps / 1000) Mbps")
                                    .font(.caption).foregroundColor(p.text2)
                            }
                        }
                        .tint(p.blue)
                    }
                }

                // Active connections / flows
                card {
                    HStack {
                        Text("Active Connections").font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                        Spacer()
                        Text("\(flows.count)").font(.caption.weight(.bold)).foregroundColor(p.blue)
                    }
                    .padding(.bottom, 6)
                    if flows.isEmpty {
                        Text("Waiting for connection data…").font(.caption).foregroundColor(p.text3)
                            .padding(.vertical, 8)
                    } else {
                        ForEach(flows.prefix(25)) { flow in
                            HStack(spacing: 8) {
                                Text(flow.proto)
                                    .font(.system(size: 9, weight: .bold))
                                    .foregroundColor(p.blue)
                                    .padding(.horizontal, 6).padding(.vertical, 2)
                                    .background(p.blue.opacity(0.12)).cornerRadius(5)
                                VStack(alignment: .leading, spacing: 1) {
                                    Text("\(flow.src) → \(flow.dst):\(flow.dstPort)")
                                        .font(.caption).foregroundColor(p.text1).lineLimit(1)
                                }
                                Spacer()
                                Text(fmtBytes(flow.bytes)).font(.caption2.weight(.medium)).foregroundColor(p.text2)
                            }
                            .padding(.vertical, 4)
                        }
                    }
                }
            }
            .padding(16)
        }
        .background(p.bg.ignoresSafeArea())
    }

    private func legendDot(_ color: Color, _ label: String) -> some View {
        HStack(spacing: 4) {
            Circle().fill(color).frame(width: 6, height: 6)
            Text(label).font(.caption2).foregroundColor(p.text2)
        }
    }

    private func card<Content: View>(@ViewBuilder _ content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 4, content: content)
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(p.surface)
            .cornerRadius(16)
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(p.border, lineWidth: 0.8))
    }
}
