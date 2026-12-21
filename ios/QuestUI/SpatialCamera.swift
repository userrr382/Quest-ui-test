import Foundation
import CoreMotion
import simd
import UIKit

/// Результат проекции панели на экран.
struct Projection {
    var x: Float       // смещение центра панели от центра экрана, пиксели
    var y: Float
    var d: Float       // 1 = прямо по взгляду, меньше = дальше от центра обзора
    var tiltY: Float   // наклон панели, градусы
    var tiltX: Float
    var roll: Float
}

/// Положение головы: ориентация (гироскоп или ARKit), при 6DoF ещё и сдвиг в метрах.
/// Панели висят на сфере радиуса R вокруг точки центрирования.
final class SpatialCamera: ObservableObject {
    static let sphereR: Float = 1.6

    @Published private(set) var rev = 0
    @Published var gyroEnabled = true
    @Published private(set) var arActive = false

    /// Столбцы = оси камеры в мире: право, верх, назад.
    private var o = matrix_identity_float3x3
    private var s = matrix_identity_float3x3
    private var base: simd_float3x3?
    private var arBase: simd_float3x3?
    private var arP0 = SIMD3<Float>(0, 0, 0)
    private var posLocal = SIMD3<Float>(0, 0, 0)
    private var pos = SIMD3<Float>(0, 0, 0)
    private var dragYaw: Float = 0
    private var dragPitch: Float = 0
    private let motion = CMMotionManager()

    // MARK: гироскоп

    func start() {
        guard motion.isDeviceMotionAvailable, !motion.isDeviceMotionActive else { return }
        motion.deviceMotionUpdateInterval = 1.0 / 60.0
        motion.startDeviceMotionUpdates(using: .xArbitraryZVertical, to: .main) { [weak self] dm, _ in
            guard let self = self, let dm = dm else { return }
            self.onMotion(dm)
        }
    }

    func stop() {
        motion.stopDeviceMotionUpdates()
    }

    private func interfaceOrientation() -> UIInterfaceOrientation {
        let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene
        return scene?.interfaceOrientation ?? .landscapeRight
    }

    private func onMotion(_ dm: CMDeviceMotion) {
        if !gyroEnabled || arActive { return }
        let r = dm.attitude.rotationMatrix
        // оси устройства в системе отсчёта датчиков (z вверх)
        let dx = SIMD3<Float>(Float(r.m11), Float(r.m12), Float(r.m13))
        let dy = SIMD3<Float>(Float(r.m21), Float(r.m22), Float(r.m23))
        let dz = SIMD3<Float>(Float(r.m31), Float(r.m32), Float(r.m33))
        let leftUI = interfaceOrientation() == .landscapeLeft
        let right = leftUI ? dy : -dy
        let up = leftUI ? -dx : dx
        let back = dz
        // система датчиков (x, y, z вверх) в нашу (x вправо, y вверх, z назад)
        func conv(_ v: SIMD3<Float>) -> SIMD3<Float> { SIMD3<Float>(v.x, v.z, -v.y) }
        let cur = simd_float3x3(columns: (conv(right), conv(up), conv(back)))
        if base == nil { base = cur }
        if let b = base { s = b.transpose * cur }
        publish()
    }

    // MARK: ARKit (6DoF)

    /// m: столбцы = право, верх, назад камеры в мире ARKit; p: положение в метрах.
    func onAr(_ m: simd_float3x3, _ p: SIMD3<Float>) {
        if arBase == nil {
            arBase = m
            arP0 = p
        }
        guard let b = arBase else { return }
        s = b.transpose * m
        posLocal = b.transpose * (p - arP0)
        if !arActive { arActive = true }
        publish()
    }

    func arStop() {
        arActive = false
        arBase = nil
        base = nil
        posLocal = SIMD3<Float>(0, 0, 0)
        s = matrix_identity_float3x3
        publish()
    }

    // MARK: управление

    func recenter() {
        base = nil
        arBase = nil
        dragYaw = 0
        dragPitch = 0
        publish()
    }

    func toggleGyro() {
        gyroEnabled.toggle()
        if gyroEnabled { recenter() }
    }

    /// Осмотр пальцем (запасной вариант без датчиков).
    func drag(dxRad: Float, dyRad: Float) {
        dragYaw = wrapPi(dragYaw - dxRad)
        dragPitch = min(max(dragPitch + dyRad, -1.3), 1.3)
        publish()
    }

    private func publish() {
        let cy = cos(-dragYaw)
        let sy = sin(-dragYaw)
        let yaw = simd_float3x3(rows: [
            SIMD3<Float>(cy, 0, sy),
            SIMD3<Float>(0, 1, 0),
            SIMD3<Float>(-sy, 0, cy)
        ])
        let cp = cos(dragPitch)
        let sp = sin(dragPitch)
        let pitch = simd_float3x3(rows: [
            SIMD3<Float>(1, 0, 0),
            SIMD3<Float>(0, cp, -sp),
            SIMD3<Float>(0, sp, cp)
        ])
        o = yaw * s * pitch
        pos = SIMD3<Float>(
            cy * posLocal.x + sy * posLocal.z,
            posLocal.y,
            -sy * posLocal.x + cy * posLocal.z
        )
        rev &+= 1
    }

    // MARK: проекция

    func project(az: Float, el: Float, focal: Float, far: Bool = false) -> Projection? {
        let ce = cos(el), se = sin(el)
        let ca = cos(az), sa = sin(az)
        let w = SIMD3<Float>(sa * ce, se, -ca * ce)
        let rr: Float = far ? 1 : SpatialCamera.sphereR
        let r = far ? w : (w * rr - pos)
        let right = o.columns.0
        let up = o.columns.1
        let back = o.columns.2
        let cx = simd_dot(r, right)
        let cy = simd_dot(r, up)
        let cz = simd_dot(r, back)
        let d = -cz
        if d < 0.15 * rr { return nil }

        let prBack = ca * back.x + sa * back.z
        let puBack = (-sa * se) * back.x + ce * back.y + (ca * se) * back.z
        let toDeg: Float = 180 / Float.pi
        return Projection(
            x: focal * cx / d,
            y: -focal * cy / d,
            d: d / rr,
            tiltY: asin(min(max(-prBack, -1), 1)) * toDeg,
            tiltX: asin(min(max(-puBack, -1), 1)) * toDeg,
            roll: atan2(right.y, up.y) * toDeg
        )
    }

    /// Обратная проекция: точка экрана (px от центра, y вниз) в az/el на сфере.
    func unproject(x: Float, y: Float, focal: Float) -> (az: Float, el: Float) {
        let c = SIMD3<Float>(x / focal, -y / focal, -1)
        var w = o * c
        let l = max(simd_length(w), 1e-6)
        w /= l
        let R = SpatialCamera.sphereR
        let b = simd_dot(pos, w)
        let cc = simd_dot(pos, pos) - R * R
        let t = -b + sqrt(max(b * b - cc, 0))
        let q = pos + t * w
        return (atan2(q.x, -q.z), asin(min(max(q.y / R, -1), 1)))
    }
}

func wrapPi(_ a: Float) -> Float {
    var x = a
    while x > Float.pi { x -= 2 * Float.pi }
    while x < -Float.pi { x += 2 * Float.pi }
    return x
}
