import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension DataPages {
    // MARK: Picture Overlay

    static let pictureOverlay = SpecimenPage.wide(extra: [
        ExtraBlock("a gallery", ExtraItem(isWide: true) {
            DSPictureOverlay(indicator: DSPageIndicator(count: 5, current: 2, accessibilityLabel: "Picture 2 of 5")) {
                DSImage(.sample(.three), accessibilityLabel: "A bay between two hills")
            } topEnd: {
                DSTag("2 of 5")
            }
        }),
        ExtraBlock("a teaser", teaser(.bottom), teaser(.top)),
        ExtraBlock("pressable", ExtraItem("try it", isWide: true) {
            DSPictureOverlay(title: "A night on the hill", accessibilityLabel: "Hills at night", action: {}) {
                DSImage(.sample(.two), ratio: .wide, accessibilityLabel: "Hills at night")
            } topEnd: {
                heart
            }
        }),
        ExtraBlock("160 units", ExtraItem {
            DSPictureOverlay(title: "Hill hut") {
                DSImage(.sample(.one), accessibilityLabel: "Hills under a low sun")
            } topStart: {
                DSTag("Open late")
            } topEnd: {
                heart
            }
            .frame(width: 160)
        }),
        ExtraBlock("too many words", ExtraItem("they move under it", isWide: true) {
            DSPictureOverlay(title: "The long way round the lighthouse and home by the old canal, with a stop at the mill", caption: "A whole day, best in May") {
                DSImage(.sample(.one), ratio: .wide, accessibilityLabel: "Hills under a low sun")
            }
            .frame(maxWidth: 200)
        }),
    ], settings: [
        ExtraBlock("pictureOverlay", setting: "pad", ["sm", "md", "lg"], isWide: true) { hut() },
        ExtraBlock("pictureOverlay", setting: "shade", ["fade", "block"], isWide: true) { hut() },
        ExtraBlock("pictureOverlay", setting: "titleText", ["bodyStrong", "heading", "title"], isWide: true) { hut() },
        ExtraBlock("pictureOverlay", setting: "captionText", ["caption", "body"], isWide: true) { hut() },
    ]) { hut(mode: $0.variant("mode"), wordsPlace: $0.variant("wordsPlace")) }

    private static var heart: some View { DSIconButton(.heart, accessibilityLabel: "Save", size: .compact) {} }

    private static func hut(mode: DSPictureOverlayMode = .dark, wordsPlace: DSPictureOverlayWordsPlace = .bottom) -> some View {
        DSPictureOverlay(mode: mode, wordsPlace: wordsPlace, title: "The long way up", caption: "Four hours, best in May") {
            DSImage(.sample(.one), ratio: .wide, accessibilityLabel: "Hills under a low sun")
        } topStart: {
            DSTag("New")
        } topEnd: {
            heart
        }
    }

    private static func teaser(_ place: DSPictureOverlayWordsPlace) -> ExtraItem {
        ExtraItem(place.rawValue, isWide: true) {
            DSPictureOverlay(wordsPlace: place, title: "The old town", caption: "Ten minutes from the station") {
                DSImage(.sample(.five), accessibilityLabel: "An old town at dusk")
            } topStart: {
                DSTag("New", tone: .accent)
            } bottomEnd: {
                DSButton("Plan a visit", emphasis: .secondary, size: .compact) {}
            }
        }
    }

    // MARK: Clamped Content

    static let clampedContent = SpecimenPage.wide(ownStates: ["expanded"], extra: [
        ExtraBlock("short enough", ExtraItem(isWide: true) { DSClampedContent(moreLabel: "Show more") { DSText("Open every day until six.") } }),
        ExtraBlock("on a sunken Surface", ExtraItem(isWide: true) { DSSurface(level: .sunken) { ClampSample() } }),
        ExtraBlock("stays open", ExtraItem("no label to close it", isWide: true) { ClampSample(lessLabel: nil) }),
    ], settings: [
        ExtraBlock("clampedContent", setting: "cut", ["fade", "plain"], isWide: true) { ClampSample() },
        ExtraBlock("clampedContent", setting: "align", ["start", "center"], isWide: true) { ClampSample() },
    ]) { ClampSample(height: $0.variant("height"), isOpen: $0.state == "expanded") }
}

private struct ClampSample: View {
    var height = DSClampedContentHeight.short
    var lessLabel: String? = "Show less"
    var isOpen = false
    @State private var opened: Bool?

    private static let document = DSMarkdownDocument([
        .paragraph([.text("The path starts behind the boat house and keeps close to the water for the first hour. It is flat, and wide enough for two.")]),
        .paragraph([.text("After the second bridge it turns inland and climbs through the pines. The ground is soft here, so take shoes that may get wet.")]),
        .bulletList([[.text("Water at the start and at the hut")], [.text("A bench at every bridge")], [.text("No shade on the last part")]]),
        .paragraph([.text("The top is a flat rock with room for a few people. On a clear day the whole bay can be seen from it, and the lighthouse on the far side.")]),
        .paragraph([.text("Go back the same way, or follow the "), .link(destination: "https://example.com", [.text("road")]), .text(" down to the village.")]),
    ])

    var body: some View {
        DSClampedContent(
            height: height, moreLabel: "Show more", lessLabel: lessLabel, expandedValue: "Expanded", collapsedValue: "Collapsed",
            isExpanded: Binding { opened ?? isOpen } set: { opened = $0 }
        ) {
            DSRenderedMarkdown(Self.document, imageLabel: "Image", words: .sample) { _ in }
        }
    }
}

/// A part of a page between two others, from one edge of the page to the other.
struct SectionSample: View {
    var ground = DSPageSectionGround.sunken
    var look: DSPageSectionLook?
    var hasBand = false
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.lg) {
            DSText("Three walks start at the station.")
            if hasBand {
                DSPageSection(ground: .surface, header: DSSectionHeader("By the water"), look: look) { rows }.specimenSettings("sectionHeader", ["band": "sunken"])
            } else {
                DSPageSection(ground: ground, header: DSSectionHeader("By the water"), look: look) { rows }
            }
            DSText("All of them end where a bus stops.")
        }
        .dsScreenInset()
        .padding(.vertical, theme.space.md)
        .clipped()
        .overlay { Rectangle().strokeBorder(theme.colors.borderStrong, lineWidth: theme.stroke.thin).allowsHitTesting(false) }
    }

    private var rows: some View {
        ForEach([("Harbour walk", "Two hours, mostly flat"), ("Lighthouse", "Open until six")], id: \.0) { title, detail in
            DSListItem(title, subtitle: detail, lines: .two, trailing: .chevron, action: {})
        }
    }
}

extension LayoutPages {
    static let pageSection = SpecimenPage.wide(extra: [
        ExtraBlock("a band header", ExtraItem(isWide: true) { SectionSample(hasBand: true) }),
        ExtraBlock("Edge to Edge inside", ExtraItem("a picture", isWide: true) { PictureSection() }),
    ], settings: [
        ExtraBlock("pageSection", setting: "padY", ["md", "xl", "xxl"], isWide: true) { SectionSample() },
        ExtraBlock("pageSection", setting: "radius", ["none", "lg"], isWide: true) { SectionSample() },
        ExtraBlock("pageSection", setting: "stroke", ["none", "hairline", "thick"], isWide: true) { SectionSample() },
    ]) { SectionSample(ground: $0.variant("ground")) }
}

private struct PictureSection: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSPageSection(header: DSSectionHeader("From the top")) {
            DSEdgeToEdge { DSImage(.sample(.two), ratio: .wide, accessibilityLabel: "Hills in the evening") }
        }
        .dsScreenInset()
        .clipped()
    }
}
