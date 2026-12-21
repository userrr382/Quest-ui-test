import SwiftUI

// MARK: строка окна

struct WindowBar: View {
    @EnvironmentObject var model: AppModel
    let win: Win

    var body: some View {
        HStack(spacing: 8) {
            Text(win.title)
                .font(.system(size: 13, weight: .medium))
                .foregroundColor(Q.textPrimary)
                .lineLimit(1)
                .padding(.leading, 6)
            Spacer(minLength: 4)
            barButton("more", "ellipsis") { model.toggleTheme() }
            barButton("big", "arrow.up.left.and.arrow.down.right") { model.toggleBig(win) }
            barButton("min", "minus") { model.minimize(win) }
            barButton("close", "xmark") { model.close(win) }
        }
        .padding(.horizontal, 8)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .panelBackground(19)
    }

    private func barButton(_ id: String, _ symbol: String, _ action: @escaping () -> Void) -> some View {
        TapButton(id, action: action) {
            Image(systemName: symbol)
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(Q.textPrimary)
                .frame(width: 26, height: 26)
                .background(Q.pill)
                .clipShape(Circle())
        }
    }
}

// MARK: док

struct DockView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        HStack(spacing: 10) {
            TapButton("profile", action: { model.toggleTheme() }) {
                Circle()
                    .fill(LinearGradient(colors: [Color(argb: 0xFF7A4BF7), Color(argb: 0xFF4A5AB8)], startPoint: .topLeading, endPoint: .bottomTrailing))
                    .frame(width: 38, height: 38)
            }
            Rectangle().fill(Q.divider).frame(width: 1, height: 28)
            ForEach(Win.allCases) { w in
                dockIcon(w)
            }
            Rectangle().fill(Q.divider).frame(width: 1, height: 28)
            TapButton("apps", action: { model.showAllApps() }) {
                Image(systemName: "square.grid.3x3.fill")
                    .font(.system(size: 16))
                    .foregroundColor(Q.textPrimary)
                    .frame(width: 38, height: 38)
                    .background(Q.pill)
                    .clipShape(Circle())
            }
            TapButton("status", action: { model.quick.toggle() }) {
                HStack(spacing: 6) {
                    Text(Date(), style: .time)
                        .font(.system(size: 12, weight: .medium))
                    Image(systemName: "wifi")
                        .font(.system(size: 12))
                }
                .foregroundColor(Q.textPrimary)
                .padding(.horizontal, 12)
                .frame(height: 38)
                .background(Q.pill)
                .clipShape(Capsule())
            }
        }
        .padding(.horizontal, 10)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .panelBackground(29)
    }

    private func dockIcon(_ w: Win) -> some View {
        let running = (model.wins[w]?.running ?? false) || (w == .settings && model.quick)
        return TapButton("dock-\(w.rawValue)", action: { model.toggle(w) }) {
            VStack(spacing: 3) {
                Image(systemName: w.symbol)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundColor(.white)
                    .frame(width: 38, height: 38)
                    .background(LinearGradient(colors: w.colors, startPoint: .topLeading, endPoint: .bottomTrailing))
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                Circle()
                    .fill(running ? Q.textPrimary : Color.clear)
                    .frame(width: 4, height: 4)
            }
        }
    }
}

struct HandleView: View {
    var body: some View {
        ZStack {
            Capsule().fill(Color.white.opacity(0.85)).frame(width: 110, height: 5)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .contentShape(Rectangle())
    }
}

// MARK: библиотека (центральное меню)

struct LibraryView: View {
    @EnvironmentObject var model: AppModel
    private let tabs = ["Всё", "Встроенные"]
    private let apps: [Win] = [.camera, .browser, .notes, .calc, .chat, .friends]

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                ForEach(0..<tabs.count, id: \.self) { i in
                    let sel = model.selectedTab == i
                    TapButton("tab\(i)", action: { model.selectedTab = i }) {
                        Text(tabs[i])
                            .font(.system(size: 14, weight: .medium))
                            .foregroundColor(sel ? Q.onSelected : Q.textPrimary)
                            .padding(.horizontal, 18)
                            .padding(.vertical, 9)
                            .background(sel ? Q.pillSelected : Q.pill)
                            .clipShape(Capsule())
                    }
                }
                Spacer()
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 15))
                    .foregroundColor(Q.textPrimary)
                    .frame(width: 36, height: 36)
                    .background(Q.pill)
                    .clipShape(Circle())
            }
            .padding(.horizontal, 26)
            .padding(.top, 20)
            .padding(.bottom, 14)

            ScrollView {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 130), spacing: 16)], spacing: 16) {
                    ForEach(apps) { w in
                        TapButton("tile-\(w.rawValue)", action: { model.launch(w) }) {
                            VStack(alignment: .leading, spacing: 8) {
                                Image(systemName: w.symbol)
                                    .font(.system(size: 34, weight: .semibold))
                                    .foregroundColor(.white)
                                    .frame(maxWidth: .infinity)
                                    .aspectRatio(1.55, contentMode: .fit)
                                    .background(LinearGradient(colors: w.colors, startPoint: .topLeading, endPoint: .bottomTrailing))
                                    .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                                VStack(alignment: .leading, spacing: 0) {
                                    Text(w.title)
                                        .font(.system(size: 14, weight: .medium))
                                        .foregroundColor(Q.textPrimary)
                                    Text("Встроенное")
                                        .font(.system(size: 11))
                                        .foregroundColor(Q.textSecondary)
                                }
                                .padding(.horizontal, 4)
                            }
                        }
                    }
                }
                .padding(.horizontal, 26)
                .padding(.bottom, 26)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .panelBackground(32)
    }
}

// MARK: быстрые настройки

struct QuickSettingsView: View {
    @EnvironmentObject var model: AppModel
    @State private var wifi = true
    @State private var bt = true
    @State private var dnd = false
    @State private var bright = Double(UIScreen.main.brightness)

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Text("Быстрые настройки")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(Q.textPrimary)
                Spacer()
                TapButton("qs-close", action: { model.quick = false }) {
                    Image(systemName: "xmark")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundColor(Q.textPrimary)
                        .frame(width: 26, height: 26)
                        .background(Q.pill)
                        .clipShape(Circle())
                }
            }
            HStack(spacing: 8) {
                tile("wifi", "Wi-Fi", wifi) { wifi.toggle() }
                tile("bluetooth", "Bluetooth", bt) { bt.toggle() }
                tile("moon.fill", "Не беспокоить", dnd) { dnd.toggle() }
                tile("eye.fill", "Passthrough", model.passthrough) { model.passthrough.toggle() }
            }
            HStack(spacing: 10) {
                Image(systemName: "sun.max.fill").foregroundColor(Q.textPrimary)
                Slider(value: $bright, in: 0.05...1)
                    .onChange(of: bright) { UIScreen.main.brightness = CGFloat($0) }
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .panelBackground(28)
    }

    private func tile(_ symbol: String, _ label: String, _ on: Bool, _ action: @escaping () -> Void) -> some View {
        TapButton("qs-\(label)", action: action) {
            VStack(spacing: 6) {
                Image(systemName: symbol).font(.system(size: 16))
                Text(label)
                    .font(.system(size: 9.5, weight: .medium))
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            }
            .foregroundColor(on ? Q.onSelected : Q.textPrimary)
            .frame(maxWidth: .infinity)
            .frame(height: 62)
            .background(on ? Q.pillSelected : Q.pill)
            .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
        }
    }
}
