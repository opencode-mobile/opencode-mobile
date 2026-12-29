import Foundation
import SwiftUI
import Testing
@testable import DesignSystemKit

/// Whether two drawings differ by more than rounding: the system draws the edges of shapes and letters one
/// colour level up or down from one time to the next, and two where shapes lie on each other, as in a Top Bar with a joined capsule.
func picturesDiffer(_ first: Data, _ second: Data) -> Bool {
    first.count != second.count || zip(first, second).contains { abs(Int($0) - Int($1)) > 2 }
}

// MARK: Drawn components

extension View {
    /// In `theme`, with every loop at its start: a shimmer or a spinner that runs on by the clock looks different in two drawings
    /// of the same thing. Every drawing in a test goes through here.
    func drawnStill(in theme: DSTheme) -> some View {
        environment(\.dsTheme, theme).environment(\.dsHoldsStill, true)
    }
}

@MainActor func picture(_ view: some View, width: CGFloat? = nil, theme: DSTheme? = nil) throws -> CGImage {
    let theme = theme ?? DSTheme(style: DSLibrary.shared.defaultStyle)
    return try #require(ImageRenderer(content: view.frame(width: width).drawnStill(in: theme)).cgImage)
}

func differ(_ first: CGImage, _ second: CGImage) throws -> Bool {
    let one = try #require(first.dataProvider?.data) as Data, two = try #require(second.dataProvider?.data) as Data
    return first.width != second.width || picturesDiffer(one, two)
}

/// The extent of what is red in a picture.
func red(_ image: CGImage) throws -> CGRect {
    let context = try #require(CGContext(
        data: nil, width: image.width, height: image.height, bitsPerComponent: 8, bytesPerRow: image.width * 4,
        space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
    ))
    context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
    let data = try #require(context.data).assumingMemoryBound(to: UInt8.self)
    var bounds = CGRect.null
    for y in 0 ..< image.height {
        for x in 0 ..< image.width {
            let pixel = (y * image.width + x) * 4
            if data[pixel] > 200, data[pixel + 1] < 80, data[pixel + 2] < 80 { bounds = bounds.union(CGRect(x: x, y: y, width: 1, height: 1)) }
        }
    }
    return bounds
}

struct PictureComparisonTests {
    @Test func roundingIsNoDifferenceAndAThirdLevelIs() {
        #expect(!picturesDiffer(Data([10, 200]), Data([12, 198])))
        #expect(picturesDiffer(Data([10, 200]), Data([13, 200])) && picturesDiffer(Data([10]), Data([10, 0])))
    }
}
