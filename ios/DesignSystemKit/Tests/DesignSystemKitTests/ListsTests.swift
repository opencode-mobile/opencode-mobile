import CoreGraphics
import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

@MainActor
struct ListsTests {
    @Test func variantNamesMatchTheCatalogue() throws {
        let built: [String: [String: [String]]] = [
            "listItem": [
                "lines": DSListItemLines.allCases.map(\.rawValue),
                "leading": DSListItemLeading.allCases.map(\.rawValue),
                "trailing": DSListItemTrailing.allCases.map(\.rawValue),
                "leadingSize": DSListItemLeadingSize.allCases.map(\.rawValue),
                "tone": DSListItemTone.allCases.map(\.rawValue),
                "toneOf": DSListItemToneOf.allCases.map(\.rawValue),
            ],
            "listGroup": [:],
            "sectionHeader": [
                "action": DSSectionHeader.Action.allCases.map(\.rawValue), "emphasis": DSSectionHeader.Emphasis.allCases.map(\.rawValue),
                "inset": DSSectionHeader.Inset.allCases.map(\.rawValue),
            ],
            "keyValueRow": ["layout": DSKeyValueRow.Layout.allCases.map(\.rawValue)],
            "accordion": ["group": DSAccordion.Group.allCases.map(\.rawValue)],
            "featureItem": ["layout": DSFeatureItem.Layout.allCases.map(\.rawValue), "tone": DSFeatureItem.Tone.allCases.map(\.rawValue)],
            "stepList": ["axis": DSStepList.Axis.allCases.map(\.rawValue)],
        ]
        for (id, variants) in built {
            let entry = try #require(DSLibrary.shared.catalog.component(id))
            let drawn = entry.variants.map { ($0.id, CatalogPending.drawn($0.values, of: "\(id).\($0.id)")) }.filter { !$0.1.isEmpty }
            #expect(Dictionary(uniqueKeysWithValues: drawn) == variants, "\(id)")
        }
        #expect(DSLibrary.shared.catalog.component("stepList")?.states == DSStep.State.allCases.map(\.rawValue))
    }

    @Test func aSingleAccordionKeepsOneItemOpen() {
        #expect(DSAccordion.Group.single.toggling("b", in: ["a"]) == ["b"])
        #expect(DSAccordion.Group.single.toggling("a", in: ["a"]) == [])
        #expect(DSAccordion.Group.multiple.toggling("b", in: ["a"]) == ["a", "b"])
        #expect(DSAccordion.Group.multiple.toggling("a", in: ["a", "b"]) == ["b"])
    }

    @Test func onlyTheOuterRowsOfAGroupAreRound() {
        func corners(rowAt y: CGFloat) -> RectangleCornerRadii {
            .dsRow(8, height: 50, block: CGRect(x: 0, y: -y, width: 300, height: 150))
        }
        #expect(corners(rowAt: 0) == RectangleCornerRadii(topLeading: 8, topTrailing: 8))
        #expect(corners(rowAt: 50) == RectangleCornerRadii())
        #expect(corners(rowAt: 100) == RectangleCornerRadii(bottomLeading: 8, bottomTrailing: 8))
        #expect(RectangleCornerRadii.dsRow(8, height: 50, block: nil) == RectangleCornerRadii())
    }

    /// The fill of a selected row must not stick out of the group's round corners.
    @Test(arguments: ["divider", "gap"])
    func aSelectedRowKeepsInsideTheCorners(separator: String) throws {
        let theme = try DSTheme(style: testStyle(["shape": ["lg": 24]])).overriding(
            "listGroup", ["container": "card", "separator": separator, "radius": "lg", "stroke": "none", "elevation": "none"]
        )
        let group = DSListGroup {
            DSListItem("Tickets", isSelected: true, action: {})
            DSListItem("Alerts", action: {})
        }
        let image = try #require(render(group, theme))
        #expect(try pixel(image, x: 42, y: 42) == pixel(image, x: 4, y: 4), "the corner shows the page")
        #expect(try pixel(image, x: 200, y: 42) != pixel(image, x: 4, y: 4), "the edge shows the row")
    }

    /// Without padding, the selected fill reaches out past the page's text edge and the text stays on it.
    @Test func aRowWithoutPaddingKeepsItsFillOffTheText() throws {
        let theme = try DSTheme(style: testStyle([:])).overriding("listItem", ["padX": "none", "selected": "tonal", "selectedRadius": "none"])
        let row = DSListItem("Tickets", isSelected: true, action: {})
        let room = Int(theme.space.sm)
        let free = try #require(render(row, theme))
        #expect(try pixel(free, x: 40 - room + 1, y: 44) != pixel(free, x: 4, y: 4), "the fill reaches out")
        #expect(try pixel(free, x: 40 - room - 2, y: 44) == pixel(free, x: 4, y: 4), "and ends there")

        // A plain group is the same; in a card the fill stops at the card's edge and the text moves in.
        let plain = try #require(render(DSListGroup { row }, theme.overriding("listGroup", ["container": "plain"])))
        #expect(try pixel(plain, x: 40 - room + 1, y: 44) != pixel(plain, x: 4, y: 4))
        let card = theme.overriding("listGroup", ["container": "card", "elevation": "none"])
        #expect(try pixel(#require(render(DSListGroup { row }, card)), x: 38, y: 60) == pixel(free, x: 4, y: 4))
        #expect(DSRowInsets(card, hasEdges: true).content == theme.space.sm)
        let narrow = DSRowInsets(theme.overriding("listItem", ["padX": "xs"]), hasEdges: false)
        #expect(narrow.content == theme.space.sm && narrow.outset == theme.space.sm - theme.space.xs)
        #expect(DSRowInsets(card, hasEdges: true).outset == 0)
    }

    /// `selectedRadius` rounds a row on the page and in a plain group; a card's rows keep the card's corners.
    @Test func selectedRadiusSkipsRowsInACard() throws {
        func changes(_ container: String) throws -> Bool {
            let theme = try DSTheme(style: testStyle([:])).overriding("listGroup", ["container": container])
            func picture(_ radius: String) throws -> Data {
                let group = DSListGroup { DSListItem("Tickets", isSelected: true, action: {}) }
                return try #require(render(group, theme.overriding("listItem", ["selectedRadius": radius]))?.dataProvider?.data) as Data
            }
            return try picturesDiffer(picture("none"), picture("lg"))
        }
        #expect(try changes("plain"))
        #expect(try !changes("card"))
    }

    @Test func aPlainAccordionStartsWhereAListItemDoes() throws {
        let base = DSTheme(style: DSLibrary.shared.defaultStyle)
        func changes(_ container: String) throws -> Bool {
            let theme = base.overriding("accordion", ["container": container])
            return try picturesDiffer(
                picture("accordion", theme.overriding("listItem", ["padX": "none"])), picture("accordion", theme.overriding("listItem", ["padX": "xxl"]))
            )
        }
        #expect(try changes("plain"))
        #expect(try !changes("card"))
    }

    /// The half is a share: each longest word gets its room first.
    @Test func theKeyAndTheValueShareTheRow() {
        func key(_ keyWord: CGFloat, _ valueWord: CGFloat) -> CGFloat? { DSKeyValueShare.key(row: 300, gap: 20, keyWord: keyWord, valueWord: valueWord) }
        #expect(key(100, 100) == 150 && key(200, 60) == 200 && key(80, 170) == 110)
        #expect(key(200, 81) == nil && key(200, 80) == 200)
    }

    @Test func aKeyValueRowInAGroupHasTheItemPadding() throws {
        let base = DSTheme(style: DSLibrary.shared.defaultStyle)
        func height(_ space: String) throws -> Int {
            let theme = base.overriding("listItem", ["padY": space])
            return try #require(render(DSListGroup { DSKeyValueRow("Seats", value: "21") }, theme)).height
        }
        #expect(try height("xl") - height("none") == Int(base.space.xl * 2))
    }

    /// Two or more words for every setting must give as many different pictures.
    @Test(arguments: ["listItem", "listGroup", "sectionHeader", "keyValueRow", "accordion", "featureItem", "stepList"])
    func everySettingChangesTheDrawing(id: String) throws {
        let own = try DSTheme(style: openCodeWithItsLines())
            .overriding("accordion", ["container": "card"])
        // This style leaves the faintest colour to `textMuted` and the fainter line to `border`.
        let base = own.with(colors: own.colors.replacing([.textFaint: Color(white: 0.6), .borderSoft: Color(white: 0.97)]), wash: nil)
        // The same settings give the same picture, so a difference below comes from the setting.
        #expect(try !picturesDiffer(picture(id, base), picture(id, base)))
        for resolved in base.component(id).settings where !CatalogPending.settings.contains("\(id).\(resolved.key)") {
            let words = try CatalogPending.drawn(#require(resolved.setting.options ?? Self.steps[resolved.setting.type ?? ""]), of: "\(id).\(resolved.key)")
                // On the Mac the system's own divider is as thick as `hairline`. The app's pictures show it on iOS.
                .filter { "\(id).\(resolved.key).\($0)" != "listGroup.separatorStroke.system" }
                // Only while it is pressed.
                .filter { !["sectionHeader.actionPress.system", "listItem.press.ground"].contains("\(id).\(resolved.key).\($0)") }
            if Self.shownElsewhere.contains("\(id).\(resolved.key)") { continue }
            var pictures: [Data] = []
            // The corners and the line of something that is there only with another setting.
            let container = ["iconRadius": "tonal", "outlineColor": "outline"][resolved.key]
            let isOfCard = id == "listItem" && ["containerRadius", "strokePlace"].contains(resolved.key)
            let base = isOfCard ? base.overriding(id, ["container": "card"]) : "\(id).\(resolved.key)" == "listItem.titleWeight" ? base.overriding(id, ["titleText": "body"]) : container.map { base.overriding(id, ["iconContainer": $0]) } ?? base
            for word in words {
                pictures.append(try picture(id, base.overriding(id, [resolved.key: word])))
            }
            for (index, picture) in pictures.enumerated() {
                #expect(!pictures[..<index].contains { !picturesDiffer($0, picture) }, "\(id).\(resolved.key): \(words[index])")
            }
        }
    }

    /// Only in a pressed or a disabled row, over a footer, or with text of another size. `ListItemPartTests` and `ButtonPartTests` have most of them.
    private static let shownElsewhere = ["listItem.pressPlace", "listItem.disabledPart", "listItem.footerStroke", "listItem.measures", "sectionHeader.trackingGrows"]

    private static let steps = [
        "radius": ["none", "lg"], "stroke": ["none", "thick"], "space": ["none", "xxl"], "size": ["touch", "row"],
        "text": ["caption", "title"], "elevation": ["none", "high"],
    ]

    private func picture(_ id: String, _ theme: DSTheme) throws -> Data {
        try #require(render(sample(id), theme)?.dataProvider?.data) as Data
    }

    /// `content` 320 points wide with 40 points of page around it, at one pixel per point.
    private func render(_ content: some View, _ theme: DSTheme) -> CGImage? {
        ImageRenderer(
            content: content
                .frame(width: 320)
                .padding(40)
                .background(theme.colors.bg)
                .drawnStill(in: theme)
        ).cgImage
    }

    private func pixel(_ image: CGImage, x: Int, y: Int) throws -> [UInt8] {
        let data = try #require(image.dataProvider?.data) as Data
        let size = image.bitsPerPixel / 8
        let start = y * image.bytesPerRow + x * size
        return Array(data[start ..< start + size])
    }

    @ViewBuilder private func sample(_ id: String) -> some View {
        switch id {
        case "listItem":
            // One row at its smallest height, one with a subtitle, and one for each trailing part that has settings.
            VStack {
                DSListItem("Morning walk", isSelected: true, action: {})
                DSListItem("Morning walk", subtitle: "Along the river", lines: .two, leading: .icon, action: {}) { DSIcon(.star) }
                DSListItem("Distance", trailing: .value, trailingContent: { Text("4 km") })
                DSListItem("Distance", subtitle: "Along the river and back over the old bridge, before the shops open", lines: .three, trailing: .chevron)
                DSListItem("Distance", trailing: .badge, trailingContent: { DSImage(.loading).frame(maxWidth: 60) })
                DSListItem(
                    "Harbour", subtitle: "Two hours", lines: .two, caption: "14:05", captionMark: DSListItemCaptionMark(.star, accessibilityLabel: "Kept"),
                    status: DSListItemStatus("Waiting", tone: .stale), action: {}
                )
                DSListItem("Closed", subtitle: "Until May", lines: .two, action: {}).disabled(true)
            }
        case "listGroup":
            DSListGroup(header: "Weekend trip", footer: "Shared") {
                DSListItem("Tickets")
                DSListItem("Alerts")
            }
        case "sectionHeader":
            VStack {
                DSSectionHeader("This week", action: .link, actionContent: "See all") {}
                DSSectionHeader("Harbour", emphasis: .quiet, detail: "24", maxLines: 1, action: .link, actionContent: "See all")
            }
        case "keyValueRow":
            VStack {
                DSKeyValueRow("Departure", value: "Friday 9:40")
                DSKeyValueRow("Departure", value: "Friday 9:40", layout: .stacked)
                DSKeyValueRow("The harbour by the old lighthouse", value: "Friday morning at nine")
                DSKeyValueRow("Harbourmasterslodge", value: "Lighthousekeepers")
                DSKeyValueRow("The harbour by the old lighthouse and the garden", value: "Lighthousekeepersassociationhouse")
            }
        case "accordion":
            DSAccordion([DSAccordionItem("What should I pack?", content: "A warm layer.")], expandedLabel: "Open", collapsedLabel: "Closed", initiallyExpanded: ["What should I pack?"])
        case "featureItem":
            VStack {
                DSFeatureItem(.bell, title: "Gentle reminders", body: "A nudge the evening before.")
                DSFeatureItem(.bell, title: "Gentle reminders")
            }
        default:
            DSStepList([DSStep("Choose", state: .done), DSStep("Book", state: .current), DSStep("Leave", state: .upcoming)], stateLabel: \.rawValue)
        }
    }
}
