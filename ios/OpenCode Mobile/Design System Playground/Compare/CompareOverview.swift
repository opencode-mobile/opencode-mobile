import DesignSystemKit
import SwiftUI

/// The ten parts every playground's Compare starts with, in the order of `shared/design-system/playground.md`.
struct CompareOverview: View {
    @SpecimenValue private var email = "robin@example.com"
    @SpecimenValue private var search = ""
    @SpecimenValue private var isOn = true
    @SpecimenValue private var isChecked = true
    @SpecimenValue private var radio: String? = "Radio"
    @SpecimenValue private var filter: String? = "All"
    @SpecimenValue private var range = "Week"
    @SpecimenValue private var isNotified = true
    @Environment(\.dsTheme) private var theme

    var body: some View {
        HStack(spacing: theme.space.sm) {
            DSButton("Continue") {}
            DSButton("Cancel", emphasis: .secondary) {}
        }
        .pagePart("buttons")
        DSFormField("Email") { DSTextInput(text: $email, kind: .email) }.pagePart("input")
        DSSearchField(text: $search, placeholder: "Search routes", clearLabel: "Clear").pagePart("search")
        HStack(spacing: theme.space.lg) {
            DSSwitch(isOn: $isOn, accessibilityLabel: "Switch")
            DSCheckbox("", isChecked: $isChecked).accessibilityLabel("Checkbox")
                // Without a label it keeps room for a finger, which would widen the gap.
                .frame(width: theme.size.iconLg, alignment: .leading)
            DSRadioGroup([DSInputOption("Radio", label: "")], selection: $radio, accessibilityLabel: "Radio").fixedSize()
        }
        .pagePart("controls")
        DSChips(options("All", "Nearby", "Saved"), selection: $filter, layout: .wrap, accessibilityLabel: "Filters").pagePart("chips")
        DSSegmentedControl(options("Day", "Week", "Month"), selection: $range, width: .fill, accessibilityLabel: "Range").pagePart("segments")
        DSListGroup {
            DSListItem("Harbour and back", subtitle: "4.2 km · 52 min", lines: .two, trailing: .chevron, action: {})
            DSListItem("Notifications", trailing: .control, action: { isNotified.toggle() }, trailingContent: {
                DSSwitch(isOn: $isNotified, accessibilityLabel: "Notifications")
            })
        }
        .pagePart("list")
        DSCard("Morning loop", body: "A flat walk along the river.", actions: { DSButton("Start", size: .compact) {} }).pagePart("card")
        HStack(spacing: theme.space.xs) {
            DSTag("Draft")
            DSTag("Done", tone: .success)
            DSTag("Late", tone: .danger)
        }
        .pagePart("tags")
        DSSnackbar("Route saved", action: .button, actionLabel: "Undo").pagePart("message")
    }

    private func options(_ labels: String...) -> [DSInputOption<String>] { labels.map { DSInputOption($0, label: $0) } }
}
