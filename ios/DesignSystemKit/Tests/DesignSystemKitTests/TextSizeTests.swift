import SwiftUI
import Testing
@testable import DesignSystemKit

/// "Text size and lines" in the spec: who says how large text is, and whose the height of its lines is.
@MainActor
struct TextSizeTests {
    private final class Seen: @unchecked Sendable {
        var scale: CGFloat = 0
        var size = DynamicTypeSize.large
        var theme: DSTextSize?
    }

    private struct Reader: View {
        let seen: Seen
        @DSScaledMetric private var scale: CGFloat = 1
        @DSDrawnTextSize private var size
        @Environment(\.dsTheme) private var theme

        var body: some View {
            seen.scale = scale
            seen.size = size
            seen.theme = theme.textSize
            return Color.clear.frame(width: 1, height: 1)
        }
    }

    private let style = DSLibrary.shared.defaultStyle

    private func seen(_ wrap: (Reader) -> some View) throws -> Seen {
        let seen = Seen()
        let renderer = ImageRenderer(content: wrap(Reader(seen: seen)))
        _ = try #require(renderer.cgImage)
        return seen
    }

    @Test func aHostThatSaysNothingFollowsTheSystem() throws {
        let seen = try seen { $0.dsTheme(style: style).environment(\.dynamicTypeSize, .accessibility3) }
        #expect(seen.theme == .system)
        #expect(seen.size == .accessibility3)
    }

    @Test func aGivenScaleIsDrawnWhateverTheSystemSays() throws {
        for (scale, drawn) in [(CGFloat(1), DynamicTypeSize.large), (1.41, .xxxLarge), (28.0 / 17, .accessibility1)] {
            let seen = try seen { $0.dsTheme(style: style, textSize: .given(scale)).environment(\.dynamicTypeSize, .accessibility5) }
            #expect(seen.scale == scale)
            #expect(seen.size == drawn)
        }
    }

    @Test func theInnermostHostCountsAndASilentOneChangesNothing() throws {
        #expect(try seen { $0.dsTheme(style: style, textSize: .given(1.2)).dsTheme(style: style, textSize: .given(1.5)) }.scale == 1.2)
        #expect(try seen { $0.dsTheme(style: style).dsTheme(style: style, textSize: .given(1.5)) }.scale == 1.5)
        #expect(try seen { $0.environment(\.dsTheme, DSTheme(style: style).drawing(textSize: .given(1.3))) }.scale == 1.3)
    }

    @Test func aPartWithoutRoomHoldsAGivenScaleToo() throws {
        let host = { (view: AnyView) in view.dsTheme(style: style, textSize: .given(3)) }
        #expect(try seen { host(AnyView($0.dsTextSize(atMost: .accessibility1))) }.scale == DynamicTypeSize.accessibility1.dsScale)
        #expect(try seen { host(AnyView($0.dsTextSize(atMost: .accessibility5).dsTextSize(atMost: .large))) }.scale == 1)
        #expect(try seen { host(AnyView($0.dsUsualTextSize())) }.scale == 1)
        #expect(try seen { $0.dsTextSize(atMost: .large).dsTheme(style: style, textSize: .given(0.9)) }.scale == 0.9, "a limit is no least size")
    }

    @Test func wordsAreAsLargeAsTheScale() throws {
        func height(_ scale: CGFloat) throws -> Int {
            let words = Text(verbatim: "Hxg").dsTextStyle(style.typography.body).dsTheme(style: style, textSize: .given(scale))
            return try #require(ImageRenderer(content: words).cgImage).height
        }
        let usual = try height(1)
        #expect(abs(CGFloat(usual) - style.typography.body.lineHeight) <= 1)
        #expect(try abs(height(2) - usual * 2) <= 2)
    }

    // MARK: Lines

    @Test func aStyleMayLeaveTheLinesToTheFont() throws {
        let own = try testStyle(["platforms": ["ios": ["lines": "font"]]]), other = try testStyle(["platforms": ["android": ["lines": "font"]]]), plain = try testStyle([:])
        for role in [DSTextRole.display, .title, .body, .label, .caption] {
            let text = own.typography[role], usual = plain.typography[role]
            #expect(text.tracking == 0)
            #expect(abs(text.lineHeight - text.size * (text.family.metrics.ascent + text.family.metrics.descent)) < 0.001)
            #expect([text.size, CGFloat(text.weight)] == [usual.size, CGFloat(usual.weight)])
            #expect(text.isTitle == usual.isTitle)
            #expect(other.typography[role] == usual, "another platform's lines are not this one's")
        }
    }

    @Test func theFontsOwnLinesAreAsTheSystemDrawsThem() throws {
        let own = try testStyle(["platforms": ["ios": ["lines": "font"]]])
        let text = own.typography.body, words = "Two lines of\nwords, gjpq"
        let library = Text(verbatim: words).dsTextStyle(text).dsTheme(style: own, textSize: .given(1))
        let system = Text(verbatim: words).font(text.font(size: text.size))
        #expect(try #require(ImageRenderer(content: library).cgImage).height == #require(ImageRenderer(content: system).cgImage).height)
    }

    /// After a named look and before the style's own.
    @Test func aPlatformMaySayItsOwnSettings() throws {
        func onColor(_ platform: String) throws -> String {
            let style = try testStyle(["components": ["switch": ["onColor": "primary"]], "platforms": [platform: ["components": ["switch": ["onColor": "accent"]]]]])
            return try #require(style.components["switch"]?["onColor"])
        }
        #expect(try onColor("ios") == "accent" && onColor("android") == "primary")
    }

    // MARK: Without a host

    @Test func withoutAHostTheAppsOwnThemeIsDrawn() throws {
        let style = try #require(DSLibrary.shared.style("opencode"))
        #expect(EnvironmentValues().dsTheme == DSTheme(style: DSLibrary.shared.defaultStyle))
        DSTheme.setFallback { DSTheme(style: style, themeID: "linen", dark: true) }
        defer { DSTheme.setFallback { DSTheme(style: DSLibrary.shared.defaultStyle) } }
        #expect(EnvironmentValues().dsTheme == DSTheme(style: style, themeID: "linen", dark: true))
    }
}
