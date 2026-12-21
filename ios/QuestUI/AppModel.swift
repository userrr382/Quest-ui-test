import SwiftUI
import UIKit
import simd

enum DragTarget: Equatable {
    case win(Win)
    case dock
}

/// Положение модели контроллера на экране.
struct CPose {
    var x: CGFloat
    var y: CGFloat
    var size: CGFloat
    var yaw: Float
    var pitch: Float
    var roll: Float

    var orientation: simd_quatf {
        let qz = simd_quatf(angle: roll, axis: SIMD3<Float>(0, 0, 1))
        let qx = simd_quatf(angle: pitch, axis: SIMD3<Float>(1, 0, 0))
        let qy = simd_quatf(angle: yaw, axis: SIMD3<Float>(0, 1, 0))
        return qz * qx * qy
    }

    /// Верх «кольца» контроллера: отсюда выходит луч.
    var tip: CGPoint {
        let v = orientation.act(SIMD3<Float>(0.05, 0.42, 0))
        return CGPoint(x: x + CGFloat(v.x) * size, y: y - CGFloat(v.y) * size)
    }
}

final class AppModel: ObservableObject {
    let cam = SpatialCamera()
    let ar = ARManager()
    let hits = HitRegistry()

    @Published var wins: [Win: WinState] = [:]
    @Published var dockAz: Float = 0
    @Published var dockEl: Float = -0.31
    @Published var selectedTab = 0
    @Published var ray: CGPoint?
    @Published var handPtr: CGPoint?
    @Published var handPinch = false
    @Published var toast: String?
    @Published var themeRev = 0

    @Published var passthrough = false { didSet { updateAR() } }
    @Published var handsOn = false { didSet { updateAR() } }
    @Published var sixDoF = false { didSet { sixDoFChanged() } }

    var screen = CGSize(width: 800, height: 400)
    private var topZ = 1.0
    private var placed = false
    private var dragTarget: DragTarget?
    private var grab = CGPoint.zero
    private var lastLook = CGSize.zero

    // рука
    private var smooth: CGPoint?
    private var pinching = false
    private var pinchDrag = false

    var focal: CGFloat { screen.width * 0.62 }

    // MARK: запуск

    func setup(size: CGSize) {
        screen = size
        if placed { return }
        placed = true
        for w in Win.allCases where w.framed { wins[w] = WinState() }
        var lib = WinState()
        lib.running = true
        lib.open = true
        lib.el = elOf(size.height * 0.05)
        wins[.library] = lib
        dockEl = elOf(-(size.height * 0.2) - 88)

        ar.onPose = { [weak self] m, p in self?.cam.onAr(m, p) }
        ar.onHand = { [weak self] in self?.handUpdate() }
        cam.start()
        UIApplication.shared.isIdleTimerDisabled = true
    }

    func elOf(_ pts: CGFloat) -> Float {
        atan(Float(pts) / Float(focal))
    }

    func sizeOf(_ w: Win) -> CGSize {
        let mw = screen.width * 0.54
        let mh = screen.height * 0.5
        switch w {
        case .camera: return CGSize(width: mw * 0.78, height: mh * 0.92)
        case .notes: return CGSize(width: 270, height: 300)
        case .calc: return CGSize(width: 250, height: 350)
        case .chat, .friends: return CGSize(width: 210, height: mh * 1.1)
        default: return CGSize(width: mw, height: mh)
        }
    }

    // MARK: окна

    private func place(_ s: inout WinState) {
        let a = cam.unproject(x: 0, y: 0, focal: Float(focal))
        s.az = a.az
        s.el = min(max(a.el + elOf(36), -1.2), 1.2)
    }

    func front(_ w: Win) {
        topZ += 1
        wins[w]?.z = topZ
    }

    static let settingsTab = 2

    /// Отслеживание головы: 0 = касание, 1 = 3DoF (гироскоп), 2 = 6DoF (ARKit).
    var trackMode: Int { sixDoF ? 2 : (cam.gyroEnabled ? 1 : 0) }

    func setTrack(_ m: Int) {
        switch m {
        case 0:
            sixDoF = false
            if cam.gyroEnabled { cam.toggleGyro() }
        case 1:
            sixDoF = false
            if cam.gyroEnabled { cam.recenter() } else { cam.toggleGyro() }
        default:
            if !cam.gyroEnabled { cam.toggleGyro() }
            sixDoF = true
        }
        objectWillChange.send()
    }

    var settingsOpen: Bool {
        guard let s = wins[.library] else { return false }
        return s.running && s.open && selectedTab == AppModel.settingsTab
    }

    func launch(_ w: Win) {
        if w == .settings { selectedTab = AppModel.settingsTab; launch(.library); return }
        guard var s = wins[w] else { return }
        if !s.open { place(&s) }
        s.running = true
        s.open = true
        wins[w] = s
        front(w)
        updateAR()
    }

    func toggle(_ w: Win) {
        if w == .settings {
            if settingsOpen { wins[.library]?.open = false; updateAR() } else { launch(.settings) }
            return
        }
        if wins[w]?.open == true {
            wins[w]?.open = false
            updateAR()
        } else {
            launch(w)
        }
    }

    func minimize(_ w: Win) {
        wins[w]?.open = false
        updateAR()
    }

    func close(_ w: Win) {
        wins[w] = WinState()
        updateAR()
    }

    func toggleBig(_ w: Win) {
        wins[w]?.big.toggle()
    }

    func toggleTheme() {
        Q.dark.toggle()
        themeRev += 1
    }

    func showAllApps() {
        selectedTab = 1
        launch(.library)
    }

    // MARK: камера и AR

    private func updateAR() {
        let camOpen = wins[.camera].map { $0.running && $0.open } ?? false
        ar.wantHands = handsOn
        ar.wantPose = sixDoF
        ar.wantPreview = camOpen && !passthrough
        ar.setRunning(passthrough || handsOn || sixDoF || camOpen)
    }

    private func sixDoFChanged() {
        if !sixDoF { cam.arStop() }
        updateAR()
    }

    func takePhoto() {
        if let img = ar.snapshot() {
            UIImageWriteToSavedPhotosAlbum(img, nil, nil, nil)
            showToast("Фото сохранено в «Фото»")
        } else {
            showToast("Камера ещё не готова")
        }
    }

    func showToast(_ s: String) {
        toast = s
        DispatchQueue.main.asyncAfter(deadline: .now() + 2) { [weak self] in
            if self?.toast == s { self?.toast = nil }
        }
    }

    // MARK: перетаскивание

    private func center(of t: DragTarget) -> (az: Float, el: Float) {
        switch t {
        case .win(let w): return (wins[w]?.az ?? 0, wins[w]?.el ?? 0)
        case .dock: return (dockAz, dockEl)
        }
    }

    func dragChanged(_ t: DragTarget, _ finger: CGPoint) {
        if dragTarget != t {
            let c = center(of: t)
            guard let p = cam.project(az: c.az, el: c.el, focal: Float(focal)) else { return }
            grab = CGPoint(
                x: finger.x - screen.width / 2 - CGFloat(p.x),
                y: finger.y - screen.height / 2 - CGFloat(p.y)
            )
            dragTarget = t
            if case .win(let w) = t { front(w) }
        }
        move(t, finger)
    }

    func dragEnded() {
        dragTarget = nil
    }

    private func move(_ t: DragTarget, _ finger: CGPoint) {
        let a = cam.unproject(
            x: Float(finger.x - screen.width / 2 - grab.x),
            y: Float(finger.y - screen.height / 2 - grab.y),
            focal: Float(focal)
        )
        let az = wrapPi(a.az)
        let el = min(max(a.el, -1.2), 1.2)
        switch t {
        case .win(let w):
            wins[w]?.az = az
            wins[w]?.el = el
        case .dock:
            dockAz = az
            dockEl = el
        }
    }

    /// Осмотр пальцем по пустому фону.
    func look(translation: CGSize, ended: Bool) {
        if ended { lastLook = .zero; return }
        let dx = translation.width - lastLook.width
        let dy = translation.height - lastLook.height
        lastLook = translation
        cam.drag(dxRad: Float(dx / screen.width) * 1.4, dyRad: Float(dy / screen.height) * 0.9)
    }

    // MARK: рука

    func handScreen(_ i: Int) -> CGPoint {
        let p = ar.handPoints[i]
        let w = screen.width
        let h = screen.height
        if !passthrough { return CGPoint(x: p.x * w, y: p.y * h) }
        let fw = max(ar.frameSize.width, 1)
        let fh = max(ar.frameSize.height, 1)
        let sc = max(w / fw, h / fh)
        return CGPoint(x: p.x * fw * sc - (fw * sc - w) / 2, y: p.y * fh * sc - (fh * sc - h) / 2)
    }

    private func handUpdate() {
        guard handsOn else { return }
        if !ar.handPresent {
            if pinching { pinchUp() }
            handPtr = nil
            handPinch = false
            smooth = nil
            return
        }
        let p4 = handScreen(4)
        let p8 = handScreen(8)
        let mid = CGPoint(x: (p4.x + p8.x) / 2, y: (p4.y + p8.y) / 2)
        var sm = mid
        if let prev = smooth {
            sm = CGPoint(x: prev.x + (mid.x - prev.x) * 0.55, y: prev.y + (mid.y - prev.y) * 0.55)
        }
        smooth = sm
        let ratio = ar.pinchRatio()
        let pinch = pinching ? ratio < 0.55 : ratio < 0.33
        handPtr = sm
        handPinch = pinch
        if pinch && !pinching {
            pinching = true
            ray = sm
            pinchDown(sm)
        } else if pinch {
            ray = sm
            if pinchDrag, let t = dragTarget { move(t, sm) }
        } else if !pinch && pinching {
            pinchUp()
        }
    }

    private func pinchUp() {
        pinching = false
        pinchDrag = false
        ray = nil
        dragEnded()
    }

    private struct HitPanel {
        var space: String
        var az: Float
        var el: Float
        var size: CGSize
        var z: Double
        var drag: DragTarget?
    }

    private func panels() -> [HitPanel] {
        var list: [HitPanel] = []
        for w in Win.allCases where w.framed {
            guard let s = wins[w], s.running, s.open else { continue }
            let sz = sizeOf(w)
            let k: CGFloat = s.big ? 1.22 : 1
            let size = CGSize(width: sz.width * k, height: sz.height * k)
            list.append(HitPanel(space: "w-\(w.rawValue)", az: s.az, el: s.el, size: size, z: s.z, drag: nil))
            let barEl = s.el - atan(Float(size.height / 2 + 30) / Float(focal))
            let barSize = CGSize(width: max(size.width * 0.5, 240), height: 38)
            list.append(HitPanel(space: "b-\(w.rawValue)", az: s.az, el: barEl, size: barSize, z: s.z + 0.5, drag: .win(w)))
        }
        let dw = max(screen.width * 0.54, 640)
        list.append(HitPanel(space: "dock", az: dockAz, el: dockEl, size: CGSize(width: dw, height: 58), z: 10_000, drag: nil))
        list.append(HitPanel(space: "handle", az: dockAz, el: dockEl + elOf(-44), size: CGSize(width: 150, height: 28), z: 10_000, drag: .dock))
        return list.sorted { $0.z > $1.z }
    }

    /// Точка экрана в координатах панели (левый верхний угол = 0,0), без учёта наклона.
    private func local(_ pt: CGPoint, _ p: HitPanel) -> CGPoint? {
        guard let pr = cam.project(az: p.az, el: p.el, focal: Float(focal)) else { return nil }
        let sc = min(1 / CGFloat(pr.d), 1.9)
        let cx = screen.width / 2 + CGFloat(pr.x)
        let cy = screen.height / 2 + CGFloat(pr.y)
        let dx = pt.x - cx
        let dy = pt.y - cy
        let th = CGFloat(pr.roll) * .pi / 180
        let lx = (dx * cos(th) + dy * sin(th)) / sc
        let ly = (-dx * sin(th) + dy * cos(th)) / sc
        let q = CGPoint(x: lx + p.size.width / 2, y: ly + p.size.height / 2)
        let r = CGRect(origin: .zero, size: p.size)
        return r.contains(q) ? q : nil
    }

    private func pinchDown(_ pt: CGPoint) {
        for p in panels() {
            guard let q = local(pt, p) else { continue }
            if let t = hits.hit(p.space, q) {
                t.action()
                return
            }
            if let d = p.drag {
                pinchDrag = true
                dragChanged(d, pt)
                return
            }
            return // попали в окно, но не в кнопку
        }
    }

    // MARK: контроллеры

    /// Позы левого и правого контроллера и точка, откуда выходит луч. nil: контроллеры скрыты.
    func controllerPoses() -> (left: CPose, right: CPose, origin: CGPoint)? {
        if handsOn && passthrough { return nil }
        let w = screen.width
        let h = screen.height
        let size = h * 0.36
        let rcx = w * 0.84
        let rcy = h * 0.86
        let lcx = w * 0.16
        let lcy = h * 0.86
        var left = CPose(x: lcx, y: lcy, size: size, yaw: 0.55, pitch: 0, roll: -0.2)
        var right = CPose(x: rcx, y: rcy, size: size, yaw: -0.55, pitch: 0, roll: 0.2)

        if handsOn && ar.handPresent {
            let p0 = handScreen(0)
            let p9 = handScreen(9)
            let dx = p9.x - p0.x
            let dy = p9.y - p0.y
            let len = sqrt(dx * dx + dy * dy)
            let sz = min(max(len * 3.2, h * 0.15), h * 0.6)
            let roll = Float(atan2(-dx, -dy))
            let cx = (p0.x + p9.x) / 2
            let cy = (p0.y + p9.y) / 2
            if ar.handRight {
                right = CPose(x: cx, y: cy, size: sz, yaw: -0.55, pitch: 0, roll: roll)
                return (left, right, right.tip)
            } else {
                left = CPose(x: cx, y: cy, size: sz, yaw: 0.55, pitch: 0, roll: roll)
                return (left, right, left.tip)
            }
        }
        if let aim = ray, !handsOn {
            right.yaw += Float(min(max((aim.x - rcx) / w * 0.9, -0.6), 0.6))
            right.pitch += Float(min(max((aim.y - rcy) / h * 0.5, -0.6), 0.4))
        }
        return (left, right, right.tip)
    }
}
