import SwiftUI

/// The invented pictures of the spec, drawn by the library itself: no file and no network. For previews,
/// placeholders and sample screens.
public enum DSSamplePicture: String, CaseIterable, Sendable {
    case one = "sample:1", two = "sample:2", three = "sample:3", four = "sample:4", five = "sample:5", six = "sample:6"

    struct Colors: Equatable {
        let sky, sun, farHills, nearHills: String
    }

    var colors: Colors {
        switch self {
        case .one: Colors(sky: "#9CC4D9", sun: "#F8DC8C", farHills: "#6B9A9A", nearHills: "#3F6B62")
        case .two: Colors(sky: "#2B2D5B", sun: "#F2A65A", farHills: "#5B4B8A", nearHills: "#1F1D3D")
        case .three: Colors(sky: "#F4B183", sun: "#FFF1C1", farHills: "#C8553D", nearHills: "#6B2D2A")
        case .four: Colors(sky: "#D9D9D6", sun: "#FFFFFF", farHills: "#9AA5A8", nearHills: "#55626A")
        case .five: Colors(sky: "#F3E9C6", sun: "#F08A4B", farHills: "#8FB36B", nearHills: "#2F6B4F")
        case .six: Colors(sky: "#101A33", sun: "#E8ECF5", farHills: "#24345C", nearHills: "#0A1022")
        }
    }

    /// The even pictures are the same drawing seen in a mirror.
    var isMirrored: Bool { self == .two || self == .four || self == .six }

    /// The colour to give a Screen Scaffold's `wash` behind this picture.
    public var sky: Color { Self.color(colors.sky) }

    static let size = CGSize(width: 400, height: 300)
    static let sun = CGRect(x: 256, y: 46, width: 68, height: 68)

    static let farHills = Path { path in
        path.addLines([(0, 190), (120, 80), (220, 180), (280, 130), (400, 230), (400, 300), (0, 300)].map { CGPoint(x: $0.0, y: $0.1) })
        path.closeSubpath()
    }

    static let nearHills = Path { path in
        path.move(to: CGPoint(x: 0, y: 240))
        path.addQuadCurve(to: CGPoint(x: 200, y: 230), control: CGPoint(x: 100, y: 180))
        // The second curve goes on in the direction of the first.
        path.addQuadCurve(to: CGPoint(x: 400, y: 210), control: CGPoint(x: 300, y: 280))
        path.addLine(to: CGPoint(x: 400, y: 300))
        path.addLine(to: CGPoint(x: 0, y: 300))
        path.closeSubpath()
    }

    public var image: Image {
        let colors = colors, isMirrored = isMirrored
        return Image(size: Self.size) { context in
            if isMirrored {
                context.translateBy(x: Self.size.width, y: 0)
                context.scaleBy(x: -1, y: 1)
            }
            context.fill(Path(CGRect(origin: .zero, size: Self.size)), with: .color(Self.color(colors.sky)))
            context.fill(Path(ellipseIn: Self.sun), with: .color(Self.color(colors.sun)))
            context.fill(Self.farHills, with: .color(Self.color(colors.farHills)))
            context.fill(Self.nearHills, with: .color(Self.color(colors.nearHills)))
        }
    }

    private static func color(_ hex: String) -> Color { DSColorValue(hex: hex)?.color ?? .clear }
}
