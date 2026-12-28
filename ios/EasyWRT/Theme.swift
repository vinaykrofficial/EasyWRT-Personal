import SwiftUI

struct UnifiPalette {
    let isDark: Bool
    let bg: Color
    let surface: Color
    let surfaceAlt: Color
    let border: Color
    let text1: Color
    let text2: Color
    let text3: Color
    let blue: Color
    let green: Color
    let red: Color
    let amber: Color

    static let light = UnifiPalette(
        isDark: false,
        bg: Color(red: 0.96, green: 0.97, blue: 0.98),
        surface: .white,
        surfaceAlt: Color(red: 0.93, green: 0.95, blue: 0.97),
        border: Color(red: 0.89, green: 0.91, blue: 0.94),
        text1: Color(red: 0.04, green: 0.07, blue: 0.13),
        text2: Color(red: 0.35, green: 0.41, blue: 0.47),
        text3: Color(red: 0.55, green: 0.60, blue: 0.66),
        blue: Color(red: 0.00, green: 0.44, blue: 1.00),
        green: Color(red: 0.02, green: 0.59, blue: 0.41),
        red: Color(red: 0.86, green: 0.15, blue: 0.15),
        amber: Color(red: 0.85, green: 0.47, blue: 0.02)
    )

    static let dark = UnifiPalette(
        isDark: true,
        bg: Color(red: 0.04, green: 0.05, blue: 0.07),
        surface: Color(red: 0.08, green: 0.10, blue: 0.13),
        surfaceAlt: Color(red: 0.12, green: 0.15, blue: 0.19),
        border: Color(red: 0.16, green: 0.20, blue: 0.25),
        text1: Color(red: 0.97, green: 0.98, blue: 0.99),
        text2: Color(red: 0.65, green: 0.71, blue: 0.79),
        text3: Color(red: 0.44, green: 0.50, blue: 0.58),
        blue: Color(red: 0.23, green: 0.58, blue: 1.00),
        green: Color(red: 0.20, green: 0.83, blue: 0.60),
        red: Color(red: 0.97, green: 0.44, blue: 0.44),
        amber: Color(red: 0.98, green: 0.75, blue: 0.14)
    )

    static let amoled = UnifiPalette(
        isDark: true,
        bg: .black,
        surface: Color(red: 0.06, green: 0.07, blue: 0.09),
        surfaceAlt: Color(red: 0.11, green: 0.13, blue: 0.16),
        border: Color(red: 0.15, green: 0.18, blue: 0.22),
        text1: .white,
        text2: Color(red: 0.68, green: 0.74, blue: 0.82),
        text3: Color(red: 0.46, green: 0.52, blue: 0.60),
        blue: Color(red: 0.23, green: 0.58, blue: 1.00),
        green: Color(red: 0.20, green: 0.83, blue: 0.60),
        red: Color(red: 0.97, green: 0.44, blue: 0.44),
        amber: Color(red: 0.98, green: 0.75, blue: 0.14)
    )
}

private struct PaletteKey: EnvironmentKey {
    static let defaultValue: UnifiPalette = .dark
}

extension EnvironmentValues {
    var palette: UnifiPalette {
        get { self[PaletteKey.self] }
        set { self[PaletteKey.self] = newValue }
    }
}
