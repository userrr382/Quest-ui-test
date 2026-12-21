import SwiftUI

extension Color {
    init(argb: UInt32) {
        let a = Double((argb >> 24) & 0xFF) / 255
        let r = Double((argb >> 16) & 0xFF) / 255
        let g = Double((argb >> 8) & 0xFF) / 255
        let b = Double(argb & 0xFF) / 255
        self.init(.sRGB, red: r, green: g, blue: b, opacity: a)
    }
}

/// Палитра в духе Horizon OS: тёмные матовые панели с тонкой обводкой.
enum Q {
    static var dark = true

    static var bgTop: Color { dark ? Color(argb: 0xFF16181D) : Color(argb: 0xFF39352F) }
    static var bgBottom: Color { dark ? Color(argb: 0xFF07080A) : Color(argb: 0xFF1C1A17) }
    static var panel: Color { dark ? Color(argb: 0xEB1F2127) : Color(argb: 0xF2F4F5F7) }
    static var panelStroke: Color { dark ? Color(argb: 0x2BFFFFFF) : Color(argb: 0x22000000) }
    static var pill: Color { dark ? Color(argb: 0x1FFFFFFF) : Color(argb: 0x14000000) }
    static var pillSelected: Color { dark ? Color(argb: 0xFFE9EBEF) : Color(argb: 0xFF1B1D22) }
    static var onSelected: Color { dark ? Color(argb: 0xFF111318) : Color(argb: 0xFFF4F5F7) }
    static var textPrimary: Color { dark ? Color(argb: 0xFFF2F4F7) : Color(argb: 0xFF15171B) }
    static var textSecondary: Color { dark ? Color(argb: 0xFF9EA5B1) : Color(argb: 0xFF666C77) }
    static var divider: Color { dark ? Color(argb: 0x33FFFFFF) : Color(argb: 0x26000000) }
    static let accent = Color(argb: 0xFF3B82F6)
}

/// Фон панели: скруглённая матовая плашка с обводкой.
struct PanelBackground: ViewModifier {
    var radius: CGFloat = 28
    func body(content: Content) -> some View {
        content
            .background(Q.panel)
            .clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: radius, style: .continuous).stroke(Q.panelStroke, lineWidth: 1))
    }
}

extension View {
    func panelBackground(_ radius: CGFloat = 28) -> some View { modifier(PanelBackground(radius: radius)) }
}
