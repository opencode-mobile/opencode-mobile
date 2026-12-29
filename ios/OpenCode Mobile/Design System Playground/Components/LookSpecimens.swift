import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The named looks of a component, first in its Settings: what each changes, then the default and each look drawn.
struct LookSpecimens: View {
    let component: DSCatalogComponent
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let names = theme.looks(of: component.id)
        VStack(alignment: .leading, spacing: 8) {
            VStack(alignment: .leading, spacing: 4) {
                Text("look").tool(.code, .faint).accessibilityAddTraits(.isHeader)
                if names.isEmpty { Text("No looks in this style").tool(.body, .muted) }
                ForEach(names, id: \.self) { Text("\($0): \(words(of: $0))").tool(.caption) }
                let missing = component.looks.filter { !names.contains($0) }
                if !names.isEmpty, !missing.isEmpty { Text("Not in this style: \(missing.joined(separator: ", "))").tool(.caption, .muted) }
            }
            .fixedSize(horizontal: false, vertical: true)
            .toolMargins()
            if !names.isEmpty, let sample = LookSamples.all[component.id] {
                Stage {
                    WrapLayout(spacing: 32, lines: 24) {
                        specimen(nil, settings: settings(of: names[0]), sample)
                        ForEach(names, id: \.self) { specimen($0, settings: settings(of: $0), sample) }
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func specimen(_ name: String?, settings: [String: String], _ sample: LookSample) -> some View {
        Specimen(name ?? "default", isWide: sample.isWide) {
            let drawn = sample.draw(name, settings)
            if name == "onPicture" {
                // The look brings no colours: they come from what holds the picture.
                DSPictureOverlay {
                    // As large as the sample needs.
                    drawn.padding(16).hidden().accessibilityHidden(true)
                        .overlay { DSSamplePicture.two.image.resizable().scaledToFill() }.clipped()
                } topStart: {
                    drawn
                }
            } else {
                drawn
            }
        }
        .pagePart("look \(name ?? "default")")
    }

    private func settings(of name: String) -> [String: String] { theme.style.looks[component.id]?[name] ?? [:] }
    private func words(of name: String) -> String { settings(of: name).sorted { $0.key < $1.key }.map { "\($0.key) \($0.value)" }.joined(separator: ", ") }
}

/// Draws a component with a look, or without one, in the variant that the look's settings show in.
struct LookSample {
    let isWide: Bool
    let draw: (_ name: String?, _ settings: [String: String]) -> AnyView

    init(isWide: Bool = false, @ViewBuilder draw: @escaping (_ name: String?, _ settings: [String: String]) -> some View) {
        self.isWide = isWide
        self.draw = { AnyView(draw($0, $1)) }
    }
}

/// By catalogue id. Every component with `looks` in the catalogue has one.
enum LookSamples {
    static let all: [String: LookSample] = [
        "surface": LookSample { name, _ in DSSurface(look: name.map(DSSurfaceLook.own)) { DSText("Content") } },
        "divider": LookSample(isWide: true) { name, _ in DSDivider(look: name.map(DSDividerLook.own)) },
        "image": LookSample { name, _ in DSImage(.sample(.one), look: name.map(DSImageLook.own), accessibilityLabel: "Hills").specimenWidth(rows: 2.5) },
        "avatar": LookSample { name, _ in
            HStack(spacing: 16) { ForEach([DSAvatar.Size.small, .large], id: \.self) { DSAvatar("MO", size: $0, accessibilityLabel: "Sample person", look: name.map(DSAvatarLook.own)) } }
        },
        "button": LookSample { name, settings in
            HStack(spacing: 16) {
                ForEach(emphases(settings, usual: "primary"), id: \.self) { emphasis in
                    DSButton("Continue", emphasis: DSButton.Emphasis(rawValue: emphasis) ?? .primary, size: .compact, leadingIcon: .plus, look: name.map(DSButtonLook.own)) {}
                }
            }
        },
        "buttonGroup": LookSample { name, _ in ActionsPages.votes(name.map(DSButtonGroupLook.own)) },
        "iconButton": LookSample { name, settings in
            HStack(spacing: 16) {
                ForEach(emphases(settings, usual: "secondary"), id: \.self) { emphasis in
                    DSIconButton(
                        .plus, accessibilityLabel: "Add", emphasis: DSIconButton.Emphasis(rawValue: emphasis) ?? .secondary,
                        look: name.map(DSIconButtonLook.own)
                    ) {}
                }
            }
        },
        "chips": LookSample(isWide: true) { name, _ in
            InputDemo(String?.some("Quiet")) {
                DSChips(["Quiet", "Garden", "Late"].map { DSInputOption($0) }, selection: $0, look: name.map(DSChipsLook.own), accessibilityLabel: "Filters")
            }
        },
        "textInput": LookSample(isWide: true) { name, _ in InputsPages.named("Autumn walks", look: name.map(DSTextInputLook.own)) },
        "listItem": LookSample(isWide: true) { name, _ in
            DSListItem(
                "Harbour walk", subtitle: "Two hours, mostly flat", lines: .two, leading: .icon, trailing: .chevron, look: name.map(DSListItemLook.own),
                action: {}, leadingContent: { DSIcon(.pin) }
            )
        },
        "listGroup": LookSample(isWide: true) { name, _ in
            DSListGroup(look: name.map(DSListGroupLook.own)) {
                DSListItem("Harbour walk", trailing: .chevron, action: {})
                DSListItem("Lighthouse", trailing: .chevron, action: {})
            }
        },
        "card": LookSample(isWide: true) { name, _ in DSCard("Cabin by the lake", body: "Sleeps four, with a stove and a small boat.", look: name.map(DSCardLook.own)) },
        "carousel": LookSample(isWide: true) { name, _ in WeatherCarousel(look: name.map(DSCarouselLook.own)) },
        "tag": LookSample { name, _ in
            HStack(spacing: 16) {
                DSTag("Draft", look: name.map(DSTagLook.own))
                DSTag("Paid", tone: .success, look: name.map(DSTagLook.own))
                DSTag("Late", tone: .danger, look: name.map(DSTagLook.own))
            }
        },
        "chatMessage": LookSample(isWide: true) { name, _ in
            DSChatMessage(text: "The ferry leaves at ten past nine", time: "9:41", look: name.map(DSChatMessageLook.own))
        },
        "pageSection": LookSample(isWide: true) { name, _ in SectionSample(look: name.map(DSPageSectionLook.own)) },
        "topBar": LookSample(isWide: true) { name, _ in
            DSTopBar(
                "Weekend trip", subtitle: "Two days", leading: .back, leadingLabel: "Back", look: name.map(DSTopBarLook.own),
                actions: [DSBarAction(.more, label: "More") {}]
            )
        },
        "mediaHeader": LookSample(isWide: true) { name, _ in MediaSample(height: .short, look: name.map(DSMediaHeaderLook.own)) },
        "tabs": LookSample(isWide: true) { name, _ in
            InputDemo("Route") {
                DSTabs(["Route", "Notes"].map { DSTabsItem(id: $0, label: $0) }, selection: $0, look: name.map(DSTabsLook.own))
            }
        },
        "screenScaffold": LookSample(isWide: true) { name, _ in
            SpecimenFrame(height: 200) {
                DSScreenScaffold(scrolls: false, look: name.map(DSScreenScaffoldLook.own)) {
                    DSText("The page's edge, and the bar's with it.")
                } topBar: {
                    DSTopBar("Notes", actions: [DSBarAction(.more, label: "More") {}])
                }
            }
        },
        "bottomSheet": LookSample(isWide: true) { name, _ in
            OverlayFrame {
                DSBottomSheet("Sort places", look: name.map(DSBottomSheetLook.own), actions: [DSOverlayAction("Done")], dismissLabel: "Close") {
                    DSText("Nearest first")
                }
            }
        },
        "modal": LookSample(isWide: true) { name, _ in
            OverlayFrame { DSModal("New trip", leadingLabel: "Close", look: name.map(DSModalLook.own)) { DSText("Where to?") } }
        },
    ]

    /// The emphases whose drawing the settings change.
    private static func emphases(_ settings: [String: String], usual: String) -> [String] {
        let found = ["primary", "secondary", "tertiary"].filter { emphasis in settings.keys.contains { $0.hasPrefix(emphasis) } }
        return found.isEmpty ? [usual] : found
    }
}
