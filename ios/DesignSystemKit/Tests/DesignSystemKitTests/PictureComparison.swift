import Foundation
import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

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

/// The colours of a picture, from its top left corner.
func sRGB(_ image: CGImage) throws -> (Int, Int) -> DSColorValue {
    let width = image.width, context = try #require(CGContext(
        data: nil, width: width, height: image.height, bitsPerComponent: 8, bytesPerRow: width * 4,
        space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
    ))
    context.draw(image, in: CGRect(x: 0, y: 0, width: width, height: image.height))
    let data = Data(bytes: try #require(context.data), count: width * image.height * 4)
    return { x, y in
        let pixel = (y * width + x) * 4
        return DSColorValue(red: Double(data[pixel]) / 255, green: Double(data[pixel + 1]) / 255, blue: Double(data[pixel + 2]) / 255)
    }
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
    private let limit = PictureRounding.pixels

    /// `count` grey pixels that are `levels` brighter than the others, of 100.
    private func drawing(_ levels: UInt8, in count: Int) -> Data { Data((0 ..< 100).flatMap { Array(repeating: 100 + ($0 < count ? levels : 0), count: 4) }) }

    @Test func roundingIsNoDifference() {
        let still = drawing(0, in: 0)
        #expect(!picturesDiffer(still, drawing(1, in: 100)) && !picturesDiffer(drawing(2, in: limit), still))
    }

    @Test func aRealChangeIsOne() {
        let still = drawing(0, in: 0)
        #expect(picturesDiffer(still, drawing(2, in: limit + 1)), "small, in more pixels than rounding has")
        #expect(picturesDiffer(still, drawing(3, in: 1)) && picturesDiffer(still, still.dropLast(4)))
    }
}
