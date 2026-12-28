import SwiftUI

struct OnboardingView: View {
    @Environment(\.palette) private var p
    @State private var page = 0
    let onFinish: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Spacer()
                if page < 3 {
                    Button("Skip", action: onFinish)
                        .font(.subheadline.weight(.medium))
                        .foregroundColor(p.text2)
                }
            }
            .frame(height: 44)
            .padding(.horizontal, 24)

            TabView(selection: $page) {
                IntroPage(
                    icon: "wifi.router",
                    title: "Your router, in one view",
                    subtitle: "Track live download and upload speeds, Ethernet ports, signal strength, and connected devices from your iPhone.",
                    rows: [
                        ("chart.xyaxis.line", "Throughput", "Live WAN & WiFi speed"),
                        ("cable.connector", "Ports", "Link speed and total data"),
                        ("desktopcomputer", "Clients", "IP, MAC & connection status")
                    ]
                ).tag(0)

                IntroPage(
                    icon: "shield.lefthalf.filled",
                    title: "Control without the browser",
                    subtitle: "Toggle WiFi SSIDs, pause or resume Adblock, and reboot your router directly inside the app.",
                    rows: [
                        ("shield", "Adblock", "Pause, resume & query stats"),
                        ("wifi", "WiFi", "Quick SSID controls"),
                        ("globe", "Tailscale ready", "Automatic LAN ↔ remote fallback")
                    ]
                ).tag(1)

                IntroPage(
                    icon: "globe.americas.fill",
                    title: "See where your data goes",
                    subtitle: "Inspect the countries, carriers, and latency of traffic leaving your network.",
                    rows: [
                        ("mappin.and.ellipse", "Countries", "Traffic share by region"),
                        ("network", "Carriers", "Top upstream networks"),
                        ("app.badge", "Top Apps", "Most active services")
                    ]
                ).tag(2)

                IntroPage(
                    icon: "rectangle.grid.1x2",
                    title: "Home screen widget",
                    subtitle: "Pin the UniFi-style widget to check download/upload speeds, Adblock status, data usage, and online devices at a glance.",
                    rows: [
                        ("arrow.up.arrow.down", "Live metrics", "Download, upload & total data"),
                        ("shield.checkered", "Adblock %", "Blocked queries and bar"),
                        ("moon.stars", "Light & Dark", "Matches your iPhone theme")
                    ]
                ).tag(3)
            }
            .tabViewStyle(.page(indexDisplayMode: .never))

            HStack(spacing: 8) {
                ForEach(0..<4, id: \.self) { idx in
                    Capsule()
                        .fill(page == idx ? p.blue : p.border)
                        .frame(width: page == idx ? 24 : 7, height: 7)
                        .animation(.spring(response: 0.3, dampingFraction: 0.8), value: page)
                }
            }
            .padding(.bottom, 22)

            Button {
                if page == 3 {
                    onFinish()
                } else {
                    withAnimation { page += 1 }
                }
            } label: {
                Text(page == 3 ? "Connect to Router" : "Next")
                    .font(.body.weight(.semibold))
                    .foregroundColor(.white)
                    .frame(maxWidth: .infinity)
                    .frame(height: 52)
                    .background(p.blue)
                    .cornerRadius(14)
            }
            .padding(.horizontal, 24)
            .padding(.bottom, 16)
        }
        .background(p.bg.ignoresSafeArea())
    }
}

private struct IntroPage: View {
    @Environment(\.palette) private var p
    let icon: String
    let title: String
    let subtitle: String
    let rows: [(String, String, String)]

    var body: some View {
        VStack(spacing: 0) {
            Spacer()
            ZStack {
                RoundedRectangle(cornerRadius: 22)
                    .fill(p.blue.opacity(0.12))
                    .frame(width: 76, height: 76)
                Image(systemName: icon)
                    .font(.system(size: 34, weight: .medium))
                    .foregroundColor(p.blue)
            }
            Spacer().frame(height: 24)
            Text(title)
                .font(.title2.weight(.bold))
                .foregroundColor(p.text1)
                .multilineTextAlignment(.center)
            Spacer().frame(height: 10)
            Text(subtitle)
                .font(.subheadline)
                .foregroundColor(p.text2)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 28)
            Spacer().frame(height: 26)

            VStack(spacing: 0) {
                ForEach(Array(rows.enumerated()), id: \.offset) { idx, row in
                    HStack(spacing: 12) {
                        ZStack {
                            RoundedRectangle(cornerRadius: 10)
                                .fill(p.blue.opacity(0.12))
                                .frame(width: 36, height: 36)
                            Image(systemName: row.0)
                                .foregroundColor(p.blue)
                                .font(.system(size: 16, weight: .medium))
                        }
                        VStack(alignment: .leading, spacing: 2) {
                            Text(row.1).font(.subheadline.weight(.semibold)).foregroundColor(p.text1)
                            Text(row.2).font(.caption).foregroundColor(p.text2)
                        }
                        Spacer()
                    }
                    .padding(.vertical, 12)
                    if idx < rows.count - 1 {
                        Divider().background(p.border)
                    }
                }
            }
            .padding(.horizontal, 16)
            .background(p.surface)
            .cornerRadius(18)
            .overlay(RoundedRectangle(cornerRadius: 18).stroke(p.border, lineWidth: 1))
            .padding(.horizontal, 24)
            Spacer()
        }
    }
}
