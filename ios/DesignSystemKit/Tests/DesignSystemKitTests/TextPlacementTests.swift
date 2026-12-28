import CoreGraphics
import SwiftUI
import Testing
@testable import DesignSystemKit

/// Capitals sit in the middle of their line in every role of every style, so they line up with icons.
@MainActor
struct TextPlacementTests {
    @Test(arguments: DSLibrary.shared.styles.map(\.id))
    func capitalsAreInTheMiddleOfTheirLine(style: String) throws {
        let theme = DSTheme(style: try #require(DSLibrary.shared.style(style)))
        for role in DSTextRole.allCases {
            let text = theme.type[role]
            let renderer = ImageRenderer(content: Text(verbatim: "H").dsTextStyle(text).foregroundStyle(.black).background(.white))
            renderer.scale = 4
            let image = try #require(renderer.cgImage)
            let height = CGFloat(image.height) / 4
            // The Mac rounds the font's own height up to whole points.
            #expect(abs(height - text.lineHeight) <= 1.5, "\(style).\(role): \(height) high, not \(text.lineHeight)")
            let rows = try inkRows(image)
            let ink = try #require(rows)
            let middle = CGFloat(ink.lowerBound + ink.upperBound + 1) / 8
            // How far off the middle the font's own metrics put a capital grows with its size.
            #expect(abs(middle - height / 2) <= max(1, text.size * 0.025), "\(style).\(role): \(middle) of \(height)")
        }
    }

    private func inkRows(_ image: CGImage) throws -> ClosedRange<Int>? {
        let width = image.width, height = image.height
        var pixels = [UInt8](repeating: 255, count: width * height)
        let context = try #require(CGContext(
            data: &pixels, width: width, height: height, bitsPerComponent: 8, bytesPerRow: width,
            space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue
        ))
        context.draw(image, in: CGRect(x: 0, y: 0, width: width, height: height))
        let rows = (0 ..< height).filter { row in pixels[row * width ..< (row + 1) * width].contains { $0 < 100 } }
        guard let first = rows.first, let last = rows.last else { return nil }
        return first ... last
    }
}
