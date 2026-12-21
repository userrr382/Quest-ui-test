import Foundation
import ARKit
import Vision
import UIKit
import CoreImage

/// Сессия ARKit: камера для Passthrough и превью, поза головы (6DoF), трекинг руки (Vision).
final class ARManager: NSObject, ObservableObject, ARSessionDelegate {
    let session = ARSession()

    @Published private(set) var running = false
    @Published private(set) var preview: UIImage?

    var wantPose = false
    var wantHands = false
    var wantPreview = false

    /// 21 точка кисти в долях кадра (0..1), кадр «вверх головой».
    private(set) var handPoints = [CGPoint](repeating: .zero, count: 21)
    private(set) var handPresent = false
    private(set) var handRight = true
    private(set) var frameSize = CGSize(width: 4, height: 3)

    var onPose: ((simd_float3x3, SIMD3<Float>) -> Void)?
    var onHand: (() -> Void)?

    private let visionQueue = DispatchQueue(label: "quest.vision")
    private let ciContext = CIContext()
    private var busy = false
    private var frameCounter = 0

    override init() {
        super.init()
        session.delegate = self
    }

    func setRunning(_ on: Bool) {
        if on == running { return }
        running = on
        if on {
            let config = ARWorldTrackingConfiguration()
            session.run(config, options: [.resetTracking, .removeExistingAnchors])
        } else {
            session.pause()
            handPresent = false
            preview = nil
        }
    }

    private func orientation() -> UIInterfaceOrientation {
        let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene
        return scene?.interfaceOrientation ?? .landscapeRight
    }

    func session(_ session: ARSession, didUpdate frame: ARFrame) {
        let ori = orientation()

        if wantPose, frame.camera.trackingState == .normal {
            let t = simd_inverse(frame.camera.viewMatrix(for: ori))
            let m = simd_float3x3(
                SIMD3<Float>(t.columns.0.x, t.columns.0.y, t.columns.0.z),
                SIMD3<Float>(t.columns.1.x, t.columns.1.y, t.columns.1.z),
                SIMD3<Float>(t.columns.2.x, t.columns.2.y, t.columns.2.z)
            )
            let p = SIMD3<Float>(t.columns.3.x, t.columns.3.y, t.columns.3.z)
            onPose?(m, p)
        }

        frameCounter += 1
        let pb = frame.capturedImage

        if wantPreview, frameCounter % 3 == 0 {
            let up: CGImagePropertyOrientation = ori == .landscapeLeft ? .down : .up
            let ci = CIImage(cvPixelBuffer: pb).oriented(up)
            let scale = 640.0 / ci.extent.width
            let small = ci.transformed(by: CGAffineTransform(scaleX: scale, y: scale))
            if let cg = ciContext.createCGImage(small, from: small.extent) {
                preview = UIImage(cgImage: cg)
            }
        }

        if wantHands, !busy {
            busy = true
            let up: CGImagePropertyOrientation = ori == .landscapeLeft ? .down : .up
            let w = CGFloat(CVPixelBufferGetWidth(pb))
            let h = CGFloat(CVPixelBufferGetHeight(pb))
            visionQueue.async { [weak self] in
                self?.detectHand(pb, up, CGSize(width: w, height: h))
            }
        }
    }

    private static let joints: [VNHumanHandPoseObservation.JointName] = [
        .wrist,
        .thumbCMC, .thumbMP, .thumbIP, .thumbTip,
        .indexMCP, .indexPIP, .indexDIP, .indexTip,
        .middleMCP, .middlePIP, .middleDIP, .middleTip,
        .ringMCP, .ringPIP, .ringDIP, .ringTip,
        .littleMCP, .littlePIP, .littleDIP, .littleTip
    ]

    private func detectHand(_ pb: CVPixelBuffer, _ ori: CGImagePropertyOrientation, _ size: CGSize) {
        var pts = [CGPoint](repeating: .zero, count: 21)
        var ok = false
        var right = true
        let request = VNDetectHumanHandPoseRequest()
        request.maximumHandCount = 1
        let handler = VNImageRequestHandler(cvPixelBuffer: pb, orientation: ori, options: [:])
        do {
            try handler.perform([request])
            if let obs = request.results?.first {
                let all = try obs.recognizedPoints(.all)
                var count = 0
                for (i, name) in ARManager.joints.enumerated() {
                    if let p = all[name], p.confidence > 0.3 {
                        pts[i] = CGPoint(x: p.location.x, y: 1 - p.location.y)
                        count += 1
                    } else {
                        pts[i] = CGPoint(x: -1, y: -1)
                    }
                }
                // нужны запястье, большой и указательный пальцы и основание среднего
                let need = [0, 4, 8, 9]
                ok = need.allSatisfy { pts[$0].x >= 0 }
                if ok {
                    for i in 0..<21 where pts[i].x < 0 { pts[i] = pts[0] }
                }
                right = obs.chirality != .left
            }
        } catch {
            ok = false
        }
        DispatchQueue.main.async {
            self.busy = false
            self.handPresent = ok
            if ok {
                self.handPoints = pts
                self.handRight = right
                self.frameSize = (ori == .up || ori == .down) ? size : CGSize(width: size.height, height: size.width)
            }
            self.onHand?()
        }
    }

    /// Расстояние между кончиками большого и указательного пальцев, делённое на размер ладони.
    func pinchRatio() -> CGFloat {
        func d(_ a: Int, _ b: Int) -> CGFloat {
            let dx = (handPoints[a].x - handPoints[b].x) * frameSize.width
            let dy = (handPoints[a].y - handPoints[b].y) * frameSize.height
            return sqrt(dx * dx + dy * dy)
        }
        return d(4, 8) / max(d(0, 9), 1)
    }

    /// Снимок текущего кадра камеры.
    func snapshot() -> UIImage? {
        guard let pb = session.currentFrame?.capturedImage else { return nil }
        let up: CGImagePropertyOrientation = orientation() == .landscapeLeft ? .down : .up
        let ci = CIImage(cvPixelBuffer: pb).oriented(up)
        guard let cg = ciContext.createCGImage(ci, from: ci.extent) else { return nil }
        return UIImage(cgImage: cg)
    }
}
