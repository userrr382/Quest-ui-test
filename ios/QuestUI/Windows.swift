import SwiftUI

/// Встроенные приложения. settings: не окно, а быстрые настройки над доком.
enum Win: String, CaseIterable, Identifiable {
    case library, camera, browser, notes, calc, chat, friends, settings

    var id: String { rawValue }

    var title: String {
        switch self {
        case .library: return "Главное меню"
        case .camera: return "Камера"
        case .browser: return "Браузер"
        case .notes: return "Заметки"
        case .calc: return "Калькулятор"
        case .chat: return "Сообщения"
        case .friends: return "Друзья"
        case .settings: return "Настройки"
        }
    }

    var symbol: String {
        switch self {
        case .library: return "square.grid.2x2.fill"
        case .camera: return "camera.fill"
        case .browser: return "globe"
        case .notes: return "note.text"
        case .calc: return "plus.forwardslash.minus"
        case .chat: return "bubble.left.and.bubble.right.fill"
        case .friends: return "person.2.fill"
        case .settings: return "gearshape.fill"
        }
    }

    var colors: [Color] {
        switch self {
        case .library: return [Color(argb: 0xFF4F8CFF), Color(argb: 0xFF2B5FE0)]
        case .camera: return [Color(argb: 0xFFFF5D7A), Color(argb: 0xFFE02B57)]
        case .browser: return [Color(argb: 0xFF2FD6C0), Color(argb: 0xFF0E9E94)]
        case .notes: return [Color(argb: 0xFFFFA24A), Color(argb: 0xFFF2711C)]
        case .calc: return [Color(argb: 0xFF3A3D46), Color(argb: 0xFF16181D)]
        case .chat: return [Color(argb: 0xFFA06BFF), Color(argb: 0xFF6B3FE0)]
        case .friends: return [Color(argb: 0xFF59C2FF), Color(argb: 0xFF2B86D6)]
        case .settings: return [Color(argb: 0xFF8A93A3), Color(argb: 0xFF596070)]
        }
    }

    var framed: Bool { self != .settings }
}

/// Положение и состояние окна в пространстве (az/el в радианах на сфере вокруг головы).
struct WinState {
    var running = false
    var open = false
    var big = false
    var az: Float = 0
    var el: Float = 0
    var z: Double = 0
}

/// Правило нажатия для руки: прямоугольник элемента в координатах панели и действие.
final class HitRegistry {
    struct Target {
        var rect: CGRect
        var action: () -> Void
    }

    private var map: [String: [String: Target]] = [:]

    func set(_ space: String, _ id: String, _ rect: CGRect, _ action: @escaping () -> Void) {
        map[space, default: [:]][id] = Target(rect: rect, action: action)
    }

    func remove(_ space: String, _ id: String) {
        map[space]?[id] = nil
    }

    func hit(_ space: String, _ p: CGPoint) -> Target? {
        guard let t = map[space] else { return nil }
        return t.values.first { $0.rect.contains(p) }
    }
}

private struct PanelSpaceKey: EnvironmentKey {
    static let defaultValue: String = ""
}

extension EnvironmentValues {
    var panelSpace: String {
        get { self[PanelSpaceKey.self] }
        set { self[PanelSpaceKey.self] = newValue }
    }
}

/// Элемент, который можно нажать и пальцем, и щипком руки.
struct HitModifier: ViewModifier {
    let id: String
    let action: () -> Void
    @Environment(\.panelSpace) private var space
    @EnvironmentObject private var model: AppModel

    func body(content: Content) -> some View {
        content
            .background(
                GeometryReader { g in
                    let f = g.frame(in: .named(space))
                    Color.clear
                        .onAppear { model.hits.set(space, id, f, action) }
                        .onChange(of: f) { nf in model.hits.set(space, id, nf, action) }
                        .onDisappear { model.hits.remove(space, id) }
                }
            )
    }
}

extension View {
    func hit(_ id: String, _ action: @escaping () -> Void) -> some View {
        modifier(HitModifier(id: id, action: action))
    }
}

/// Кнопка: работает от касания и регистрируется для руки.
struct TapButton<Label: View>: View {
    let id: String
    let action: () -> Void
    let label: Label

    init(_ id: String, action: @escaping () -> Void, @ViewBuilder label: () -> Label) {
        self.id = id
        self.action = action
        self.label = label()
    }

    var body: some View {
        Button(action: action) { label }
            .buttonStyle(.plain)
            .hit(id, action)
    }
}
