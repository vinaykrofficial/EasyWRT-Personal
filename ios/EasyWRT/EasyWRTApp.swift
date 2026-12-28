import SwiftUI

@main
struct EasyWRTApp: App {
    @Environment(\.colorScheme) private var systemScheme
    private let store = EasyWrtStore()

    @State private var themeMode: ThemeMode = .system
    @State private var config = RouterConfig()
    @State private var client: UbusClient? = nil
    @State private var isConnecting = false
    @State private var isAutoConnecting = false
    @State private var loginError: String? = nil
    @State private var showOnboarding = false

    private var activePalette: UnifiPalette {
        switch themeMode {
        case .light: return .light
        case .dark: return .dark
        case .amoled: return .amoled
        case .system: return systemScheme == .dark ? .dark : .light
        }
    }

    var body: some Scene {
        WindowGroup {
            Group {
                if let activeClient = client {
                    MainTabView(
                        client: activeClient,
                        store: store,
                        themeMode: $themeMode,
                        onThemeChange: {
                            themeMode = $0
                            store.saveTheme($0)
                        },
                        onLogout: {
                            store.clearPassword()
                            client = nil
                            loginError = nil
                        }
                    )
                } else if isAutoConnecting {
                    ConnectingView(routerLabel: config.profileName.isEmpty ? config.host : config.profileName, isRemote: false)
                } else if showOnboarding {
                    OnboardingView {
                        store.setOnboardingSeen(true)
                        showOnboarding = false
                    }
                } else {
                    LoginView(
                        initial: config,
                        isConnecting: isConnecting,
                        error: loginError,
                        onShowIntro: { showOnboarding = true },
                        onConnect: { next in
                            Task {
                                isConnecting = true
                                loginError = nil
                                let u = UbusClient(config: next)
                                do {
                                    _ = try await u.login()
                                    config = next
                                    store.saveConfig(next)
                                    client = u
                                } catch {
                                    loginError = error.localizedDescription
                                }
                                isConnecting = false
                            }
                        }
                    )
                }
            }
            .environment(\.palette, activePalette)
            .preferredColorScheme(themeMode == .light ? .light : (themeMode == .system ? nil : .dark))
            .task {
                themeMode = store.loadTheme()
                config = store.loadConfig()
                showOnboarding = !store.hasSeenOnboarding() && config.password.isEmpty
                if !config.password.isEmpty && client == nil {
                    isAutoConnecting = true
                    let u = UbusClient(config: config)
                    do {
                        _ = try await u.login()
                        client = u
                    } catch {
                        loginError = error.localizedDescription
                    }
                    isAutoConnecting = false
                }
            }
        }
    }
}
