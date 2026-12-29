import DesignSystemKit
import SwiftUI

/// Examples of List Item's leading sizes, its tones and the settings of its parts.
@MainActor
enum RowExamples {
    static let extra: [ExtraBlock] = DSListItemLeadingSize.allCases.map { size in
        ExtraBlock(
            "leadingSize: \(size.rawValue)",
            ExtraItem("cover", isWide: true) {
                DSListItem("Harbour at dawn", subtitle: "Twelve photos", lines: .two, leading: .avatar, leadingSize: size, action: {}, leadingContent: { DSImage(.sample(.one)) })
            },
            ExtraItem("contain", isWide: true) {
                DSListItem("Rowing boat", subtitle: "On the upper lake", lines: .two, leading: .avatar, leadingSize: size, action: {}, leadingContent: {
                    DSImage(.sample(.three), fit: .contain)
                })
            },
            ExtraItem("avatar", isWide: true) {
                DSListItem("Harbour choir", subtitle: "Sings on Thursdays", lines: .two, leading: .avatar, leadingSize: size, action: {}, leadingContent: {
                    DSAvatar("HC", size: .medium)
                })
            }
        )
    } + DSListItemToneOf.allCases.map { of in
        ExtraBlock(
            "tone, toneOf: \(of.rawValue)",
            toned(.muted, of, .calendar, "No day picked yet", "Not set"), toned(.accent, of, .phone, "Ask the harbour desk", "Open"),
            toned(.danger, of, .trash, "Remove the last walk", "1"),
            ExtraItem("danger, chevron", isWide: true) { DSListItem("Last pairs, half price", trailing: .chevron, tone: .danger, toneOf: of, action: {}) }
        )
    } + [
        ExtraBlock("trailingPicture: an Image at the end", ExtraItem(isWide: true) {
            DSListItem("Harbour at dawn", subtitle: "Twelve photos", lines: .two, trailing: .badge, action: {}, trailingContent: { DSImage(.sample(.three)) })
                .specimenSettings("listItem", ["trailingPicture": "controlMd"])
        }),
    ]

    static let settings: [ExtraBlock] = [
        ExtraBlock("listItem", setting: "iconContainer", ["none", "tonal", "outline", "solid"], isWide: true) { walk() },
        ExtraBlock("iconRadius", radius("tonal", "none"), radius("tonal", "sm"), radius("solid", "sm"), radius("solid", "full")),
        ExtraBlock("listItem", setting: "leadingGlyph", ["iconSm", "iconMd", "iconLg"], isWide: true) { walk() },
        ExtraBlock("listItem", setting: "leadingColor", ["text", "textMuted", "accent", "textFaint"], isWide: true) { walk() },
        ExtraBlock("listItem", setting: "leadingGap", ["auto", "sm", "lg"], isWide: true) { walk() },
        ExtraBlock("listItem", setting: "textGap", ["none", "xs", "sm"], isWide: true) { walk() },
        ExtraBlock("listItem", setting: "leadingColumn", ["auto", "controlSm", "controlMd", "controlLg"], isWide: true) { walk() },
        ExtraBlock("listItem", setting: "trailingAlign", ["auto", "title", "center"], isWide: true) {
            DSListGroup {
                DSListItem("Morning walk", subtitle: long, lines: .three, trailing: .value, action: {}, trailingContent: { DSRowValue("Daily") })
                DSListItem("Evening walk", subtitle: long, lines: .three, trailing: .control, controlIsSeparate: true, action: {}, trailingContent: {
                    DSIconButton(.more, accessibilityLabel: "More", emphasis: .tertiary) {}
                })
            }
        },
        ExtraBlock("listItem", setting: "chevronSize", ["iconSm", "iconMd", "iconLg", "iconXl"], isWide: true) { walk() },
        ExtraBlock("listItem", setting: "chevronColor", ["text", "textMuted", "accent"], isWide: true) { walk() },
    ]

    private static let long = "Along the river and back over the old bridge, before the shops open and the paths fill up."

    private static func walk() -> some View {
        DSListItem("Morning walk", leading: .icon, trailing: .chevron, action: {}, leadingContent: { DSIcon(.pin) })
    }

    private static func radius(_ container: String, _ radius: String) -> ExtraItem {
        ExtraItem("\(container), \(radius)", isWide: true) { walk().specimenSettings("listItem", ["iconContainer": container, "iconRadius": radius]) }
    }

    private static func toned(_ tone: DSListItemTone, _ of: DSListItemToneOf, _ glyph: DSGlyph, _ title: String, _ value: String) -> ExtraItem {
        ExtraItem(tone.rawValue, isWide: true) {
            DSListItem(title, leading: .icon, trailing: .value, tone: tone, toneOf: of, action: {}, leadingContent: { DSIcon(glyph) }, trailingContent: { DSRowValue(value) })
        }
    }
}
