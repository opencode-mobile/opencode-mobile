import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Pages of the `data` group, by catalogue id. Charts and texts are in `DataDocumentPages.swift`.
enum DataPages {
    static let pages: [String: SpecimenPage] = [
        "card": .wide(extra: [
            ExtraBlock("actions", ExtraItem("with buttons", isWide: true) {
                DSCard(cabin.title, body: cabin.body, emphasis: .raised, actions: {
                    DSButton("Book", size: .compact) {}
                    DSButton("Save", emphasis: .secondary, size: .compact) {}
                })
            }),
            ExtraBlock("pressable", ExtraItem("try it", isWide: true) {
                DSCard(cabin.title, body: "Press anywhere on this card.", emphasis: .raised, action: {})
            }),
        ], settings: [
            ExtraBlock("card", setting: "fill", ["surface", "bg", "subtle"], isWide: true) { DSCard(cabin.title, body: cabin.body) },
            ExtraBlock("card", setting: "line", ["solid", "dashed"], isWide: true) { DSCard(cabin.title, body: cabin.body) },
            ExtraBlock("card", setting: "outset", ["none", "sm", "lg"], isWide: true) { DSCard(cabin.title, body: cabin.body) },
        ]) { props in
            DSCard(
                cabin.title, body: cabin.body, emphasis: props.variant("emphasis"), media: props.variant("media"),
                action: props.state == "pressed" ? {} : nil
            )
        },
        "selectableCard": .wide(extra: [
            ExtraBlock("pick one", ExtraItem(isWide: true) { StayPicker() }),
            ExtraBlock("tag and preview", ExtraItem(isWide: true) { stay(isSelected: true) }),
        ], settings: [
            ExtraBlock("selectableCard", setting: "mark", ["auto", "check", "radio"], isWide: true) { stay(isSelected: true) },
            ExtraBlock("selectableCard", setting: "previewPlace", ["below", "end"], isWide: true) { stay(isSelected: false) },
        ]) { props in
            InputDemo(props.state == "selected") { isSelected in
                DSSelectableCard("Cabin", body: "Quiet, by the water", glyph: .home, isSelected: isSelected.wrappedValue) { isSelected.wrappedValue = true }
            }
        },
        "tag": tag,
        "badge": SpecimenPage(extra: [
            ExtraBlock("counts", count(1), count(24), count(128)),
            ExtraBlock("count tones", countTone(.danger), countTone(.accent), countTone(.neutral), countTone(.info)),
        ]) { props in
            let kind: DSBadge.Kind = props.variant("kind")
            DSBadge(kind: kind, tone: props.variant("tone"), count: 3, glyph: .plus, accessibilityLabel: kind == .count ? nil : "New")
        },
        "statTile": SpecimenPage(extra: [
            ExtraBlock("detail", ExtraItem { DSStatTile(value: "42 km", label: "Distance", detail: "of 60 planned").fixedSize() }),
        ]) { props in
            let trend: DSStatTile.Trend = props.variant("trend")
            DSStatTile(
                value: "42 km", label: "Distance", trend: trend, delta: trend == .none ? nil : "12%",
                deltaAccessibilityLabel: trend == .up ? "Up 12%" : "Down 12%"
            )
            .fixedSize()
        },
        "meter": .wide(extra: [
            ExtraBlock("segment tones", segments(.success, 0.25), segments(.warning, 0.75), segments(.danger, 1)),
            ExtraBlock(
                "segments: 4",
                ExtraItem("valueText", isWide: true) { DSMeter("Checklist", value: 0.75, kind: .segments, segments: 4, valueText: "3 of 4") },
                ExtraItem("no value", isWide: true) { DSMeter("2 of 4 · Pack the tent", value: 0.5, kind: .segments, segments: 4, valueText: "") }
            ),
            ExtraBlock("layout: row", ExtraItem(isWide: true) {
                VStack(spacing: 8) {
                    DSMeter("Ferry", value: 0.7, layout: .row, tone: .warning, valueText: "14")
                    DSMeter("Night train", value: 0.2, layout: .row, tone: .info, valueText: "4")
                }
            }),
        ]) { DSMeter("Storage", value: 0.62, kind: $0.variant("kind"), tone: $0.variant("tone")) },
        "mediaTile": mediaTile,
        "carousel": .wide(extra: [
            ExtraBlock(
                "a button in each item",
                ExtraItem("paged", isWide: true) { CarouselSample(kind: .paged, itemWidth: .share(1), hasButton: true) },
                ExtraItem("peek, 88%", isWide: true) { CarouselSample(kind: .peek, itemWidth: .share(0.88), hasButton: true) }
            ),
            ExtraBlock(
                "itemWidth, peek",
                ExtraItem("120 units", isWide: true) { CarouselSample(kind: .peek, itemWidth: .units(120)) },
                ExtraItem("88%", isWide: true) { CarouselSample(kind: .peek, itemWidth: .share(0.88)) }
            ),
            ExtraBlock("heights: equal, itemHeight 140", ExtraItem(isWide: true) { WeatherCarousel() }),
            ExtraBlock("dots on the picture", ExtraItem("paged, over", isWide: true) { CarouselSample(kind: .paged, itemWidth: .share(1), indicator: .over, hasWords: false) }),
        ]) { CarouselSample(kind: $0.variant("kind"), itemWidth: .units(160), indicator: $0.variant("indicator"), hasWords: $0["indicator"] != "over") },
        "pageIndicator": SpecimenPage(extra: [ExtraBlock("position", position(1), position(3), position(5))]) { _ in dots(2) },
        "codeSnippet": SpecimenPage(isWide: { $0["kind"] == "block" }, extra: [
            ExtraBlock("tones", ExtraItem(isWide: true) {
                snippet("stops:\n-  Fish market\n+  Corner bakery\n   Harbour light", .block, tones: [.muted, .danger, .success])
            }),
            ExtraBlock("several lines", ExtraItem("block", isWide: true) {
                snippet("""
                git switch -c new-idea
                git commit --message "Try a different order for the opening chapter"
                git push
                """, .block)
            }),
        ]) { snippet("npm run build", $0.variant("kind"), isCopied: $0.state == "copied") },
    ].merging(documents) { first, _ in first }

    private static func tile(
        _ title: String? = "Hill walks", _ caption: String? = "Six easy routes", source: DSImageSource = .sample(.one),
        shape: DSMediaTile.Shape = .square, align: DSMediaTile.Align = .start, label: String? = nil,
        badge: (any DSPartBadge)? = nil, place: DSMediaTile.BadgePlace = .top
    ) -> some View {
        DSMediaTile(source, title: title, caption: caption, shape: shape, align: align, accessibilityLabel: label, badge: badge, badgePlace: place) {}.specimenWidth(rows: 2.5)
    }

    private static let mediaTile = SpecimenPage(extra: [
        ExtraBlock(
            "words",
            ExtraItem("title") { tile("Hill walks", nil) },
            ExtraItem("caption") { tile(nil, "Quiet routes for a rainy week, chosen for you") },
            ExtraItem("none") { tile(nil, nil, label: "Hills under a low sun") }
        ),
        ExtraBlock("badge", marked(.square, .top), marked(.square, .bottom), marked(.square, .topStart), marked(.wide, .top), marked(.wide, .topStart), marked(.circle, .top), marked(.circle, .bottom), marked(.circle, .topStart)),
        ExtraBlock("long words", ExtraItem {
            tile(
                "Every walk that ends at a harbour with a late ferry home", "From places you follow, plus a few picks for you and your friends",
                source: .sample(.three)
            )
        }),
        ExtraBlock("circle, center", ExtraItem { tile("Robin", "Guide", source: .sample(.four), shape: .circle, align: .center) }),
        ExtraBlock("picture failed", ExtraItem { tile("Lost photo", nil, source: .failed) }),
    ], settings: [
        ExtraBlock("mediaTile", setting: "pictureHeight", ["auto", "controlMd", "controlLg"]) { tile(shape: .wide) },
        ExtraBlock("mediaTile", setting: "pictureRadius", ["none", "sm", "lg"]) { tile() },
        ExtraBlock("mediaTile", setting: "titleLines", ["one", "two"]) { tile("Every walk that ends at a harbour") },
    ]) { tile(shape: $0.variant("shape"), align: $0.variant("align"), badge: $0["badgePlace"] != "top" ? DSBadge(accessibilityLabel: "New") : nil, place: $0.variant("badgePlace")) }

    private static func marked(_ shape: DSMediaTile.Shape, _ place: DSMediaTile.BadgePlace) -> ExtraItem {
        ExtraItem("\(shape.rawValue), \(place.rawValue)", isWide: true) {
            DSFlowLayout {
                ForEach(SampleBadges.all.indices, id: \.self) { DSMediaTile(.sample(.one), title: "Hill walks", shape: shape, badge: SampleBadges.all[$0], badgePlace: place) {}.frame(width: 110) }
                if shape != .circle { DSMediaTile(.sample(.one), title: "Hill walks", shape: shape, badge: DSTag("New", tone: .accent), badgePlace: place) {}.frame(width: 110) }
            }
        }
    }

    private static func stay(isSelected: Bool) -> some View {
        DSSelectableCard("Cabin", body: "Quiet, by the water", tag: "New", tagTone: .accent, isSelected: isSelected) {} preview: {
            DSSamplePicture.two.image.resizable().scaledToFill().frame(width: 72, height: 44).clipShape(dsShape(8))
        }
    }

    private static let cabin = (title: "Cabin by the lake", body: "Sleeps four, with a stove and a small boat.")

    private static let tag = SpecimenPage(extra: [
        ExtraBlock(
            "leading icon",
            ExtraItem("success") { DSTag("Paid", tone: .success, leadingIcon: .check) },
            ExtraItem("danger") { DSTag("Late", tone: .danger, leadingIcon: .clock) }
        ),
        ExtraBlock(
            "maxLines: 1",
            ExtraItem("cut") { DSTag("Waiting for the ferry to come back", maxLines: 1).frame(width: 120) }
        ),
        ExtraBlock(
            "icon only",
            ExtraItem("success") { DSTag(icon: .check, tone: .success, accessibilityLabel: "On time") },
            ExtraItem("warning") { DSTag(icon: .clock, tone: .warning, accessibilityLabel: "Running late") },
            ExtraItem("danger") { DSTag(icon: .close, tone: .danger, accessibilityLabel: "Cancelled") }
        ),
    ], settings: [
        ExtraBlock("tag", setting: "fill", ["tonal", "tint", "outline", "solid", "neutral", "ghost"], isWide: true) {
            DSFlowLayout { ForEach(DSTag.Tone.allCases, id: \.self) { DSTag($0.rawValue.capitalized, tone: $0) } }
        },
    ]) { DSTag("Draft", tone: $0.variant("tone"), size: $0.variant("size")) }

    private static func count(_ count: Int) -> ExtraItem { ExtraItem(count.formatted()) { DSBadge(kind: .count, count: count) } }

    private static func countTone(_ tone: DSBadge.Tone) -> ExtraItem {
        ExtraItem(tone.rawValue) { DSBadge(kind: .count, tone: tone, count: 3) }
    }

    private static func segments(_ tone: DSMeter.Tone, _ value: Double) -> ExtraItem {
        ExtraItem(tone.rawValue, isWide: true) { DSMeter("Storage", value: value, kind: .segments, tone: tone) }
    }

    private static func dots(_ page: Int) -> DSPageIndicator { DSPageIndicator(count: 5, current: page, accessibilityLabel: "Page \(page) of 5") }

    private static func position(_ page: Int) -> ExtraItem { ExtraItem("\(page) of 5") { dots(page) } }

    private static func snippet(_ code: String, _ kind: DSCodeSnippet.Kind, tones: [DSCodeSnippet.LineTone?] = [], isCopied: Bool = false) -> DSCodeSnippet {
        DSCodeSnippet(code, kind: kind, tones: tones, copyLabel: "Copy", copiedLabel: "Copied", isCopied: isCopied)
    }
}

struct WeatherCarousel: View {
    var look: DSCarouselLook?

    var body: some View {
        let days = [("Rain", "From noon"), ("Wind", "Light in the morning, strong by the time the last boat leaves"), ("Tide", "High at six")]
        DSCarousel(kind: .peek, itemWidth: .units(160), heights: .equal, itemHeight: 140, look: look, count: days.count, accessibilityLabel: "Weather") {
            DSCard(days[$0].0, body: days[$0].1, emphasis: .tonal)
        }
    }
}

private struct CarouselSample: View {
    let kind: DSCarouselKind
    let itemWidth: DSCarouselItemWidth
    var indicator = DSCarouselIndicator.below
    var hasWords = true
    var hasButton = false
    @SpecimenValue private var current = 0
    @Environment(\.dsTheme) private var theme

    private static let places: [(name: String, picture: DSSamplePicture)] = [
        ("Hill hut", .one), ("Harbour room", .three), ("Old town loft", .five), ("Lake house", .two),
    ]

    var body: some View {
        DSCarousel(
            kind: kind, itemWidth: itemWidth, indicator: indicator, count: Self.places.count, current: $current, accessibilityLabel: "Places to stay",
            positionLabel: { "Page \($0 + 1) of \(Self.places.count)" }
        ) { index in
            VStack(alignment: .leading, spacing: theme.space.sm) {
                DSImage(.sample(Self.places[index].picture), ratio: kind == .paged ? .wide : .square, accessibilityLabel: Self.places[index].name)
                if hasWords { DSText(Self.places[index].name, role: .bodyStrong) }
                if hasButton { DSButton("See \(Self.places[index].name.lowercased())", emphasis: .secondary) {} }
            }
        }
    }
}

private struct StayPicker: View {
    @SpecimenValue private var choice = "Cabin"
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(spacing: theme.space.lg) {
            option("Cabin", "Quiet, by the water", .home)
            option("Hostel", "In the middle of town", .globe)
            option("Tent", "Under the pines", .moon)
        }
    }

    private func option(_ title: String, _ body: String, _ glyph: DSGlyph) -> some View {
        DSSelectableCard(title, body: body, glyph: glyph, isSelected: choice == title) { choice = title }
    }
}
