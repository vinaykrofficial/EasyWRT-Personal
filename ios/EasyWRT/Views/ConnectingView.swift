import SwiftUI

struct ConnectingView: View {
    @Environment(\.palette) private var p
    let routerLabel: String
    let isRemote: Bool

    @State private var pulse = false
    @State private var packet = false
    @State private var step = 0

    var body: some View {
        VStack(spacing: 0) {
            ZStack {
                ForEach(0..<3, id: \.self) { idx in
                    Circle()
                        .stroke((idx == 1 ? p.green : p.blue).opacity(pulse ? 0 : 0.45), lineWidth: 1.6)
                        .frame(width: pulse ? 176 : 72, height: pulse ? 176 : 72)
                        .animation(
                            .easeOut(duration: 2.1)
                                .repeatForever(autoreverses: false)
                                .delay(Double(idx) * 0.7),
                            value: pulse
                        )
                }
                RoundedRectangle(cornerRadius: 22)
                    .fill(p.blue.opacity(0.12))
                    .frame(width: 72, height: 72)
                Image(systemName: "wifi.router")
                    .font(.system(size: 32, weight: .medium))
                    .foregroundColor(p.blue)
            }
            .frame(width: 180, height: 180)

            Text("Syncing with router")
                .font(.title3.weight(.semibold))
                .foregroundColor(p.text1)
                .padding(.top, 12)
            Text(isRemote ? "\(routerLabel) · Tailscale" : routerLabel)
                .font(.footnote)
                .foregroundColor(p.text2)
                .padding(.top, 4)

            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(p.border)
                    Capsule()
                        .fill(p.blue)
                        .frame(width: geo.size.width * 0.34)
                        .offset(x: packet ? geo.size.width : -geo.size.width * 0.34)
                        .animation(.linear(duration: 1.4).repeatForever(autoreverses: false), value: packet)
                }
            }
            .frame(width: 196, height: 4)
            .clipShape(Capsule())
            .padding(.top, 24)

            HStack(spacing: 16) {
                stepDot("Link", idx: 0)
                stepDot("Auth", idx: 1)
                stepDot("Telemetry", idx: 2)
            }
            .padding(.top, 20)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(p.bg.ignoresSafeArea())
        .onAppear {
            pulse = true
            packet = true
            Timer.scheduledTimer(withTimeInterval: 0.8, repeats: true) { _ in
                step = (step + 1) % 3
            }
        }
    }

    private func stepDot(_ title: String, idx: Int) -> some View {
        let color: Color = step > idx ? p.green : (step == idx ? p.blue : p.text3)
        return HStack(spacing: 5) {
            Circle().fill(color.opacity(step >= idx ? 1 : 0.4)).frame(width: 6, height: 6)
            Text(title)
                .font(.caption2.weight(step == idx ? .semibold : .regular))
                .foregroundColor(color)
        }
    }
}
