import SwiftUI
import Testing
@testable import DesignSystemKit

@MainActor
struct ReadingDirectionTests {
    private func inRightToLeft(_ view: some View, width: CGFloat? = nil) throws -> CGImage {
        try picture(view.environment(\.layoutDirection, .rightToLeft), width: width)
    }

    /// SwiftUI takes the direction of a text from its own letters, so a sign does not change sides with the page.
    @Test func aNumberKeepsItsSignOnTheSameSide() throws {
        func plus(_ text: String, isRightToLeft: Bool) throws -> CGFloat {
            let mark = Text(text.first == "+" ? "+" : String(text.dropLast())).foregroundStyle(.red) + Text(text.first == "+" ? String(text.dropFirst()) : "+").foregroundStyle(.blue)
            return try red(isRightToLeft ? inRightToLeft(mark) : picture(mark)).midX
        }
        for text in ["+2", "+12%", "99+"] {
            #expect(try abs(plus(text, isRightToLeft: true) - plus(text, isRightToLeft: false)) <= 1, "\(text)")
        }
    }

    /// At the start of the line, which is the right, with the first digit still at the left.
    @Test func codeCellsStandAtTheStart() throws {
        let code = DSCodeInput(value: .constant("246813"))
        #expect(try !differ(picture(code, width: 200), inRightToLeft(code, width: 200)))
        let usual = try ink(picture(code, width: 800)), turned = try ink(inRightToLeft(code, width: 800))
        #expect(usual.lowerBound == 0)
        #expect(usual.upperBound < 400)
        #expect(turned.lowerBound > 400)
        #expect(turned.upperBound == 799)
    }

    /// The columns with anything in them.
    private func ink(_ image: CGImage) throws -> ClosedRange<Int> {
        let context = try #require(CGContext(
            data: nil, width: image.width, height: image.height, bitsPerComponent: 8, bytesPerRow: image.width * 4,
            space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ))
        context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
        let data = try #require(context.data).assumingMemoryBound(to: UInt8.self)
        let columns = (0 ..< image.width).filter { x in (0 ..< image.height).contains { data[($0 * image.width + x) * 4 + 3] > 0 } }
        return try #require(columns.first) ... #require(columns.last)
    }
}
