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

    /// The same picture from the other side. SwiftUI turns offsets and angles round itself, so doing it once more undoes it.
    @Test func whatIsMovedOrTurnedChangesSidesOnce() throws {
        let base = try DSTheme(style: #require(DSLibrary.shared.style("opencode"))).overriding("segmentedControl", ["track": "outline", "indicator": "solid", "stroke": "thick"])
        func marked(_ roles: DSColorRole...) -> DSTheme { base.with(colors: base.colors.replacing(Dictionary(uniqueKeysWithValues: roles.map { ($0, Color.red) })), wash: nil) }
        func changesSides(_ view: some View, _ theme: DSTheme) throws -> Bool {
            let usual = try red(picture(view, width: 300, theme: theme)), turned = try red(picture(view.environment(\.layoutDirection, .rightToLeft), width: 300, theme: theme))
            return !usual.isNull && abs(300 - usual.maxX - turned.minX) <= 1 && abs(usual.width - turned.width) <= 1 && usual.minY == turned.minY
        }
        let drawer = DSNavigationDrawer([DSNavigationDrawerSection<Int>](), selection: .constant(0), accessibilityLabel: "Menu", header: { Color.red.frame(width: 40, height: 40) })
        #expect(try changesSides(drawer.frame(height: 300).dsPreviewState(.pressed), base), "a drawer that is dragged")
        #expect(try changesSides(DSTopBar("", actions: [DSBarAction(.bell, label: "News", hasBadge: true) {}]), marked(.danger)), "the dot of a bar's button")
        let segments = DSSegmentedControl([DSInputOption("I"), DSInputOption("O")], selection: .constant("I"), width: .fill, accessibilityLabel: "Show")
        // Without the outline of the whole.
        func line(_ direction: LayoutDirection) throws -> CGRect {
            let image = try picture(segments.environment(\.layoutDirection, direction), width: 300, theme: marked(.borderStrong))
            return try red(#require(image.cropping(to: CGRect(x: 100, y: image.height / 2 - 2, width: 100, height: 4))))
        }
        #expect(try !line(.leftToRight).isNull && abs(100 - line(.leftToRight).maxX - line(.rightToLeft).minX) <= 1, "the line between two segments")
        #expect(try changesSides(TravellingBar(width: 200, bar: ProgressFill(color: .red, radius: 0, line: 0, hasStartLine: false, hasEndLine: false), isStill: true).frame(width: 200, height: 8, alignment: .leading), base), "a travelling bar")
    }

    @Test func anOpenBranchPointsDownAndARingStartsAtTheTop() throws {
        let words = DSTreeWords(expanded: "", collapsed: "") { _, _, _ in "" }
        func tree(_ isOpen: Bool) -> some View { DSTreeRow(items: [DSTreeItem(title: " ", isOpen: isOpen, items: [])], accessibilityLabel: "Walks", words: words) { _ in } }
        /// How far down the middle of the ink is.
        func low(_ image: CGImage) throws -> Double { try rows(image) }
        #expect(try abs(low(inRightToLeft(tree(true), width: 100)) - low(picture(tree(true), width: 100))) < 0.1, "not up")
        let ring = DSProgressRing(value: 0.25, label: "Synced", size: .small)
        #expect(try !differ(picture(ring), inRightToLeft(ring)))
        #expect(try differ(picture(ring), picture(ring.rotationEffect(.degrees(180)))))
    }

    @Test func aShadowKeepsItsSide() throws {
        func shadow(_ direction: LayoutDirection) throws -> CGRect {
            let base = try DSTheme(style: #require(DSLibrary.shared.style("opencode"))), marked = base.with(colors: base.colors.replacing([.shadow: .red]), wash: nil)
            let box = Color.white.frame(width: 40, height: 40).dsShadow(DSElevation(x: 8, y: 0, blur: 0, opacity: 1), Rectangle()).padding(20)
            return try red(picture(box.environment(\.layoutDirection, direction), theme: marked))
        }
        #expect(try shadow(.leftToRight).minX == 60 && shadow(.rightToLeft) == shadow(.leftToRight))
    }

    /// Only the code itself always reads from left to right.
    @Test func theTickOfACopiedCodeStandsAtItsEnd() throws {
        let base = try DSTheme(style: #require(DSLibrary.shared.style("opencode"))), marked = base.with(colors: base.colors.replacing([.text: .red]), wash: nil)
        func code(_ direction: LayoutDirection) throws -> CGRect {
            let snippet = DSCodeSnippet("███", copyLabel: "Copy", copiedLabel: "Copied", isCopied: true)
            return try red(picture(snippet.environment(\.layoutDirection, direction), width: 200, theme: marked))
        }
        let usual = try code(.leftToRight), turned = try code(.rightToLeft)
        #expect(!usual.isNull && turned.minX - usual.minX > 8 && abs(200 - usual.maxX - turned.minX) <= 2, "\(usual) \(turned)")
    }

    /// The mean row of what is dark in a picture.
    private func rows(_ image: CGImage) throws -> Double {
        let context = try #require(CGContext(
            data: nil, width: image.width, height: image.height, bitsPerComponent: 8, bytesPerRow: image.width * 4,
            space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ))
        context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
        let data = try #require(context.data).assumingMemoryBound(to: UInt8.self)
        var sum = 0.0, count = 0.0
        for y in 0 ..< image.height { for x in 0 ..< image.width where data[(y * image.width + x) * 4 + 3] > 0 {
            let ink = Double(data[(y * image.width + x) * 4 + 3])
            sum += ink * Double(y); count += ink
        } }
        #expect(count > 0)
        return sum / count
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
