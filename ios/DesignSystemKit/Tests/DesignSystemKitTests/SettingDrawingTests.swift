import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

/// Every word of these settings gives a different picture. Lists and feedback have tests of their own for
/// all their settings.
@MainActor
struct SettingDrawingTests {
    @Test(arguments: [
        ("topBar", "actionFill"), ("topBar", "actionGlyph"), ("topBar", "backGlyph"), ("tabBar", "fill"), ("tabBar", "glyphSize"), ("tabBar", "restColor"), ("tabBar", "restWeight"), ("tabBar", "badgeTone"),
        ("topBar", "searchFill"), ("iconButton", "secondaryColor"), ("iconButton", "tertiaryColor"), ("listItem", "valueColor"), ("sectionHeader", "color"),
        ("fab", "color"), ("searchField", "field"), ("searchField", "clear"), ("switch", "thumbColor"),
        ("slider", "thumbSize"), ("slider", "trackColor"), ("chips", "fill"), ("chips", "selectedFill"),
    ])
    func everyWordDrawsDifferently(id: String, key: String) throws {
        // Its page, surface and sunken colours differ, and so do accent and primary, and the roles that Hex takes from others.
        let theme = try DSTheme(style: testStyle(["components": ["topBar": ["actionFill": "ghost"]]], colors: ["surfaceQuiet": "#F4F1E8", "textFaint": "#A8A8A8", "link": "#0B7A55", "borderSoft": "#EFE3D0"]))
        let words = try CatalogPending.drawn(#require(DSLibrary.shared.catalog.component(id)?.settings[key]?.options), of: "\(id).\(key)")
        var pictures: [Data] = []
        for word in words {
            let picture = try picture(id, theme.overriding(id, [key: word]))
            #expect(!pictures.contains { !picturesDiffer($0, picture) }, "\(id).\(key): \(word)")
            pictures.append(picture)
        }
        #expect(words.count > 1)
    }

    @Test func aSmallThumbKeepsTheTouchArea() throws {
        let theme = try DSTheme(style: testStyle([:]))
        func height(_ size: String) throws -> Int {
            try #require(render("slider", theme.overriding("slider", ["thumbSize": size]))).height
        }
        #expect(try height("small") == height("regular"))
    }

    @Test func selectChipsUseTheChipFills() throws {
        let theme = try DSTheme(style: testStyle([:])).overriding("chips", ["fill": "ghost", "selectedFill": "neutral", "stroke": "thick"])
        let style = theme.component("chips")
        let plain = theme.chipBox(style, isSelected: false).fill
        #expect(plain.background == nil && plain.border == nil && plain.content == theme.colors.textMuted)
        let selected = theme.chipBox(style, isSelected: true).fill
        #expect(selected.background == theme.colors.surfaceSunken && selected.border == nil && selected.content == theme.colors.text)
    }

    private func picture(_ id: String, _ theme: DSTheme) throws -> Data {
        try #require(render(id, theme)?.dataProvider?.data) as Data
    }

    private func render(_ id: String, _ theme: DSTheme) -> CGImage? {
        ImageRenderer(content: specimen(id).frame(width: 320).padding(40).background(theme.colors.bg).drawnStill(in: theme)).cgImage
    }

    @ViewBuilder private func specimen(_ id: String) -> some View {
        switch id {
        case "topBar":
            VStack {
                DSTopBar("Trip", leading: .back, leadingLabel: "Back", actions: [DSBarAction(.more, label: "More") {}])
                DSTopBar(search: DSSearchField(text: .constant("harbour"), placeholder: "Search", clearLabel: "Clear"))
            }
        case "iconButton":
            HStack {
                DSIconButton(.plus, accessibilityLabel: "Add") {}
                DSIconButton(.more, accessibilityLabel: "More", emphasis: .tertiary) {}
            }
        case "listItem": DSListItem("Seats", trailing: .value, trailingContent: { Text("21") })
        case "sectionHeader": DSSectionHeader("This week")
        case "tabBar":
            DSTabBar([DSTabBarItem(id: 0, glyph: .home, label: "Home"), DSTabBarItem(id: 1, glyph: .user, label: "Profile", badge: 3)], selection: .constant(0))
        case "fab": DSFloatingActionButton(.plus, labelContent: "New note") {}
        case "searchField": DSSearchField(text: .constant("harbour"), placeholder: "Search", clearLabel: "Clear")
        case "switch":
            HStack {
                DSSwitch(isOn: .constant(true), accessibilityLabel: "Alerts")
                DSSwitch(isOn: .constant(false), accessibilityLabel: "Sounds")
            }
        case "slider": DSSlider(value: .constant(0.5), accessibilityLabel: "Volume")
        default:
            DSChips([DSInputOption("Quiet"), DSInputOption("Garden")], selection: .constant("Quiet"), layout: .wrap, accessibilityLabel: "Filters")
        }
    }
}
