import SwiftUI

private let starField: [(Float, Float, Float)] = (0..<220).map { _ in
    (Float.random(in: -Float.pi...Float.pi), asin(Float.random(in: -0.95...0.95)), Float.random(in: 0...1))
}

struct RootView: View {
    @StateObject private var model = AppModel()

    var body: some View {
        GeometryReader { geo in
            ZStack {
                background
                if model.passthrough {
                    ARBackground(session: model.ar.session)
                        .allowsHitTesting(false)
                }
                lookLayer
                windowsLayer
                dockLayer
                hud
                overlay(geo.size)
            }
            .frame(width: geo.size.width, height: geo.size.height)
            .simultaneousGesture(
                DragGesture(minimumDistance: 0, coordinateSpace: .global)
                    .onChanged { model.ray = $0.location }
                    .onEnded { _ in model.ray = nil }
            )
            .onAppear { model.setup(size: geo.size) }
            .onChange(of: geo.size) { model.setup(size: $0) }
        }
        .ignoresSafeArea()
        .environmentObject(model)
        .statusBarHidden(true)
        .persistentSystemOverlays(.hidden)
    }

    // MARK: фон

    private var background: some View {
        ZStack {
            LinearGradient(colors: [Q.bgTop, Q.bgBottom], startPoint: .top, endPoint: .bottom)
            StarsView(cam: model.cam, focal: model.focal)
        }
        .id(model.themeRev)
    }

    /// Пустой фон, за который можно «повернуть голову» пальцем.
    private var lookLayer: some View {
        Color.clear
            .contentShape(Rectangle())
            .gesture(
                DragGesture(minimumDistance: 2)
                    .onChanged { model.look(translation: $0.translation, ended: false) }
                    .onEnded { _ in model.look(translation: .zero, ended: true) }
            )
    }

    // MARK: окна

    private var windowsLayer: some View {
        ForEach(Win.allCases.filter { $0.framed }) { w in
            windowFrame(w)
        }
    }

    @ViewBuilder
    private func windowFrame(_ w: Win) -> some View {
        if let s = model.wins[w], s.running {
            let base = model.sizeOf(w)
            let k: CGFloat = s.big ? 1.22 : 1
            let size = CGSize(width: base.width * k, height: base.height * k)
            let barEl = s.el - atan(Float(size.height / 2 + 30) / Float(model.focal))
            let barSize = CGSize(width: max(size.width * 0.5, 240), height: 38)
            let pres: CGFloat = s.open ? 1 : 0

            SpacePanel(cam: model.cam, focal: model.focal, az: s.az, el: s.el, size: size, space: "w-\(w.rawValue)", presence: pres) {
                content(for: w)
            }
            .zIndex(s.z)
            .animation(.easeOut(duration: 0.2), value: s.open)
            .simultaneousGesture(TapGesture().onEnded { model.front(w) })

            SpacePanel(cam: model.cam, focal: model.focal, az: s.az, el: barEl, size: barSize, space: "b-\(w.rawValue)", presence: pres) {
                WindowBar(win: w)
            }
            .zIndex(s.z + 0.5)
            .animation(.easeOut(duration: 0.2), value: s.open)
            .gesture(
                DragGesture(minimumDistance: 3, coordinateSpace: .global)
                    .onChanged { model.dragChanged(.win(w), $0.location) }
                    .onEnded { _ in model.dragEnded() }
            )
        }
    }

    @ViewBuilder
    private func content(for w: Win) -> some View {
        switch w {
        case .library: LibraryView()
        case .camera: CameraApp(ar: model.ar)
        case .browser: BrowserApp()
        case .notes: NotesApp()
        case .calc: CalcApp()
        case .chat: ChatApp()
        case .friends: FriendsApp()
        case .settings: EmptyView()
        }
    }

    // MARK: док

    private var dockLayer: some View {
        Group {
            SpacePanel(
                cam: model.cam, focal: model.focal, az: model.dockAz, el: model.dockEl,
                size: CGSize(width: max(model.screen.width * 0.54, 640), height: 58), space: "dock"
            ) {
                DockView()
            }
            .zIndex(10_000)

            SpacePanel(
                cam: model.cam, focal: model.focal, az: model.dockAz, el: model.dockEl + model.elOf(-44),
                size: CGSize(width: 150, height: 28), space: "handle"
            ) {
                HandleView()
            }
            .zIndex(10_000)
            .gesture(
                DragGesture(minimumDistance: 3, coordinateSpace: .global)
                    .onChanged { model.dragChanged(.dock, $0.location) }
                    .onEnded { _ in model.dragEnded() }
            )

            SpacePanel(
                cam: model.cam, focal: model.focal, az: model.dockAz, el: model.dockEl + model.elOf(140),
                size: CGSize(width: 340, height: 200), space: "quick", presence: model.quick ? 1 : 0
            ) {
                QuickSettingsView()
            }
            .zIndex(10_001)
            .animation(.easeOut(duration: 0.2), value: model.quick)
        }
    }

    // MARK: нижняя строка

    private var hud: some View {
        VStack {
            Spacer()
            if let t = model.toast {
                Text(t)
                    .font(.system(size: 13))
                    .foregroundColor(Q.textPrimary)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .background(Q.panel)
                    .clipShape(Capsule())
            }
            HStack(spacing: 10) {
                chip("scope", model.cam.gyroEnabled ? "Гироскоп: вкл" : "Гироскоп: выкл") { model.cam.toggleGyro() }
                chip("hand.raised.fill", model.handsOn ? "Руки: вкл" : "Руки: выкл") { model.handsOn.toggle() }
                chip("move.3d", model.sixDoF ? "6DoF: вкл" : "6DoF: выкл") { model.sixDoF.toggle() }
                chip("scope", "Центрировать") { model.cam.recenter() }
                chip("eye.fill", model.passthrough ? "Passthrough: вкл" : "Passthrough: выкл") { model.passthrough.toggle() }
            }
            .padding(.bottom, 14)
        }
        .zIndex(20_000)
    }

    private func chip(_ symbol: String, _ label: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 6) {
                Image(systemName: symbol).font(.system(size: 13))
                Text(label).font(.system(size: 13))
            }
            .foregroundColor(Q.textPrimary)
            .padding(.horizontal, 16)
            .padding(.vertical, 8)
            .background(Q.panel)
            .clipShape(Capsule())
            .overlay(Capsule().stroke(Q.panelStroke, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    // MARK: руки, контроллеры, луч

    private func overlay(_ size: CGSize) -> some View {
        let poses = model.controllerPoses()
        return ZStack {
            ControllersView(left: poses?.left, right: poses?.right, size: size)
                .allowsHitTesting(false)
            HandOverlay(model: model, ar: model.ar, size: size, origin: poses?.origin ?? CGPoint(x: size.width / 2, y: size.height + 24))
                .allowsHitTesting(false)
        }
        .zIndex(30_000)
    }
}

/// Звёзды на фоне: далёкие, не смещаются при шаге.
struct StarsView: View {
    @ObservedObject var cam: SpatialCamera
    let focal: CGFloat

    var body: some View {
        Canvas { ctx, size in
            let _ = cam.rev
            for (az, el, s) in starField {
                guard let p = cam.project(az: az, el: el, focal: Float(size.width * 0.62), far: true) else { continue }
                let x = size.width / 2 + CGFloat(p.x)
                let y = size.height / 2 + CGFloat(p.y)
                if x < -10 || x > size.width + 10 || y < -10 || y > size.height + 10 { continue }
                let r = CGFloat(0.8 + 1.4 * s)
                let rect = CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2)
                ctx.fill(Path(ellipseIn: rect), with: .color(Color.white.opacity(Double(0.10 + 0.35 * s))))
            }
        }
        .allowsHitTesting(false)
    }
}

/// Скелет руки (только с Passthrough), курсор и луч.
struct HandOverlay: View {
    @ObservedObject var model: AppModel
    @ObservedObject var ar: ARManager
    let size: CGSize
    let origin: CGPoint

    private static let bones: [(Int, Int)] = [
        (0, 1), (1, 2), (2, 3), (3, 4), (0, 5), (5, 6), (6, 7), (7, 8),
        (5, 9), (9, 10), (10, 11), (11, 12), (9, 13), (13, 14), (14, 15), (15, 16),
        (13, 17), (17, 18), (18, 19), (19, 20), (0, 17)
    ]

    var body: some View {
        Canvas { ctx, _ in
            if model.handsOn && model.passthrough && ar.handPresent {
                for (a, b) in HandOverlay.bones {
                    var path = Path()
                    path.move(to: model.handScreen(a))
                    path.addLine(to: model.handScreen(b))
                    ctx.stroke(path, with: .color(Color.white.opacity(0.85)), lineWidth: 2)
                }
                for i in 0..<21 {
                    let p = model.handScreen(i)
                    ctx.fill(Path(ellipseIn: CGRect(x: p.x - 3, y: p.y - 3, width: 6, height: 6)), with: .color(Q.accent))
                }
            }
            if model.handsOn, let p = model.handPtr {
                let a = model.handPinch ? 0.5 : 0.2
                ctx.fill(Path(ellipseIn: CGRect(x: p.x - 16, y: p.y - 16, width: 32, height: 32)), with: .color(Color.white.opacity(a)))
                ctx.fill(Path(ellipseIn: CGRect(x: p.x - 4, y: p.y - 4, width: 8, height: 8)), with: .color(.white))
            }
            if let p = model.ray {
                var path = Path()
                path.move(to: origin)
                path.addLine(to: p)
                ctx.stroke(path, with: .color(Color.white.opacity(0.55)), lineWidth: 1.5)
                ctx.fill(Path(ellipseIn: CGRect(x: p.x - 14, y: p.y - 14, width: 28, height: 28)), with: .color(Color.white.opacity(0.25)))
                ctx.fill(Path(ellipseIn: CGRect(x: p.x - 4, y: p.y - 4, width: 8, height: 8)), with: .color(.white))
            }
        }
    }
}
