import DesignSystemKit
import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

/// Each icon of the app and its library glyph are the same picture, also from right to left.
@MainActor
struct OpenCodeIconLibraryTests {
    private static let side: CGFloat = 96
    /// To be redrawn in the library as the app has them, before a component draws one.
    private static let drawnOtherwise: Set<OpenCodeIcon> = [.contentPaste, .link, .unarchive]

    /// How dark each pixel is, 0 to 255.
    private func picture(_ view: some View, _ direction: LayoutDirection) throws -> [UInt8] {
        let side = Int(Self.side)
        let content = view.foregroundStyle(.black).frame(width: Self.side, height: Self.side).background(.white)
            .environment(\.layoutDirection, direction)
        let image = try #require(ImageRenderer(content: content).cgImage)
        var pixels = [UInt8](repeating: 0, count: side * side)
        try pixels.withUnsafeMutableBytes { bytes in
            let context = try #require(CGContext(
                data: bytes.baseAddress, width: side, height: side, bitsPerComponent: 8, bytesPerRow: side,
                space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue
            ))
            context.draw(image, in: CGRect(x: 0, y: 0, width: side, height: side))
        }
        return pixels
    }

    @Test(arguments: OpenCodeIcon.allCases) func theLibrarysGlyphIsTheSamePicture(icon: OpenCodeIcon) throws {
        OpenCodeIcon.registerLibraryGlyphs()
        let theme = OpenCodeLibraryTheme.theme(presetID: "porcelain", isDark: false)
        for direction in [LayoutDirection.leftToRight, .rightToLeft] {
            let app = try picture(OpenCodeIconImage(icon: icon, size: Self.side), direction)
            let library = try picture(DSPlainGlyph(icon.libraryGlyph, side: Self.side, line: theme.iconStrokeWidth), direction)
            let apart = zip(app, library).filter { abs(Int($0) - Int($1)) > 96 }.count
            #expect(app.contains { $0 < 64 }, "\(icon.rawValue) drew nothing")
            if Self.drawnOtherwise.contains(icon) {
                withKnownIssue("The library has another Lucide drawing of it") { #expect(apart <= 24) }
            } else {
                #expect(apart <= 24, "\(icon.rawValue) differs in \(apart) pixels, \(direction)")
            }
        }
    }
}
