import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension NavigationPages {
    static let mediaHeader = SpecimenPage.wide(ownStates: ["scrolled"], extra: [
        ExtraBlock(
            "scroll it",
            ExtraItem("over", isWide: true) { MediaSample.page() },
            ExtraItem("under, with an Avatar", isWide: true) { MediaSample.page(height: .short, titlePlace: .under, hasAvatar: true) },
            ExtraItem("tall, with an Avatar", isWide: true) { MediaSample.page(height: .tall, hasAvatar: true) }
        ),
        ExtraBlock("a long title", ExtraItem("moves out when it takes too much", isWide: true) {
            MediaSample(height: .short, title: "The long way round the lighthouse and home by the old canal, with a stop at the mill")
        }),
        ExtraBlock("tint, with foot: page", ExtraItem("scroll it", isWide: true) {
            MediaSample.page(tint: DSColorValue(hex: "#C7D8E8")).specimenSettings("mediaHeader", ["foot": "page", "pageRadius": "none"])
        }),
    ], settings: [
        ExtraBlock("mediaHeader", setting: "actionGlyph", ["auto", "iconMd", "iconLg"], isWide: true) { MediaSample(height: .short) },
        ExtraBlock("mediaHeader", setting: "pageRadius", ["none", "lg", "xl"], isWide: true) { MediaSample() },
        ExtraBlock("mediaHeader", setting: "titleAlign", ["start", "center"], isWide: true) { MediaSample(height: .short) },
        ExtraBlock("mediaHeader", setting: "subtitlePlace", ["below", "above"], isWide: true) { MediaSample(height: .short) },
        ExtraBlock("mediaHeader", setting: "foot", ["edge", "page"], isWide: true) { MediaSample(height: .short) },
        ExtraBlock("mediaHeader", setting: "titleText", ["title", "display"], isWide: true) { MediaSample(height: .short) },
        ExtraBlock("mediaHeader", setting: "subtitleText", ["caption", "body"], isWide: true) { MediaSample(height: .short) },
    ]) { MediaSample(height: $0.variant("height"), titlePlace: $0.variant("titlePlace"), isScrolled: $0.state == "scrolled") }
}

struct MediaSample: View {
    var height = DSMediaHeaderHeight.regular
    var titlePlace = DSMediaHeaderTitlePlace.over
    var title = "Walks by the sea"
    var hasAvatar = false
    var isScrolled = false
    var look: DSMediaHeaderLook?
    var tint: DSColorValue?

    var body: some View {
        DSMediaHeader(
            title, subtitle: "Twelve routes, most of them flat", avatar: hasAvatar ? DSAvatar("WS", size: .large) : nil, height: height, titlePlace: titlePlace,
            leading: .back, leadingLabel: "Back", actions: [DSBarAction(.bookmark, label: "Save") {}, DSBarAction(.share, label: "Share") {}],
            tint: tint, look: look, isScrolled: isScrolled
        ) {
            DSImage(.sample(.three), accessibilityLabel: "A bay between two hills")
        }
    }

    static func page(height: DSMediaHeaderHeight = .regular, titlePlace: DSMediaHeaderTitlePlace = .over, hasAvatar: Bool = false, tint: DSColorValue? = nil) -> some View {
        SpecimenFrame(height: 560) { MediaPage(header: MediaSample(height: height, titlePlace: titlePlace, hasAvatar: hasAvatar, tint: tint)) }
    }
}

private struct MediaPage: View {
    let header: MediaSample
    @Environment(\.dsTheme) private var theme

    private static let lines = [
        "Pack the small tent.", "Buy two train tickets.", "Ask about the ferry.", "Charge the lamp.", "Print the map.", "Find the good flask.",
        "Water the plants.", "Leave a spare key.", "Check the tide times.", "Book a table for four.",
    ]

    var body: some View {
        DSScreenScaffold {
            header
            VStack(alignment: .leading, spacing: theme.space.lg) {
                ForEach(0 ..< 20, id: \.self) { DSText(Self.lines[$0 % Self.lines.count]) }
            }
            .padding(.top, theme.space.lg)
        }
    }
}
