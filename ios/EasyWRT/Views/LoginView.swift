import SwiftUI

struct LoginView: View {
    @Environment(\.palette) private var p
    @State private var host: String
    @State private var remoteHost: String
    @State private var username: String
    @State private var password: String
    @State private var showPassword = false
    @State private var useHttps: Bool
    @State private var trustSelf: Bool

    let isConnecting: Bool
    let error: String?
    let onShowIntro: () -> Void
    let onConnect: (RouterConfig) -> Void

    init(initial: RouterConfig, isConnecting: Bool, error: String?,
         onShowIntro: @escaping () -> Void, onConnect: @escaping (RouterConfig) -> Void) {
        _host = State(initialValue: initial.host)
        _remoteHost = State(initialValue: initial.remoteHost)
        _username = State(initialValue: initial.username)
        _password = State(initialValue: initial.password)
        _useHttps = State(initialValue: initial.useHttps)
        _trustSelf = State(initialValue: initial.trustSelfSigned)
        self.isConnecting = isConnecting
        self.error = error
        self.onShowIntro = onShowIntro
        self.onConnect = onConnect
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                HStack {
                    Button("Features", action: onShowIntro)
                        .font(.subheadline.weight(.medium))
                        .foregroundColor(p.text2)
                    Spacer()
                }
                .padding(.top, 4)

                VStack(spacing: 8) {
                    ZStack {
                        RoundedRectangle(cornerRadius: 18)
                            .fill(p.blue.opacity(0.12))
                            .frame(width: 64, height: 64)
                        Image(systemName: "wifi.router")
                            .font(.system(size: 30, weight: .medium))
                            .foregroundColor(p.blue)
                    }
                    Text("EasyWRT")
                        .font(.title.weight(.bold))
                        .foregroundColor(p.text1)
                    Text("Sign in to your OpenWrt router")
                        .font(.subheadline)
                        .foregroundColor(p.text2)
                }
                .padding(.top, 16)

                VStack(spacing: 14) {
                    field("Router IP or host (LAN)", text: $host, placeholder: "192.168.1.1")
                    field("Tailscale / Remote host (optional)", text: $remoteHost, placeholder: "100.x.y.z or router.ts.net")
                    field("Username", text: $username, placeholder: "root")

                    VStack(alignment: .leading, spacing: 6) {
                        Text("Password").font(.caption.weight(.medium)).foregroundColor(p.text2)
                        HStack {
                            Group {
                                if showPassword {
                                    TextField("Password", text: $password)
                                } else {
                                    SecureField("Password", text: $password)
                                }
                            }
                            .foregroundColor(p.text1)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            Button(showPassword ? "Hide" : "Show") {
                                showPassword.toggle()
                            }
                            .font(.caption.weight(.semibold))
                            .foregroundColor(p.blue)
                        }
                        .padding(12)
                        .background(p.bg.opacity(0.5))
                        .cornerRadius(12)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(p.border, lineWidth: 1))
                    }

                    Divider().background(p.border).padding(.vertical, 4)

                    Toggle(isOn: $useHttps) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Use HTTPS").font(.subheadline.weight(.medium)).foregroundColor(p.text1)
                            Text("Encrypted router connection").font(.caption2).foregroundColor(p.text3)
                        }
                    }
                    .tint(p.blue)

                    if useHttps {
                        Toggle(isOn: $trustSelf) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Allow self-signed certificate").font(.subheadline.weight(.medium)).foregroundColor(p.text1)
                                Text("Typical for local routers").font(.caption2).foregroundColor(p.text3)
                            }
                        }
                        .tint(p.blue)
                    }

                    if let error, !error.isEmpty {
                        Text(error)
                            .font(.caption)
                            .foregroundColor(p.red)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(10)
                            .background(p.red.opacity(0.1))
                            .cornerRadius(10)
                    }

                    Button {
                        onConnect(RouterConfig(
                            id: host.trimmingCharacters(in: .whitespaces),
                            profileName: host.trimmingCharacters(in: .whitespaces),
                            host: host.trimmingCharacters(in: .whitespaces),
                            remoteHost: remoteHost.trimmingCharacters(in: .whitespaces),
                            username: username.trimmingCharacters(in: .whitespaces),
                            password: password,
                            useHttps: useHttps,
                            trustSelfSigned: trustSelf
                        ))
                    } label: {
                        HStack(spacing: 8) {
                            if isConnecting {
                                ProgressView().tint(.white)
                                Text("Connecting…")
                            } else {
                                Text("Connect")
                            }
                        }
                        .font(.body.weight(.semibold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .frame(height: 50)
                        .background(p.blue)
                        .cornerRadius(14)
                    }
                    .disabled(isConnecting || host.trimmingCharacters(in: .whitespaces).isEmpty)
                    .padding(.top, 4)
                }
                .padding(20)
                .background(p.surface)
                .cornerRadius(22)
                .overlay(RoundedRectangle(cornerRadius: 22).stroke(p.border, lineWidth: 1))

                Text("Local router connection · Credentials stay on this device")
                    .font(.caption2)
                    .foregroundColor(p.text3)
                    .multilineTextAlignment(.center)
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 24)
        }
        .background(p.bg.ignoresSafeArea())
    }

    private func field(_ label: String, text: Binding<String>, placeholder: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label).font(.caption.weight(.medium)).foregroundColor(p.text2)
            TextField(placeholder, text: text)
                .foregroundColor(p.text1)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .padding(12)
                .background(p.bg.opacity(0.5))
                .cornerRadius(12)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(p.border, lineWidth: 1))
        }
    }
}
