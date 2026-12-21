import SwiftUI

/// Панель, закреплённая в пространстве: положение и наклон считаются проекцией камеры.
struct SpacePanel<Content: View>: View {
    @ObservedObject var cam: SpatialCamera
    let focal: CGFloat
    let az: Float
    let el: Float
    let size: CGSize
    let space: String
    var presence: CGFloat = 1
    let content: Content

    init(
        cam: SpatialCamera, focal: CGFloat, az: Float, el: Float, size: CGSize, space: String,
        presence: CGFloat = 1, @ViewBuilder content: () -> Content
    ) {
        self.cam = cam
        self.focal = focal
        self.az = az
        self.el = el
        self.size = size
        self.space = space
        self.presence = presence
        self.content = content()
    }

    var body: some View {
        let _ = cam.rev
        let pr = cam.project(az: az, el: el, focal: Float(focal))
        if let p = pr, presence >= 0.01 {
            let d = CGFloat(p.d)
            let alpha = min(max((d - 0.30) / 0.28, 0), 1) * presence
            let sc = min(1 / d, 1.9) * (0.92 + 0.08 * presence)
            content
                .frame(width: size.width, height: size.height)
                .environment(\.panelSpace, space)
                .coordinateSpace(name: space)
                .rotation3DEffect(.degrees(Double(p.tiltY)), axis: (x: 0, y: 1, z: 0), perspective: 0.5)
                .rotation3DEffect(.degrees(Double(p.tiltX)), axis: (x: 1, y: 0, z: 0), perspective: 0.5)
                .rotationEffect(.degrees(Double(p.roll)))
                .scaleEffect(sc)
                .offset(x: CGFloat(p.x), y: CGFloat(p.y))
                .opacity(Double(alpha))
                .allowsHitTesting(alpha > 0.05)
        } else {
            Color.clear.frame(width: 1, height: 1).allowsHitTesting(false)
        }
    }
}
