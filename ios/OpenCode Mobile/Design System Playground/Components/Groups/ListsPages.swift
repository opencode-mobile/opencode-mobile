import DesignSystemKit
import SwiftUI

/// Pages of the `lists` group, by catalogue id.
enum ListsPages {
    static let pages: [String: SpecimenPage] = [
        "listItem": SpecimenPage { ListItemSpecimens() },
        "listGroup": SpecimenPage { ListGroupSpecimens() },
        "sectionHeader": SpecimenPage { SectionHeaderSpecimens() },
        "keyValueRow": SpecimenPage { KeyValueRowSpecimens() },
        "accordion": SpecimenPage { AccordionSpecimens() },
        "featureItem": SpecimenPage { FeatureItemSpecimens() },
        "stepList": SpecimenPage { StepListSpecimens() },
    ]

    /// This group's part of the Compare overview.
    static let overview: SpecimenPage? = SpecimenPage { ListsOverview() }
}

private struct ListsOverview: View {
    var body: some View {
        DSSectionHeader("This week", action: .link, actionContent: "See all") {}
        TripGroup()
        SampleAccordion(Samples.questions, initiallyExpanded: [Samples.questions[0].id])
        DSStepList(Samples.steps(second: .current), axis: .horizontal, stateLabel: Samples.stateLabel)
    }
}

@MainActor
private enum Samples {
    static let subtitle = "Along the river and back over the old bridge, before the shops open and the paths fill up."

    static let questions = [
        DSAccordionItem("What should I pack?", content: "A warm layer, a rain jacket and shoes you can walk in all day."),
        DSAccordionItem("Can I change the date?", content: "Yes, up to the evening before. The new date starts from the same station."),
        DSAccordionItem("Is breakfast included?", content: "Bread, fruit and coffee are set out from seven."),
    ]

    static func stateLabel(_ state: DSStep.State) -> String {
        switch state {
        case .done: "Done"
        case .current: "Current step"
        case .upcoming: "To do"
        case .failed: "Failed"
        }
    }

    /// The first step is done, the second has the state, the rest follow from it.
    static func steps(second state: DSStep.State) -> [DSStep] {
        [
            DSStep("Choose", body: "Pick a date and a place", state: .done),
            DSStep("Book", body: "Two seats by the window", state: state),
            DSStep("Pack", body: "Tent, mugs and a map", state: state == .done ? .current : .upcoming),
            DSStep("Leave", body: "Platform four at 9:40", state: .upcoming),
        ]
    }
}

/// An Accordion with the words VoiceOver reads for its states.
private struct SampleAccordion: View {
    let items: [DSAccordionItem]
    let group: DSAccordion.Group
    let initiallyExpanded: Set<String>

    init(_ items: [DSAccordionItem], group: DSAccordion.Group = .single, initiallyExpanded: Set<String> = []) {
        self.items = items
        self.group = group
        self.initiallyExpanded = initiallyExpanded
    }

    var body: some View {
        DSAccordion(items, group: group, expandedLabel: "Expanded", collapsedLabel: "Collapsed", initiallyExpanded: initiallyExpanded)
    }
}

/// Shows every word of one setting, whatever the current style picks.
private struct SettingSpecimens<Content: View>: View {
    let component: String
    let setting: String
    /// The steps to show of a setting that takes any step of a scale.
    var steps: [String] = []
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let words = theme.component(component).settings.first { $0.key == setting }?.setting.options ?? steps
        SpecimenSection("Every \(setting) a style can pick") {
            ForEach(words, id: \.self) { word in
                Specimen(word) { content.environment(\.dsTheme, theme.overriding(component, [setting: word])) }
            }
        }
    }
}

private struct ListItemSpecimens: View {
    @State private var isOn = true
    @State private var isChecked = false

    var body: some View {
        SpecimenSection("Lines") {
            ForEach(DSListItemLines.allCases, id: \.self) { lines in
                Specimen(lines.rawValue) { DSListItem("Morning walk", subtitle: Samples.subtitle, lines: lines, action: {}) }
            }
        }
        SpecimenSection("Leading") {
            ForEach(DSListItemLeading.allCases, id: \.self) { leading in
                Specimen(leading.rawValue) {
                    DSListItem("Morning walk", leading: leading, action: { if leading == .control { isChecked.toggle() } }) {
                        switch leading {
                        case .none: EmptyView()
                        case .icon: DSIcon(.star)
                        case .avatar: DSAvatar("AB", size: .medium)
                        case .control: DSCheckbox("", isChecked: $isChecked)
                        }
                    }
                }
            }
        }
        SpecimenSection("Trailing") {
            ForEach(DSListItemTrailing.allCases, id: \.self) { trailing in
                Specimen(trailing.rawValue) {
                    DSListItem("Morning walk", trailing: trailing, action: { if trailing == .control { isOn.toggle() } }, trailingContent: {
                        switch trailing {
                        case .none, .chevron: EmptyView()
                        case .value: Text("Daily")
                        case .control: DSSwitch(isOn: $isOn, accessibilityLabel: "Morning walk")
                        case .badge: DSBadge(kind: .count, count: 3)
                        }
                    })
                }
            }
        }
        SpecimenSection("Own leading and trailing content") {
            Specimen("Image, trailing icon button") {
                DSListItem(
                    "Harbour at dawn", subtitle: "Twelve photos", lines: .two, leading: .avatar, trailing: .control,
                    controlIsSeparate: true, action: {}
                ) {
                    SamplePicture.square("Harbour")
                } trailingContent: {
                    DSIconButton(.more, accessibilityLabel: "More", emphasis: .tertiary, size: .compact) {}
                }
            }
            Specimen("trailing Tag") {
                DSListItem("Cabin", leading: .icon, trailing: .badge, action: {}, leadingContent: { DSIcon(.home) }, trailingContent: {
                    DSTag(icon: .check, tone: .success, accessibilityLabel: "Booked")
                })
            }
        }
        SpecimenSection("States") {
            Specimen("enabled") { reminders() }
            Specimen("pressed") { reminders().dsPreviewState(.pressed) }
            Specimen("selected") { reminders(isSelected: true) }
            Specimen("focused") { reminders().dsPreviewState(.focused) }
            Specimen("disabled") { reminders().disabled(true) }
        }
        SettingSpecimens(component: "listItem", setting: "selected") { reminders(isSelected: true) }
        SettingSpecimens(component: "listItem", setting: "selectedRadius", steps: ["none", "md", "full"]) { reminders(isSelected: true) }
        SettingSpecimens(component: "listItem", setting: "iconContainer") {
            reminders()
            reminders(isSelected: true)
        }
        SettingSpecimens(component: "listItem", setting: "padX", steps: ["none", "lg"]) {
            reminders(isSelected: true)
            reminders().dsPreviewState(.pressed)
            DSListGroup { reminders(isSelected: true) }
        }
    }

    private func reminders(isSelected: Bool = false) -> some View {
        DSListItem(
            "Reminders", subtitle: "Two set for today", lines: .two, leading: .icon, trailing: .chevron,
            isSelected: isSelected, action: {}, leadingContent: { DSIcon(.bell) }
        )
    }
}

/// Rows with a value, a selection and a switch.
private struct TripGroup: View {
    @State private var hasAlerts = true

    var body: some View {
        DSListGroup(header: "Weekend trip", footer: "Changes are shared with everyone on the trip.") {
            DSListItem("Tickets", leading: .icon, trailing: .value, action: {}) { DSIcon(.file) } trailingContent: { Text("2 booked") }
            DSListItem(
                "Places to stay", subtitle: "One cabin saved", lines: .two, leading: .icon, trailing: .chevron,
                isSelected: true, action: {}, leadingContent: { DSIcon(.home) }
            )
            DSListItem("Alerts", leading: .icon, trailing: .control, action: { hasAlerts.toggle() }) {
                DSIcon(.bell)
            } trailingContent: {
                DSSwitch(isOn: $hasAlerts, accessibilityLabel: "Alerts")
            }
        }
    }
}

private struct ListGroupSpecimens: View {
    var body: some View {
        SpecimenSection("States") {
            Specimen("enabled") { TripGroup() }
        }
        SpecimenSection("Rows of values") {
            Specimen("Key Value Row") {
                DSListGroup(header: "Booking") {
                    DSKeyValueRow("Leaves", value: "Friday 9:40")
                    DSKeyValueRow("Seats", value: "21 and 22")
                    DSKeyValueRow("Price", value: "48.00")
                }
            }
        }
        SettingSpecimens(component: "listGroup", setting: "container") { pair }
        SettingSpecimens(component: "listGroup", setting: "separator") { pair }
    }

    private var pair: some View {
        DSListGroup {
            DSListItem("Tickets", action: {})
            DSListItem("Places to stay", isSelected: true, action: {})
        }
    }
}

private struct SectionHeaderSpecimens: View {
    var body: some View {
        SpecimenSection("Action") {
            Specimen("none") { DSSectionHeader("This week") }
            Specimen("link") { header }
        }
        SettingSpecimens(component: "sectionHeader", setting: "rule") { header }
        SettingSpecimens(component: "sectionHeader", setting: "color") { header }
    }

    private var header: some View {
        DSSectionHeader("This week", action: .link, actionContent: "See all") {}
    }
}

private struct KeyValueRowSpecimens: View {
    var body: some View {
        SpecimenSection("Layout") {
            ForEach(DSKeyValueRow.Layout.allCases, id: \.self) { layout in
                Specimen(layout.rawValue) { DSKeyValueRow("Departure", value: "Friday 9:40", layout: layout) }
            }
        }
        SpecimenSection("Long value") {
            ForEach(DSKeyValueRow.Layout.allCases, id: \.self) { layout in
                Specimen(layout.rawValue) {
                    DSKeyValueRow("Notes", value: "Bring the small tent, two mugs and the map with the pencil marks", layout: layout)
                }
            }
        }
    }
}

private struct AccordionSpecimens: View {
    var body: some View {
        let first = Samples.questions[0]
        SpecimenSection("Group") {
            Specimen("single") { SampleAccordion(Samples.questions, initiallyExpanded: [first.id]) }
            Specimen("multiple") {
                SampleAccordion(Samples.questions, group: .multiple, initiallyExpanded: Set(Samples.questions.prefix(2).map(\.id)))
            }
        }
        SpecimenSection("States") {
            Specimen("collapsed") { SampleAccordion([first]) }
            Specimen("expanded") { SampleAccordion([first], initiallyExpanded: [first.id]) }
            Specimen("pressed") { SampleAccordion([first]).dsPreviewState(.pressed) }
            Specimen("focused") { SampleAccordion([first]).dsPreviewState(.focused) }
            Specimen("disabled") { SampleAccordion([DSAccordionItem("Can I bring a dog?", isDisabled: true, content: "Not yet.")]) }
        }
        SettingSpecimens(component: "accordion", setting: "container") { SampleAccordion([first], initiallyExpanded: [first.id]) }
        SettingSpecimens(component: "accordion", setting: "indicator") { SampleAccordion([first]) }
    }
}

private struct FeatureItemSpecimens: View {
    var body: some View {
        SpecimenSection("Layout") {
            ForEach(DSFeatureItem.Layout.allCases, id: \.self) { layout in
                Specimen(layout.rawValue) { reminders(layout) }
            }
        }
        SettingSpecimens(component: "featureItem", setting: "iconContainer") { reminders(.row) }
    }

    private func reminders(_ layout: DSFeatureItem.Layout) -> DSFeatureItem {
        DSFeatureItem(.bell, title: "Gentle reminders", body: "A nudge the evening before, and nothing after that.", layout: layout)
    }
}

private struct StepListSpecimens: View {
    var body: some View {
        SpecimenSection("Axis") {
            ForEach(DSStepList.Axis.allCases, id: \.self) { axis in
                Specimen(axis.rawValue) { DSStepList(Samples.steps(second: .current), axis: axis, stateLabel: Samples.stateLabel) }
            }
        }
        SpecimenSection("State of the second step") {
            ForEach(DSStep.State.allCases, id: \.self) { state in
                Specimen(state.rawValue) { DSStepList(Samples.steps(second: state), axis: .horizontal, stateLabel: Samples.stateLabel) }
            }
        }
        SettingSpecimens(component: "stepList", setting: "marker") { DSStepList(Samples.steps(second: .failed), stateLabel: Samples.stateLabel) }
        SettingSpecimens(component: "stepList", setting: "connector") { DSStepList(Samples.steps(second: .current), axis: .horizontal, stateLabel: Samples.stateLabel) }
    }
}
