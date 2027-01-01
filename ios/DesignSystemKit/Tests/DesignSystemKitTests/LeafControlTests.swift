import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

/// The shrinking Segmented Control with counts, the badge look of Chips, a focus system of the app's own, and the additions to Empty
/// State, Status Label and Page Indicator.
@MainActor
struct LeafControlTests {
    private func theme(_ changes: [String: Any] = [:], _ red: DSColorRole...) throws -> DSTheme {
        let theme = try DSTheme(style: testStyle(changes))
        return theme.with(colors: theme.colors.replacing(Dictionary(uniqueKeysWithValues: red.map { ($0, Color.red) })), wash: nil)
    }

    // MARK: Segmented Control

    private let shrinking: [String: Any] = [
        "components": ["segmentedControl": ["overflow": "shrink", "thumbMotion": "slide", "indicator": "raised", "track": "sunken", "stroke": "none", "countColor": "textSubtle"]],
        "between": ["segmentedControl": ["height": 36, "inset": 3, "radius": 10]],
    ]

    private func segments(_ options: [DSInputOption<String>]) -> some View {
        DSSegmentedControl(options, selection: .constant(options[0].value), width: .fill, accessibilityLabel: "")
    }

    @Test(arguments: [1, 2.6]) func aShrinkingControlHasOneHeight(size: CGFloat) throws {
        let theme = try theme(shrinking).drawing(textSize: .given(size))
        let options = ["Everything", "Notifications", "Conversations"].map { DSInputOption($0) }
        #expect(try picture(segments(options), width: 200, theme: theme).height == 36)
    }

    @Test func theThumbStandsInsideTheTrack() throws {
        let theme = try theme(shrinking, .surfaceRaised)
        #expect(try red(picture(segments([DSInputOption("Day"), DSInputOption("Week")]), width: 200, theme: theme)) == CGRect(x: 3, y: 3, width: 97, height: 30))
    }

    @Test func aCountIsNeverCutAndSomethingNewHasADot() throws {
        func marks(_ role: DSColorRole, _ option: DSInputOption<String>, width: CGFloat = 300) throws -> CGRect {
            try red(picture(segments([DSInputOption("Day"), option]), width: width, theme: theme(shrinking, role)))
        }
        let counted = DSInputOption("Week", label: "Week", count: 1234)
        let wide = try marks(.textSubtle, counted), narrow = try marks(.textSubtle, counted, width: 110)
        #expect(wide.minX > 150 && wide.width == narrow.width, "\(wide) \(narrow)")
        let dot = try marks(.accent, DSInputOption("Week", label: "Week", isUnseen: true))
        #expect(dot.width == 6 && dot.height == 6, "\(dot)")
        #expect(try marks(.accent, DSInputOption("Week")).isNull)
    }

    @Test func aScreenReaderHearsTheCountAndWhatIsNew() {
        #expect(DSInputOption(1, label: "Done", count: 12, isUnseen: true, unseenLabel: "new").spoken == "Done, 12, new")
        #expect(DSInputOption(1, label: "Done").spoken == "Done")
        #expect(DSInputOption(1, label: "Done", count: 2, accessibilityLabel: "Two are done").spoken == "Two are done")
    }

    // MARK: Chips

    private let badge: [String: Any] = [
        "components": ["chips": ["stroke": "thin"]],
        "looks": ["chips": ["hex.badge": ["fill": "quiet", "lineColor": "borderSoft", "selectedFill": "surface", "disabledLook": "plain", "padY": "sm"]]],
    ]

    @Test func aBadgeIsKnownByItsLine() throws {
        let theme = try theme(badge), style = theme.component("chips", look: DSChipsLook.own("hex.badge")), colors = theme.colors
        let rest = theme.chipBox(style, isSelected: false).fill, chosen = theme.chipBox(style, isSelected: true).fill, off = theme.plainChipBox(style).fill
        #expect(rest.background == colors[.surfaceQuiet] && rest.border == colors[.borderSoft] && rest.content == colors.text)
        #expect(chosen.background == colors.surface && chosen.border == colors.border && chosen.content == colors.text)
        #expect(off.background == colors.surface && off.border == colors[.borderSoft] && off.content == colors.textMuted)
    }

    @Test func aPlainDisabledChipKeepsItsStrength() throws {
        func isRed(_ look: DSChipsLook?) throws -> Bool {
            let chips = DSChips([DSInputOption("███")], selection: .constant(String?.none), layout: .wrap, look: look, accessibilityLabel: "").disabled(true)
            return try !red(picture(chips, theme: theme(badge, .text, .textMuted))).isNull
        }
        #expect(try isRed(.own("hex.badge")) && !isRed(nil))
    }

    /// Half of the control's own strength, and the system's fading of a disabled button on top.
    @Test func thePlatformsButtonFadesWhatItHoldsOnceMore() throws {
        func word(_ press: String) throws -> Int {
            let theme = try DSTheme(style: testStyle(shrinking, colors: ["text": "#000000", "textMuted": "#000000"])).overriding("segmentedControl", ["press": press])
            let image = try picture(segments([DSInputOption("███"), DSInputOption("███")]).disabled(true), width: 200, theme: theme)
            return try darkest(image)
        }
        let system = try word("system"), own = try word("auto")
        #expect(system > own + 30, "\(system) \(own)")
    }

    @Test func aBadgeWrapsWhereItsPlaceIsTooNarrow() throws {
        func height(_ overflow: String) throws -> Int {
            let chips = DSChips([DSInputOption("Harbour by the lighthouse")], selection: .constant(String?.none), layout: .wrap, accessibilityLabel: "")
            return try picture(chips, width: 110, theme: theme().overriding("chips", ["overflow": overflow])).height
        }
        #expect(try height("wrap") > height("cut") + 10)
    }

    /// A scale of 1 is no change, and still moves a text that lies between two pixels. Only what can be pressed has one.
    @Test func whatCannotBePressedGetsNoScaleAtAll() throws {
        let theme = try DSTheme(style: #require(DSLibrary.shared.style("opencode")))
        #expect(theme.state.press == .scale)
        for step in 0 ..< 6 {
            func drawn(_ view: some View) throws -> Data {
                let page = view.padding(.top, 8 + CGFloat(step) / 6).frame(width: 90, height: 40, alignment: .top).environment(\.dsTheme, theme)
                return try #require(ImageRenderer(content: page).cgImage?.dataProvider?.data) as Data
            }
            #expect(try !picturesDiffer(drawn(Text("Harbour")), drawn(Text("Harbour").modifier(DSPressScale(isPressed: true, canPress: false)))), "\(step)")
        }
    }

    @Test func cornersAndPixelsAreAskedForApart() throws {
        func style(_ ios: [String: String]) throws -> DSStyle { try testStyle(["platforms": ["ios": ios]]) }
        let corners = try style(["corners": "system"]), pixels = try style(["pixels": "system"])
        #expect(corners.hasSystemCorners && !DSTheme(style: corners).drawsAsSystem)
        #expect(!pixels.hasSystemCorners && DSTheme(style: pixels).drawsAsSystem)
        #expect(DSLibrary.shared.styles.filter(\.hasSystemPixels).map(\.id) == ["opencode"])
    }

    @Test func aStyleMayGiveTheExactShareOfARole() throws {
        let style = try #require(DSLibrary.shared.style("opencode"))
        for colors in style.themes.flatMap({ [$0.light, $0.dark] }) {
            #expect(colors.surfaceSunken.alpha == 0.08 && colors.surfaceSunken.hex.hasSuffix("14"))
        }
    }

    @Test func aSizeOfThePlatformIsAddedToTheStylesOwn() throws {
        let style = try testStyle([
            "between": ["segmentedControl": ["height": 36], "charts": ["dot": 6, "highSize": 12]],
            "platforms": ["ios": ["between": ["segmentedControl": ["shadow": 4], "charts": ["highSize": 10]]]],
        ])
        #expect(style.between["segmentedControl"]?.sizes["shadow"] == 4 && style.between["segmentedControl"]?.sizes["height"] == 36)
        #expect(style.between["charts"]?.sizes["highSize"] == 10 && style.between["charts"]?.sizes["dot"] == 6)
        let sizes = DSBetweenSizes(["a": 1, "b": 2], looks: ["x": ["a": 3, "b": 4]]).merging(DSBetweenSizes(["b": 5], looks: ["x": ["b": 6], "y": ["a": 7]]))
        #expect(sizes == DSBetweenSizes(["a": 1, "b": 5], looks: ["x": ["a": 3, "b": 6], "y": ["a": 7]]))
    }

    // MARK: A focus system of the app's own

    @Test func theAppWrapsEveryControlInside() throws {
        final class Heard { var radii: [CGFloat] = []; var activate: [() -> Void] = [] }
        let heard = Heard(), theme = try theme(shrinking)
        nonisolated(unsafe) let box = heard
        let hook = DSFocusHook(id: "test") { control, radius, activate in
            box.radii.append(radius)
            box.activate.append(activate)
            return control
        }
        var chosen = "Day"
        let control = DSSegmentedControl([DSInputOption("Day"), DSInputOption("Week")], selection: Binding { chosen } set: { chosen = $0 }, width: .fill, accessibilityLabel: "")
        _ = try picture(control.environment(\.dsFocusHook, hook), width: 200, theme: theme)
        #expect(heard.radii.count >= 2 && heard.radii.allSatisfy { $0 == 7 }, "\(heard.radii)")
        heard.activate.forEach { $0() }
        #expect(chosen == "Week", "a key does what a tap does")
    }

    @Test func theLabelChangesWithTheThumb() throws {
        for style in DSLibrary.shared.styles {
            let theme = DSTheme(style: style), look = DSSegmentLook(theme, line: 20)
            #expect(look.slides == (style.id == "opencode"), "\(style.id)")
            #expect(look.labelMove == (look.slides ? look.thumbMove : theme.motion.animation(.quick)), "\(style.id)")
        }
    }

    /// A ring is left out where the control was handed over, and nowhere else: a hook set round a whole screen takes no ring from the rest.
    @Test func onlyAControlThatWasHandedOverLosesItsRing() throws {
        let hook = DSFocusHook(id: "test") { control, _, _ in control }
        func hasRing(_ view: some View, hook: DSFocusHook?) throws -> Bool {
            func drawn(_ state: DSPreviewState?) throws -> Data {
                let page = view.padding(12).environment(\.dsPreviewState, state).environment(\.dsFocusHook, hook)
                return try #require(picture(page, width: 200, theme: theme(shrinking)).dataProvider?.data) as Data
            }
            return try picturesDiffer(drawn(.focused), drawn(nil))
        }
        let button = DSButton("Go") {}, box = DSCheckbox("Wind", isChecked: .constant(true))
        let segments = DSSegmentedControl([DSInputOption("Day"), DSInputOption("Week")], selection: .constant("Day"), accessibilityLabel: "")
        let chips = DSChips([DSInputOption("Day")], selection: .constant(String?.none), layout: .wrap, accessibilityLabel: "")
        for (name, view) in [("checkbox", AnyView(box))] {
            #expect(try hasRing(view, hook: nil) && hasRing(view, hook: hook), "\(name) does not read the hook")
        }
        for (name, view) in [("segments", AnyView(segments)), ("chips", AnyView(chips)), ("button", AnyView(button))] {
            #expect(try hasRing(view, hook: nil), "\(name)")
            #expect(try !hasRing(view, hook: hook), "the host draws the ring of \(name)")
        }
    }

    // MARK: Empty State, Status Label, Page Indicator

    private let empty: [String: Any] = ["components": ["emptyState": [
        "align": "center", "iconContainer": "none", "iconSize": "controlMd", "iconGap": "lg", "bodyGap": "md", "actionGap": "lg", "actionWidth": "fill", "bodyWidth": "fill", "padX": "xl", "padY": "none",
    ]]]

    @Test func theAppsOwnActionsStandInTheirPlaces() throws {
        let theme = try theme(empty), space = theme.space
        func height(first: Bool, second: Bool) throws -> Int {
            try picture(DSEmptyState(
                title: "Nothing here", body: "Not yet", showsGlyph: false,
                actionContent: { if first { Color.red.frame(height: 40) } }, secondaryActionContent: { if second { Color.red.frame(height: 40) } }
            ), width: 300, theme: theme).height
        }
        let both = try picture(DSEmptyState(
            title: "Nothing here", body: "Not yet", showsGlyph: false, actionContent: { Color.red.frame(height: 40) }, secondaryActionContent: { Color.red.frame(height: 40) }
        ), width: 300, theme: theme)
        let place = try red(both), words = try picture(DSEmptyState(title: "Nothing here", body: "Not yet", showsGlyph: false), width: 300, theme: theme)
        #expect(place.minX == space.xl && place.width == 300 - 2 * space.xl && place.height == 80 + space.sm, "\(place)")
        #expect(abs(place.minY - CGFloat(words.height) - space.lg) <= 1 && abs(place.maxY - CGFloat(both.height)) <= 1, "\(place) \(words.height) \(both.height)")
    }

    @Test func aGlyphIsAsLargeAsTheStyleSaysOrNotThere() throws {
        let theme = try theme(empty)
        func height(_ shows: Bool) throws -> Int { try picture(DSEmptyState(title: "Nothing here", showsGlyph: shows), width: 300, theme: theme).height }
        #expect(try height(true) - height(false) == Int(theme.size.controlMd + theme.space.lg))
    }

    @Test func aDotHasTheSizeAndTheGapOfTheStyle() throws {
        func width(_ gap: String) throws -> Int {
            try picture(DSStatusLabel("Live"), theme: theme(["components": ["statusLabel": ["marker": "dot", "gap": gap]], "between": ["statusLabel": ["dot": 6]]])).width
        }
        #expect(try width("sm") - width("xs") == 4)
        let style = try testStyle(["components": ["statusLabel": ["marker": "dot"]], "between": ["statusLabel": ["dot": 6]]], colors: ["danger": "#FF0000"])
        let dot = try red(picture(DSStatusLabel("Live", tone: .danger), theme: DSTheme(style: style)))
        #expect(dot.width == 6 && dot.height == 6, "\(dot)")
    }

    // MARK: Progress Bar, Spinner, corners

    @Test func theMovingPieceIsAsLongAsTheStyleSays() {
        func bar(_ width: CGFloat, narrow: Bool) -> CGFloat {
            TravellingBar(width: width, bar: ProgressFill(color: .red, radius: 0, line: 0, hasStartLine: false, hasEndLine: false), isStill: true, isNarrow: narrow).length
        }
        #expect(bar(200, narrow: false) == 80 && bar(200, narrow: true) == 60 && bar(50, narrow: true) == 24)
    }

    @Test func aRingHasATrackWhereTheLookAsksForOne() throws {
        let theme = try theme(["looks": ["spinner": ["hex.track": ["track": "borderSoft"]]]], .borderSoft)
        func isRed(_ look: DSSpinnerLook?) throws -> Bool { try !red(picture(DSSpinner(size: .xl, tone: .muted, look: look), theme: theme)).isNull }
        #expect(try isRed(.own("hex.track")) && !isRed(nil))
        #expect(try picture(DSSpinner(size: .xl), theme: theme).width == 32)
    }

    @Test func aPillHasTheSystemsEndsWhereTheStyleAsks() throws {
        func path(_ corners: String?, _ size: CGSize, capsule: Bool = false) throws -> Path {
            let theme = try theme(corners.map { ["platforms": ["ios": ["corners": $0]]] } ?? [:])
            return dsShape(999).like(theme, isCapsule: capsule).path(in: CGRect(origin: .zero, size: size))
        }
        let pill = CGSize(width: 100, height: 26), square = CGSize(width: 26, height: 26)
        #expect(try path("system", pill) == Capsule().path(in: CGRect(origin: .zero, size: pill)))
        #expect(try path(nil, pill) == Capsule(style: .circular).path(in: CGRect(origin: .zero, size: pill)))
        #expect(try path("system", square) == path(nil, square), "a circle stays one")
        #expect(try path("system", square, capsule: true) == Capsule().path(in: CGRect(origin: .zero, size: square)))
    }

    @Test func thePageThatShowsIsAWideDot() throws {
        let changes: [String: Any] = ["components": ["pageIndicator": ["shape": "pill", "color": "text", "radius": "full"]], "between": ["pageIndicator": ["dot": 7, "gap": 6, "wide": 18]]]
        let image = try picture(DSPageIndicator(count: 3, current: 2, accessibilityLabel: ""), theme: theme(changes, .text))
        #expect(image.width == 7 + 6 + 18 + 6 + 7 && image.height == 7)
        #expect(try red(image) == CGRect(x: 13, y: 0, width: 18, height: 7))
    }

    /// The darkest pixel on white, from 0 to 255.
    private func darkest(_ image: CGImage) throws -> Int {
        let context = try #require(CGContext(
            data: nil, width: image.width, height: image.height, bitsPerComponent: 8, bytesPerRow: image.width, space: CGColorSpaceCreateDeviceGray(), bitmapInfo: 0
        ))
        context.setFillColor(gray: 1, alpha: 1)
        context.fill(CGRect(x: 0, y: 0, width: image.width, height: image.height))
        context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
        let data = try #require(context.data).assumingMemoryBound(to: UInt8.self)
        return Int((0 ..< image.width * image.height).map { data[$0] }.min() ?? 0)
    }
}
