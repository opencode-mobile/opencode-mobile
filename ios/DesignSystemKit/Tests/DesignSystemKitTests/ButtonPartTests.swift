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
        let theme = try openCode
        #expect(try picture(DSButton("Go", size: .medium, shape: .pill) {}, theme: theme).width == 96)
        let long = DSButton("Leave for the harbour before the others do", size: .medium, shape: .pill, maxLines: 1, minScale: 0.7) {}
        #expect(try picture(long, width: 140, theme: theme).height == 40)
    }

    @Test func aPlainDisabledButtonKeepsItsStrength() throws {
        let theme = try openCode, colors = theme.colorTheme.light
        let off = try sRGB(picture(DSButton("Go", width: .fill) {}.disabled(true), width: 200, theme: theme))
        #expect(near(off(20, 24), colors.surface))
    }

    @Test func aDisabledAccentButtonIsSmaller() throws {
        let theme = try openCode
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

    @Test func theHalvesOfASplitButtonStandApart() throws {
        let theme = try openCode
        func button(_ half: DSSplitButtonHalf?) throws -> CGImage {
            try picture(
                DSSplitButton("Deny", emphasis: .accent, size: .medium, menuAccessibilityLabel: "More", isMenuOpen: .constant(false)) {}
                    .dsPreviewState(half == nil ? nil : .pressed).environment(\.dsPreviewHalf, half), theme: theme
            )
        }
        let rest = try button(nil)
        #expect(rest.height == 40)
        // The menu half is 32 wide, and the gap before it 2.
        #expect(try sRGB(rest)(rest.width - 33, 20).blue == 0)
        #expect(try sRGB(rest)(rest.width - 31, 20).blue > 0.3)
        #expect(try differ(rest, button(.main)) && differ(button(.main), button(.menu)))
    }

    // MARK: Section Header

    @Test func aHeaderWithoutAnInsetStartsAtItsEdge() throws {
        let theme = base.overriding("sectionHeader", ["padX": "lg"])
        #expect(try differ(picture(DSSectionHeader("Harbour"), width: 200, theme: theme), picture(DSSectionHeader("Harbour", inset: .none), width: 200, theme: theme)))
    }

    @Test func oneLineStaysOneLine() throws {
        let title = "Everything that leaves from the harbour this summer"
        let one = try picture(DSSectionHeader("Harbour"), width: 160).height
        #expect(try picture(DSSectionHeader(title, detail: "24", maxLines: 1), width: 160).height == one)
        #expect(try picture(DSSectionHeader(title, detail: "24"), width: 160).height > one)
    }

    @Test func theRoomBetweenLettersGrowsWhereTheStyleSaysSo() throws {
        func header(_ grows: String) throws -> CGImage {
            try picture(DSSectionHeader("Harbour"), width: 300, theme: openCode.overriding("sectionHeader", ["trackingGrows": grows]).drawing(textSize: .given(2)))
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
        let state = try openCode.style.state, usual = try testStyle([:]).state
        #expect(state.pressPlace == .over && state.pressLeast == 0 && state.holdHaptic == .soft)
        #expect(usual.pressPlace == nil && usual.pressLeast == nil && usual.holdHaptic == nil)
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
        #expect(menu.width == plain.width + 6 + 14)
    }

    @Test func aLetterStandsOnItsGround() throws {
        let letter = try chip(DSInputOption(true, label: "Harbour", letter: DSLeadingLetter("H", color: .red, ground: .red)))
        #expect(try red(letter) == CGRect(x: 12, y: 7, width: 18, height: 18))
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
    private func pill(_ look: DSFloatingActionButtonLook?, on: Bool = true, state: DSPreviewState? = nil) throws -> CGImage {
        let theme = try DSTheme(style: #require(DSLibrary.shared.style("opencode")))
        return try picture(
            DSFloatingActionButton(.arrowDown, labelContent: "Harbour", size: .small, label: .extended, look: look) {}.disabled(!on).dsPreviewState(state), theme: theme
        )
    }

    @Test func itIsLowerAndCloser() throws {
        let quiet = try pill(.quiet), usual = try pill(nil)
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
