import SwiftUI

struct DataMapView: View {
    @Environment(\.palette) private var p
    let client: UbusClient
    @State private var data = DataMapSnapshot()
    @State private var loading = true

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                if loading {
                    ProgressView("Loading data map…")
                        .tint(p.blue)
                        .padding(.top, 40)
                } else {
                    if !data.countries.isEmpty {
                        sectionCard("Countries reached") {
                            ForEach(data.countries.prefix(10)) { c in
                                VStack(spacing: 4) {
                                    HStack {
                                        Text("\(c.name) (\(c.code))")
                                            .font(.subheadline).foregroundColor(p.text1)
                                        Spacer()
                                        Text(String(format: "%.1f%%", c.sharePct))
                                            .font(.caption.weight(.semibold)).foregroundColor(p.blue)
                                    }
                                    GeometryReader { geo in
                                        ZStack(alignment: .leading) {
                                            Capsule().fill(p.surfaceAlt)
                                            Capsule().fill(p.blue)
                                                .frame(width: geo.size.width * CGFloat(max(0.01, min(1, c.sharePct / 100))))
                                        }
                                    }
                                    .frame(height: 5)
                                }
                                .padding(.vertical, 4)
                            }
                        }
                    }

                    if !data.carriers.isEmpty {
                        sectionCard("Carriers") {
                            ForEach(data.carriers.prefix(8), id: \.0) { name, val in
                                HStack {
                                    Text(name).font(.subheadline).foregroundColor(p.text1)
                                    Spacer()
                                    Text("\(val)").font(.caption.weight(.medium)).foregroundColor(p.text2)
                                }
                                .padding(.vertical, 4)
                            }
                        }
                    }

                    if !data.probes.isEmpty {
                        sectionCard("Latency checks") {
                            ForEach(data.probes) { pr in
                                HStack {
                                    VStack(alignment: .leading, spacing: 1) {
                                        Text(pr.domain).font(.caption.weight(.medium)).foregroundColor(p.text1)
                                        Text("\(pr.country) · \(pr.method)").font(.caption2).foregroundColor(p.text3)
                                    }
                                    Spacer()
                                    Text(pr.ms.map { String(format: "%.1f ms", $0) } ?? "—")
                                        .font(.caption.weight(.semibold))
                                        .foregroundColor(pr.ms != nil ? p.green : p.text3)
                                }
                                .padding(.vertical, 4)
                            }
                        }
                    }
                }
            }
            .padding(16)
        }
        .background(p.bg.ignoresSafeArea())
        .navigationTitle("Data Map")
        .task {
            data = await client.fetchDataMap()
            loading = false
        }
    }

    private func sectionCard<Content: View>(_ title: String, @ViewBuilder _ content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title).font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
            content()
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(p.surface)
        .cornerRadius(16)
        .overlay(RoundedRectangle(cornerRadius: 16).stroke(p.border, lineWidth: 0.8))
    }
}
