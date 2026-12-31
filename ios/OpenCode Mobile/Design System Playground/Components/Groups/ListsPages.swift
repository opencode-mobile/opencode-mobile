import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Pages of the `lists` group, by catalogue id. Tables, trees and lists to put in order are in `ListsOrderPages.swift`.
enum ListsPages {
    static let pages: [String: SpecimenPage] = [
        "listItem": .wide(extra: [together, ownContent] + RowExamples.extra, settings: RowExamples.settings) { ListItemSample(props: $0) },
        "listGroup": .wide(extra: [
            ExtraBlock("rows of values", ExtraItem("Key Value Row", isWide: true) {
                DSListGroup(header: "Booking") {
                    DSKeyValueRow("Leaves", value: "Friday 9:40")
                    DSKeyValueRow("Seats", value: "21 and 22")
                    DSKeyValueRow("Price", value: "48.00")
                }
            }),
        ], settings: [
            ExtraBlock("listGroup", setting: "strokePlace", ["beside", "over", "edge"], isWide: true) { TripGroup() },
            ExtraBlock("listGroup", setting: "separatorStroke", ["auto", "system"], isWide: true) { TripGroup() },
        ]) { _ in TripGroup() },
        "sectionHeader": .wide(settings: [
            ExtraBlock("band: sunken", ExtraItem("over the page's edges", isWide: true) { SectionSample(hasBand: true) }),
        ]) { DSSectionHeader("This week", action: $0.variant("action"), actionContent: "See all") {} },
        "keyValueRow": .wide(extra: [ExtraBlock("long value", longValue(.inline), longValue(.stacked)), ExtraBlock("valueMaxLines", ExtraItem("one line", isWide: true) {
            DSKeyValueRow("Notes", value: "Bring the small tent, two mugs and the map with the pencil marks", layout: .stacked, valueMaxLines: 1, minScale: 0.85)
        })], settings: [
            ExtraBlock("keyValueRow", setting: "inlineOverflow", ["stack", "wrap", "squeeze", "halves"], isWide: true) {
                VStack(spacing: 8) {
                    DSKeyValueRow("Meeting point", value: "The old lighthouse behind the harbour garden")
                    DSKeyValueRow("Where the early boat leaves", value: "https://harbour.example.com/boats/early")
                }
            },
        ]) {
            DSKeyValueRow("Departure", value: "Friday 9:40", layout: $0.variant("layout"))
        },
        "accordion": .wide(ownStates: ["disabled"], extra: [
            ExtraBlock("several open", ExtraItem("multiple", isWide: true) { AccordionSample(group: .multiple, open: 2) }),
        ]) { AccordionSample(group: $0.variant("group"), open: $0.state == "expanded" ? 1 : 0, isFirstDisabled: $0.state == "disabled") },
        "featureItem": .wide(extra: [
            ExtraBlock("tone: success", ExtraItem(isWide: true) { DSFeatureItem(.check, title: "Steadier in the hills", body: "It finds its way back by itself.", tone: .success) }),
        ], settings: [
            ExtraBlock("featureItem", setting: "outlineColor", ["strong", "faint"], isWide: true) {
                DSFeatureItem(.bell, title: "Gentle reminders", body: "A nudge the evening before.").specimenSettings("featureItem", ["iconContainer": "outline"])
            },
            ExtraBlock("featureItem", setting: "lone", ["top", "center"], isWide: true) { DSFeatureItem(.bell, title: "Gentle reminders") },
        ]) {
            DSFeatureItem(.bell, title: "Gentle reminders", body: "A nudge the evening before, and nothing after that.", layout: $0.variant("layout"))
        },
        // The state is that of the second step.
        "stepList": .wide { StepsSample(axis: $0.variant("axis"), second: DSStep.State(rawValue: $0.state) ?? .done) },
    ].merging(orders) { first, _ in first }

    private static let together = ExtraBlock(
        "together",
        ExtraItem("icon and chevron", isWide: true) {
            DSListItem("Reminders", subtitle: "Two set for today", lines: .two, leading: .icon, trailing: .chevron, action: {}, leadingContent: {
                DSIcon(.bell)
            })
        },
        ExtraItem("avatar and badge", isWide: true) {
            DSListItem("Book club", subtitle: "Chapter nine is up", lines: .two, leading: .avatar, trailing: .badge, action: {}) {
                DSAvatar("AB", size: .medium)
            } trailingContent: {
                DSBadge(kind: .count, count: 3)
            }
        },
        ExtraItem("icon and control", isWide: true) { SwitchRow(title: "Quiet hours", glyph: .moon) }
    )

    private static let ownContent = ExtraBlock(
        "own leading and trailing content",
        ExtraItem("meta, a line of its own", isWide: true) {
            DSListItem(
                "Harbour choir", subtitle: "Somebody has asked whether the lamps on the pier can stay lit until the last boat is in.", meta: "40 minutes ago",
                lines: .three, leading: .avatar, action: {}, leadingContent: { DSAvatar("HC", size: .large) }
            )
        },
        ExtraItem("toneOf: whole", isWide: true) {
            DSListItem("Ask a neighbour", subtitle: "Somebody nearby may know", lines: .two, leading: .icon, trailing: .chevron, tone: .link, toneOf: .whole, action: {}) { DSIcon(.user) }
        },
        ExtraItem("leadingSlot: Image, trailing icon button", isWide: true) {
            DSListItem(
                "Harbour at dawn", subtitle: "Twelve photos", lines: .two, leading: .avatar, trailing: .control, controlIsSeparate: true, action: {}
            ) {
                DSImage(.sample(.one), ratio: .square, accessibilityLabel: "Harbour")
            } trailingContent: { MoreButton() }
        },
        ExtraItem("pressable, with a button of its own", isWide: true) {
            DSListItem("Morning walk", trailing: .control, controlIsSeparate: true, action: {}, trailingContent: { MoreButton() })
        },
        ExtraItem("trailingSlot: Tag", isWide: true) {
            DSListItem("Cabin", leading: .icon, trailing: .badge, action: {}) { DSIcon(.home) } trailingContent: {
                DSTag(icon: .check, tone: .success, accessibilityLabel: "Booked")
            }
        },
        ExtraItem("titleIcon, trailing compact Button", isWide: true) {
            DSListItem(
                "Harbour choir", titleIcon: .verified, titleIconLabel: "Checked", subtitle: "Sings on Thursdays", lines: .two,
                leading: .avatar, trailing: .control, controlIsSeparate: true, action: {}
            ) { DSAvatar("HC", size: .large) } trailingContent: { DSButton("Join", emphasis: .secondary, size: .compact) {} }
        },
        ExtraItem("a longer Button, below the text when there is no room", isWide: true) {
            DSListItem(
                "Harbour choir", subtitle: "Sings on Thursdays", lines: .two, leading: .avatar, trailing: .control, controlIsSeparate: true, action: {}
            ) { DSAvatar("HC", size: .large) } trailingContent: { DSButton("Ask for the programme", emphasis: .secondary, size: .compact) {} }
        },
        ExtraItem("titleIcon, a long title", isWide: true) {
            DSListItem(
                "Everything the harbour choir sang between spring and autumn", titleIcon: .star, titleIconLabel: "Favourite",
                trailing: .chevron, action: {}
            )
        },
        ExtraItem("leadingSlot: two Icons", isWide: true) {
            DSListItem("Book the ferry", leading: .avatar, trailing: .value, action: {}) {
                DSIcon(.priority, size: .small, tone: .muted)
                DSIcon(.circle, size: .small)
            } trailingContent: { DSRowValue("2d") }
        }
    )

    private static func longValue(_ layout: DSKeyValueRow.Layout) -> ExtraItem {
        ExtraItem(layout.rawValue, isWide: true) {
            DSKeyValueRow("Notes", value: "Bring the small tent, two mugs and the map with the pencil marks", layout: layout)
        }
    }
}

private struct MoreButton: View {
    var body: some View { DSIconButton(.more, accessibilityLabel: "More", emphasis: .tertiary, size: .compact) {} }
}

private struct SwitchRow: View {
    let title: String
    let glyph: DSGlyph
    @SpecimenValue private var isOn = true

    var body: some View {
        DSListItem(title, leading: .icon, trailing: .control, action: { isOn.toggle() }) { DSIcon(glyph) } trailingContent: {
            DSSwitch(isOn: $isOn, accessibilityLabel: title)
        }
    }
}

private struct ListItemSample: View {
    let props: SpecimenProps
    @SpecimenValue private var isOn = true
    @SpecimenValue private var isChecked = false

    var body: some View {
        let size: DSListItemLeadingSize = props.variant("leadingSize"), toneOf: DSListItemToneOf = props.variant("toneOf")
        // A size shows on a picture, and a tone of the row on more than a title.
        let leading: DSListItemLeading = size != .regular ? .avatar : toneOf != .title ? .icon : props.variant("leading")
        let trailing: DSListItemTrailing = toneOf != .title ? .chevron : props.variant("trailing"), tone: DSListItemTone = props.variant("tone")
        DSListItem(
            "Morning walk", subtitle: "Along the river and back over the old bridge, before the shops open and the paths fill up.",
            lines: props.variant("lines"), leading: leading, trailing: trailing,
            leadingSize: size, tone: toneOf != .title && tone == .default ? .danger : tone, toneOf: toneOf, isSelected: props.state == "selected",
            action: { if leading == .control { isChecked.toggle() } else if trailing == .control { isOn.toggle() } }
        ) {
            switch leading {
            case .none: EmptyView()
            case .icon: DSIcon(.star)
            case .avatar: DSAvatar("AB", size: .medium)
            case .control: DSCheckbox("", isChecked: $isChecked)
            }
        } trailingContent: {
            switch trailing {
            case .none, .chevron: EmptyView()
            case .value: Text("Daily")
            case .control: DSSwitch(isOn: $isOn, accessibilityLabel: "Morning walk")
            case .badge: DSBadge(kind: .count, count: 3)
            }
        }
    }
}

/// Rows with a value, a selection and a switch.
private struct TripGroup: View {
    var body: some View {
        DSListGroup(header: "Weekend trip", footer: "Changes are shared with everyone on the trip.") {
            DSListItem("Tickets", leading: .icon, trailing: .value, action: {}) { DSIcon(.file) } trailingContent: { DSRowValue("2 booked") }
            DSListItem(
                "Places to stay", subtitle: "One cabin saved", lines: .two, leading: .icon, trailing: .chevron,
                isSelected: true, action: {}, leadingContent: { DSIcon(.home) }
            )
            SwitchRow(title: "Alerts", glyph: .bell)
        }
    }
}

private struct AccordionSample: View {
    let group: DSAccordion.Group
    /// How many of the first questions are open at the start.
    let open: Int
    var isFirstDisabled = false

    private static let questions = [
        ("What should I pack?", "A warm layer, a rain jacket and shoes you can walk in all day."),
        ("Can I change the date?", "Yes, up to the evening before. The new date starts from the same station."),
        ("Is breakfast included?", "Bread, fruit and coffee are set out from seven."),
    ]

    var body: some View {
        let questions = Self.questions
        DSAccordion(
            questions.indices.map { DSAccordionItem(questions[$0].0, isDisabled: isFirstDisabled && $0 == 0, content: questions[$0].1) },
            group: group, expandedLabel: "Expanded", collapsedLabel: "Collapsed", initiallyExpanded: Set(questions.prefix(open).map(\.0))
        )
    }
}

/// The first step is done, the second has the state, the rest follow from it.
private struct StepsSample: View {
    let axis: DSStepList.Axis
    let second: DSStep.State

    var body: some View {
        DSStepList([
            DSStep("Choose", body: "Pick a date and a place", state: .done),
            DSStep("Book", body: "Two seats by the window", state: second),
            DSStep("Pack", body: "Tent, mugs and a map", state: second == .done ? .current : .upcoming),
            DSStep("Leave", body: "Platform four at 9:40", state: .upcoming),
        ], axis: axis) { state in
            switch state {
            case .done: "Done"
            case .current: "Current step"
            case .upcoming: "To do"
            case .failed: "Failed"
            }
        }
    }
}
