import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// What Button, Icon Button, Link and Section Header took on for an app with components of its own.
@MainActor
struct ButtonPartTests {
    private let base = DSTheme(style: DSLibrary.shared.defaultStyle)
    private var openCode: DSTheme { get throws { try DSTheme(style: #require(DSLibrary.shared.style("opencode"))) } }

    private func near(_ color: DSColorValue, _ other: DSColorValue) -> Bool {
        abs(color.red - other.red) < 0.02 && abs(color.green - other.green) < 0.02 && abs(color.blue - other.blue) < 0.02
    }

    // MARK: Button

    @Test func aPillHasALeastWidthAndOneLine() throws {
        let theme = try openCode.sizing("button", ["pillWidth": 96])
        #expect(try picture(DSButton("Go", size: .medium, shape: .pill) {}, theme: theme).width == 96)
        let long = DSButton("Leave for the harbour before the others do", size: .medium, shape: .pill, maxLines: 1, minScale: 0.7) {}
        #expect(try picture(long, width: 140, theme: theme).height == 40)
    }

    @Test func aPlainDisabledButtonKeepsItsStrength() throws {
        let theme = try openCode.overriding("button", ["disabledLook": "plain"]), colors = theme.colorTheme.light
        let off = try sRGB(picture(DSButton("Go", width: .fill) {}.disabled(true), width: 200, theme: theme))
        #expect(near(off(20, 24), colors.surface))
    }

    @Test func aDisabledAccentButtonIsSmaller() throws {
        let theme = try openCode.overriding("button", ["disabledLook": "plain"]).sizing("button", ["accentOff": 0.96])
        func button(_ isOn: Bool) throws -> CGImage { try picture(DSButton("Go", emphasis: .accent, width: .fill) {}.disabled(!isOn), width: 200, theme: theme) }
        #expect(try sRGB(button(true))(1, 24).blue > 0.3)
        #expect(try sRGB(button(false))(1, 24).blue == 0)
    }

    @Test func aFilledButtonFadesWhilePressed() throws {
        let theme = try openCode.overriding("button", ["press": "fade"])
        func button(_ state: DSPreviewState?) throws -> (Int, Int) -> DSColorValue {
            try sRGB(picture(DSButton("Go", emphasis: .accent, width: .fill) {}.dsPreviewState(state), width: 200, theme: theme))
        }
        let rest = try button(nil), pressed = try button(.pressed)
        #expect(abs(pressed(20, 24).blue / rest(20, 24).blue - 0.92) < 0.02)
        #expect(pressed(0, 24).blue < rest(0, 24).blue / 2)
    }

    @Test func aHeldButtonIsNotPressed() {
        let held = DSHeld()
        var taps = 0
        held.tap { taps += 1 }
        held.isHeld = true
        held.tap { taps += 1 }
        #expect(taps == 1)
        held.tap { taps += 1 }
        #expect(taps == 2)
    }

    // MARK: Icon Button

    @Test func aShapeIsForOneButton() throws {
        let theme = try openCode
        func corner(_ shape: DSIconButton.Shape) throws -> Double { try sRGB(picture(DSIconButton(.bell, accessibilityLabel: "Bell", emphasis: .accent, shape: shape) {}, theme: theme))(4, 4).blue }
        #expect(try corner(.circle) == 0)
        #expect(try corner(.square) > 0.3)
    }

    @Test func lettersTakeThePlaceOfAGlyph() throws {
        let theme = try openCode
        let slash = try picture(DSIconButton(letters: "/", accessibilityLabel: "Commands") {}, theme: theme)
        #expect(slash.width == 40 && slash.height == 40)
        #expect(try differ(slash, picture(DSIconButton(letters: "ab", accessibilityLabel: "Commands") {}, theme: theme)))
    }

    // MARK: Groups

    @Test func aJoinedGroupIsOnePill() throws {
        let theme = try openCode
        let items = [DSButtonGroupItem("Edit", isActive: true) {}, DSButtonGroupItem("Close", words: .hidden, leadingIcon: .close) {}]
        let pill = try picture(DSButtonGroup(items, look: .joined), theme: theme)
        #expect(pill.height == 40)
        #expect(try differ(pill, picture(DSButtonGroup([DSButtonGroupItem("Edit") {}, items[1]], look: .joined), theme: theme)))
    }

    @Test func theTintOfAJoinedButtonLiesWhereTheStyleSaysSo() throws {
        let style = try DSTheme(style: testStyle(["state": ["pressPlace": "over"]]))
        // A tint of the text's colour does not show on words of that colour.
        let theme = style.with(colors: style.colors.replacing([.onAccentSoft: .red]), wash: nil)
        func group(_ place: String) throws -> CGImage {
            try picture(DSButtonGroup([DSButtonGroupItem("Edit", isActive: true) {}]).dsPreviewState(.pressed), theme: theme.overriding("buttonGroup", ["join": "one", "pressPlace": place]))
        }
        #expect(try differ(group("auto"), group("under")))
    }

    @Test func aMixOfTwoColoursStartsAndEndsWithThem() throws {
        let colors = try openCode.colors
        func drawn(_ share: Double) throws -> DSColorValue { try sRGB(picture(colors.surface.dsMixed(with: colors.accent, by: share).frame(width: 4, height: 4)))(2, 2) }
        func plain(_ color: Color) throws -> DSColorValue { try sRGB(picture(color.frame(width: 4, height: 4)))(2, 2) }
        #expect(try near(drawn(0), plain(colors.surface)) && near(drawn(1), plain(colors.accent)))
    }

    private var apart: DSTheme { get throws { try openCode.overriding("splitButton", ["halves": "apart"]) } }

    @Test func theHalvesOfASplitButtonStandApart() throws {
        let theme = try apart
        func button(_ half: DSSplitButtonHalf?) throws -> CGImage {
            try picture(
                DSSplitButton("Deny", emphasis: .accent, size: .medium, menuAccessibilityLabel: "More", isMenuOpen: .constant(false)) {}
                    .dsPreviewState(half == nil ? nil : .pressed).environment(\.dsPreviewHalf, half), theme: theme
            )
        }
        let rest = try button(nil)
        #expect(rest.height == 40)
        // The gap is 2, and the only place in the middle of the height where nothing is drawn.
        let color = try sRGB(rest), gap = (1 ..< rest.width - 1).filter { color($0, 20).blue == 0 }
        #expect(gap.count == 2 && gap.last == gap.first.map { $0 + 1 }, "\(gap)")
        #expect(try differ(rest, button(.main)) && differ(button(.main), button(.menu)))
    }

    /// The ring goes round the half's own corners, not round a circle.
    @Test func bothHalvesOfASplitButtonHaveARingOfTheirOwnCorners() throws {
        final class Heard { var radii: Set<CGFloat> = [] }
        let theme = try apart
        nonisolated(unsafe) let heard = Heard()
        let hook = DSFocusHook(id: "test") { control, radius, _ in
            heard.radii.insert(radius)
            return control
        }
        _ = try picture(DSSplitButton("Deny", size: .medium, menuAccessibilityLabel: "More", isMenuOpen: .constant(false)) {}.environment(\.dsFocusHook, hook), theme: theme)
        #expect(heard.radii == [theme.component("splitButton").radius("radius")])
    }

    // MARK: Touch

    /// Where each control in `view` takes a touch, from the start to the end.
    private func touches(_ view: some View, theme: DSTheme? = nil) throws -> [CGRect] {
        nonisolated(unsafe) let heard = HeardTouches()
        let hook = DSFocusHook(id: "test") { control, _, _ in AnyView(TouchProbe(control: control, heard: heard)) }
        _ = try picture(view.environment(\.dsFocusHook, hook).padding(40).coordinateSpace(.named(TouchProbe.space)), theme: theme ?? openCode)
        return heard.areas.values.sorted { $0.minX < $1.minX }
    }

    @Test func theHalvesOfASplitButtonDoNotShareATouch() throws {
        let areas = try touches(DSSplitButton("Deny", size: .medium, menuAccessibilityLabel: "More", isMenuOpen: .constant(false)) {}, theme: apart)
        try #require(areas.count == 2)
        #expect(areas[0].maxX <= areas[1].minX + 0.01, "\(areas)")
    }

    @Test func theButtonsOfAJoinedGroupDoNotShareATouch() throws {
        let items = [DSButtonGroupItem("Add", words: .hidden, leadingIcon: .plus) {}, DSButtonGroupItem("Edit") {}, DSButtonGroupItem("Close", words: .hidden, leadingIcon: .close) {}]
        let areas = try touches(DSButtonGroup(items, size: .medium, look: .joined))
        try #require(areas.count == 3)
        #expect(zip(areas, areas.dropFirst()).allSatisfy { $0.maxX <= $1.minX + 0.01 }, "\(areas)")
    }

    @Test func aHostLimitsWhereATouchCounts() throws {
        let pill = DSFloatingActionButton(.arrowDown, labelContent: "Harbour", size: .small, label: .extended, look: .quiet) {}
        #expect(try touches(pill).map(\.height) == [44])
        #expect(try touches(pill.dsTouchLimit(.zero)).map(\.height) == [40])
        // Chips say themselves how far apart they are, and the host still has the last word.
        let chip = DSChips([DSInputOption(true, label: "Harbour")], layout: .wrap, look: .own("opencode.menu"), accessibilityLabel: "", selected: [], action: { _ in })
        #expect(try touches(chip).map(\.height) == [40])
        #expect(try touches(chip.dsTouchLimit(.zero)).map(\.height) == [32])
    }

    @Test func aHeaderWithALimitTakesATouchOnItsWords() throws {
        let header = DSSectionHeader("Recent", value: "24h", maxLines: 1, action: .link, actionContent: "See all", pressable: {})
        #expect(try touches(header).map(\.height) == [44, 44])
        #expect(try touches(header.dsTouchLimit(.zero)).allSatisfy { $0.height < 24 })
    }

    // MARK: Section Header

    @Test func aValueShowsThePressOfThePreview() throws {
        let theme = try openCode, header = DSSectionHeader("Recent", value: "24h", maxLines: 1, pressable: {})
        #expect(try differ(picture(header, width: 200, theme: theme), picture(header.dsPreviewState(.pressed), width: 200, theme: theme)))
    }

    @Test func anActionThatOpensNothingIsReadAsAButton() throws {
        func header(_ isButton: Bool) -> some View { DSSectionHeader("Recent", action: .link, actionContent: "Clear", actionIsButton: isButton) }
        #expect(try roles("Clear", in: header(true)) == [.button])
        #expect(try roles("Clear", in: header(false)) == [.link])
    }

    @Test func aLinkSaysWhetherItActsOrLeadsSomewhere() throws {
        #expect(try roles("Clear", in: DSLink("Clear") {}) == [.link])
        #expect(try roles("Clear", in: DSLink("Clear", role: .button) {}) == [.button])
    }

    /// What a screen reader calls each element named `label`.
    private func roles(_ label: String, in view: some View) throws -> [NSAccessibility.Role] {
        startsScreenReader()
        let host = NSHostingView(rootView: view.frame(width: 300).drawnStill(in: try openCode))
        host.frame = CGRect(x: 0, y: 0, width: 300, height: 60)
        let window = NSWindow(contentRect: host.frame, styleMask: .borderless, backing: .buffered, defer: false)
        window.contentView = host
        host.layoutSubtreeIfNeeded()
        func walk(_ element: Any) -> [NSAccessibility.Role] {
            guard let element = element as? NSObject else { return [] }
            let role = element.value(forKey: "accessibilityLabel") as? String == label ? element.value(forKey: "accessibilityRole") as? NSAccessibility.Role : nil
            return (role.map { [$0] } ?? []) + (element.value(forKey: "accessibilityChildren") as? [Any] ?? []).flatMap(walk)
        }
        return walk(host)
    }

    @Test func aHeaderWithoutAnInsetStartsAtItsEdge() throws {
        let theme = base.overriding("sectionHeader", ["padX": "lg"])
        #expect(try differ(picture(DSSectionHeader("Harbour"), width: 200, theme: theme), picture(DSSectionHeader("Harbour", inset: .none), width: 200, theme: theme)))
    }

    @Test func oneLineStaysOneLine() throws {
        let title = "Everything that leaves from the harbour this summer"
        let one = try picture(DSSectionHeader("Harbour", detail: "24"), width: 160).height
        #expect(try picture(DSSectionHeader(title, detail: "24", maxLines: 1), width: 160).height == one)
        #expect(try picture(DSSectionHeader(title, detail: "24"), width: 160).height > one)
    }

    @Test func theRoomBetweenLettersGrowsWhereTheStyleSaysSo() throws {
        func header(_ grows: String) throws -> CGImage {
            let style = try testStyle(["between": ["sectionHeader": ["tracking": 0.6]], "components": ["sectionHeader": ["trackingGrows": grows]]])
            return try picture(DSSectionHeader("Harbour"), width: 300, theme: DSTheme(style: style).drawing(textSize: .given(2)))
        }
        #expect(try differ(header("true"), header("false")))
    }

    @Test func aValueStandsAfterTheTitle() throws {
        let theme = try openCode
        #expect(try differ(picture(DSSectionHeader("Recent", pressable: {}), width: 200, theme: theme), picture(DSSectionHeader("Recent", value: "24h", pressable: {}), width: 200, theme: theme)))
    }

    // MARK: Link

    @Test func aStrongLinkIsUnderlined() throws {
        let theme = try openCode
        #expect(try differ(picture(DSLink("Read on") {}, theme: theme), picture(DSLink("Read on", look: .strong) {}, theme: theme)))
    }

    // MARK: Press

    @Test func aStyleSaysHowAPressIsHere() throws {
        let usual = try testStyle([:]).state
        let state = try testStyle(["state": ["pressPlace": "over", "pressLeast": 0, "holdHaptic": "soft"]]).state
        #expect(state.pressPlace == .over && state.pressLeast == 0 && state.holdHaptic == .soft)
        #expect(usual.pressPlace == nil && usual.pressLeast == nil && usual.holdHaptic == nil)
    }
}

private final class HeardTouches { var areas: [UUID: CGRect] = [:] }

/// Stands where a host wraps a control, and tells where that takes a touch.
private struct TouchProbe: View {
    static let space = "touches"
    let control: AnyView
    let heard: HeardTouches
    @State private var id = UUID()
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsTouchReach) private var reach
    @Environment(\.dsTouchLimit) private var limit

    var body: some View {
        control.background {
            GeometryReader { place in
                let _ = (heard.areas[id] = DSTouchTarget(minimum: theme.size.touch, reach: reach.within(limit)).path(in: place.frame(in: .named(Self.space))).boundingRect)
                Color.clear
            }
        }
    }
}

/// What Chips took on for a chip that opens a menu.
@MainActor
struct MenuChipTests {
    private func chip(_ option: DSInputOption<Bool>, selected: Bool = false, on: Bool = true) throws -> CGImage {
        let theme = try DSTheme(style: #require(DSLibrary.shared.style("opencode")))
        return try picture(
            DSChips([option], layout: .wrap, look: .own("opencode.menu"), accessibilityLabel: "", selected: selected ? [true] : [], action: { _ in }).disabled(!on), theme: theme
        )
    }

    @Test func aMenuHasAChevronAfterItsLabel() throws {
        let plain = try chip(DSInputOption(true, label: "Harbour")), menu = try chip(DSInputOption(true, label: "Harbour", opensMenu: true))
        #expect(plain.height == 32)
        #expect(menu.width == plain.width + 4 + 16)
    }

    @Test func aLetterStandsOnItsGround() throws {
        let letter = try chip(DSInputOption(true, label: "Harbour", letter: DSLeadingLetter("H", color: .red, ground: .red)))
        #expect(try red(letter) == CGRect(x: 12, y: 6, width: 20, height: 20))
    }

    /// In the usual badge, and in a larger one.
    @Test func anEmojiIsLargerThanALetter() throws {
        for style in DSLibrary.shared.styles {
            let theme = DSTheme(style: style)
            #expect(theme.component("chips").emojiSize == 13, "\(style.id)")
            #expect(theme.sizing("chips", ["letter": 24]).component("chips").emojiSize == 15.6, "\(style.id)")
        }
        func badge(_ isEmoji: Bool) throws -> CGRect {
            let option = DSInputOption(true, label: "", letter: DSLeadingLetter("█", color: .red, ground: .white, isEmoji: isEmoji))
            return try red(picture(DSChips([option], layout: .wrap, accessibilityLabel: "", selected: [], action: { _ in }), theme: DSTheme(style: DSLibrary.shared.defaultStyle)))
        }
        #expect(try badge(true).height > badge(false).height + 1)
    }

    @Test func aChosenOneAndADisabledOneDiffer() throws {
        let option = DSInputOption(true, label: "Harbour")
        #expect(try differ(chip(option), chip(option, selected: true)))
        #expect(try differ(chip(option), chip(option, on: false)))
    }
}

/// The quiet look of the Floating Action Button.
@MainActor
struct QuietFloatingButtonTests {
    private func pill(_ look: DSFloatingActionButtonLook?, on: Bool = true, state: DSPreviewState? = nil, sizes: [String: CGFloat] = [:]) throws -> CGImage {
        let theme = try DSTheme(style: #require(DSLibrary.shared.style("opencode"))).sizing("fab", sizes)
        return try picture(
            DSFloatingActionButton(.arrowDown, labelContent: "Harbour", size: .small, label: .extended, look: look) {}.disabled(!on).dsPreviewState(state), theme: theme
        )
    }

    @Test func aStyleCanMakeItLowerAndCloser() throws {
        let quiet = try pill(.quiet, sizes: ["sizeSmall": 36, "padX": 14, "gap": 6]), usual = try pill(.quiet)
        #expect(quiet.height == 36)
        #expect(usual.height == 40)
        #expect(quiet.width < usual.width)
    }

    @Test func aPressAndADisabledOneShow() throws {
        #expect(try differ(pill(.quiet), pill(.quiet, state: .pressed)))
        #expect(try differ(pill(.quiet), pill(.quiet, on: false)))
    }

    /// `glass: system`: a word on glass has the colour it has elsewhere.
    @Test func glassKeepsTheColoursWhereTheStyleSaysSo() throws {
        for (id, keeps) in [("opencode", true), ("linear", false)] {
            let theme = try DSTheme(style: #require(DSLibrary.shared.style(id)))
            let box = DSBox(theme.fill(.raised), radius: 8).glass(true, holds: .words)
            #expect(theme.inside(box).isOnGlass != keeps)
        }
    }
}
