import SwiftUI

/// The invented pictures of the spec, drawn by the library itself: no file and no network. For previews,
/// placeholders and sample screens.
public enum DSSamplePicture: String, CaseIterable, Sendable {
    case one = "sample:1", two = "sample:2", three = "sample:3", four = "sample:4", five = "sample:5", six = "sample:6"

    struct Colors: Equatable {
        let sky, light, far, near: String
    }

    var colors: Colors {
        switch self {
        case .one: Colors(sky: "#9CC4D9", light: "#F8DC8C", far: "#6B9A9A", near: "#3F6B62")
        case .two: Colors(sky: "#2B2D5B", light: "#F2A65A", far: "#5B4B8A", near: "#1F1D3D")
        case .three: Colors(sky: "#F4B183", light: "#FFF1C1", far: "#C8553D", near: "#6B2D2A")
        case .four: Colors(sky: "#D9D9D6", light: "#FFFFFF", far: "#9AA5A8", near: "#55626A")
        case .five: Colors(sky: "#F3E9C6", light: "#F08A4B", far: "#8FB36B", near: "#2F6B4F")
        case .six: Colors(sky: "#101A33", light: "#E8ECF5", far: "#24345C", near: "#0A1022")
        }
    }

    /// The even pictures are the drawing of the one before, seen in a mirror.
    var isMirrored: Bool { self == .two || self == .four || self == .six }

    /// What is drawn on the sky, from back to front.
    var parts: [Part] {
        switch self {
        case .one, .two: Self.hills
        case .three, .four: Self.shore
        case .five, .six: Self.blocks
        }
    }

    /// The colour to give a Screen Scaffold's `wash` behind this picture.
    public var sky: Color { Self.color(colors.sky) }

    static let size = CGSize(width: 400, height: 300)
    struct Part: Sendable {
        let color: KeyPath<Colors, String> & Sendable
        let path: Path

        /// `data` is copied from the spec, so a failure is a mistake in this file.
        init(_ color: KeyPath<Colors, String> & Sendable, _ data: String) {
            self.color = color
            do { path = try DSPathParser.path(data) } catch { preconditionFailure("Sample picture: \(error)") }
        }
    }

    /// Hills under a sun.
    private static let hills = [
        Part(\.light, "M256 80a34 34 0 1 0 68 0a34 34 0 1 0-68 0z"),
        Part(\.far, "M0 190 120 80l100 100 60-50 120 100v70H0z"),
        Part(\.near, "M0 240q100-60 200-10t200-20v90H0z"),
    ]

    /// A shore under a crescent moon.
    private static let shore = [
        Part(\.light, "M250 45a50 50 0 1 0 50 50a40 40 0 1 1-50-50z"),
        Part(\.far, "M0 205h400v95H0z"),
        Part(\.near, "M0 270q110-45 230-20t170-40v90H0z"),
    ]

    /// Rows of blocks with lit windows, which are on top of the near blocks.
    private static let blocks = [
        Part(\.far, "M0 150h70v-50h80v70h60V80h90v60h100v160H0z"),
        Part(\.near, "M0 220h50v-60h90v90h70v-70h80v40h50v-70h60v150H0z"),
        Part(\.light, "M70 180h18v18H70zM102 180h18v18h-18zM70 212h18v18H70zM230 200h18v18h-18zM252 232h18v18h-18zM361 172h18v18h-18z"),
    ]

    public var image: Image {
        let colors = colors, parts = parts, isMirrored = isMirrored
        return Image(size: Self.size) { context in
            if isMirrored {
                context.translateBy(x: Self.size.width, y: 0)
                context.scaleBy(x: -1, y: 1)
            }
            context.fill(Path(CGRect(origin: .zero, size: Self.size)), with: .color(Self.color(colors.sky)))
            for part in parts { context.fill(part.path, with: .color(Self.color(colors[keyPath: part.color]))) }
        }
    }

    private static func color(_ hex: String) -> Color { DSColorValue(hex: hex)?.color ?? .clear }
}
