import SwiftUI
import SceneKit
import SceneKit.ModelIO
import ModelIO
import ARKit

/// Модели контроллеров Quest поверх интерфейса (SceneKit, ортографическая камера = экранные пиксели).
struct ControllersView: UIViewRepresentable {
    let left: CPose?
    let right: CPose?
    let size: CGSize

    final class Coordinator {
        let scene = SCNScene()
        let leftNode = SCNNode()
        let rightNode = SCNNode()
        let camera = SCNCamera()

        init() {
            let cn = SCNNode()
            camera.usesOrthographicProjection = true
            camera.zNear = 1
            camera.zFar = 5000
            cn.camera = camera
            cn.position = SCNVector3(0, 0, 1000)
            scene.rootNode.addChildNode(cn)
            leftNode.addChildNode(Coordinator.model("ctrl_left"))
            rightNode.addChildNode(Coordinator.model("ctrl_right"))
            scene.rootNode.addChildNode(leftNode)
            scene.rootNode.addChildNode(rightNode)
        }

        /// Загружает OBJ, ставит центр в начало и нормирует размер к единице.
        static func model(_ name: String) -> SCNNode {
            let holder = SCNNode()
            guard let url = Bundle.main.url(forResource: name, withExtension: "obj") else { return holder }
            let asset = MDLAsset(url: url)
            let sc = SCNScene(mdlAsset: asset)
            let inner = SCNNode()
            for c in sc.rootNode.childNodes { inner.addChildNode(c) }
            var tex: UIImage?
            if let p = Bundle.main.path(forResource: "ctrl_tex", ofType: "png") { tex = UIImage(contentsOfFile: p) }
            inner.enumerateHierarchy { n, _ in
                if let g = n.geometry {
                    for m in g.materials {
                        m.diffuse.contents = tex
                        m.lightingModel = .blinn
                    }
                }
            }
            let (mn, mx) = inner.boundingBox
            let ext = max(mx.x - mn.x, max(mx.y - mn.y, mx.z - mn.z))
            let k: Float = ext > 0 ? 1 / ext : 1
            inner.pivot = SCNMatrix4MakeTranslation((mn.x + mx.x) / 2, (mn.y + mx.y) / 2, (mn.z + mx.z) / 2)
            inner.scale = SCNVector3(k, k, k)
            holder.addChildNode(inner)
            return holder
        }

        func apply(_ node: SCNNode, _ pose: CPose?, _ size: CGSize) {
            guard let p = pose else { node.isHidden = true; return }
            node.isHidden = false
            node.position = SCNVector3(Float(p.x - size.width / 2), Float(size.height / 2 - p.y), 0)
            node.scale = SCNVector3(Float(p.size), Float(p.size), Float(p.size))
            node.simdOrientation = p.orientation
        }
    }

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> SCNView {
        let v = SCNView(frame: .zero)
        v.scene = context.coordinator.scene
        v.backgroundColor = .clear
        v.isOpaque = false
        v.autoenablesDefaultLighting = true
        v.antialiasingMode = .multisampling4X
        v.isUserInteractionEnabled = false
        v.rendersContinuously = false
        v.isPlaying = true
        return v
    }

    func updateUIView(_ v: SCNView, context: Context) {
        let c = context.coordinator
        c.camera.orthographicScale = Double(max(size.height, 1) / 2)
        c.apply(c.leftNode, left, size)
        c.apply(c.rightNode, right, size)
    }
}

/// Passthrough: картинка камеры из общей сессии ARKit.
struct ARBackground: UIViewRepresentable {
    let session: ARSession

    func makeUIView(context: Context) -> ARSCNView {
        let v = ARSCNView(frame: .zero)
        v.session = session
        v.automaticallyUpdatesLighting = false
        v.isUserInteractionEnabled = false
        return v
    }

    func updateUIView(_ uiView: ARSCNView, context: Context) {}
}
