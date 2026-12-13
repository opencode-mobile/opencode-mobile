import SwiftUI

struct ButtonGroupGalleryView: View {
    private static let stateRows: [(name: String, state: OpenCodeButtonGroupItem.State, title: String)] = [
        ("Normal", .normal, "Edit"),
        ("Active", .active, "Done"),
        ("Disabled", .disabled, "Edit"),
    ]

    @State private var editing = false
    @State private var enabled = true
    @State private var lastAction = "None"

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            VStack(alignment: .leading, spacing: 8) {
                Text("Button group")
                    .font(OpenCodeTypography.heading)
                    .foregroundStyle(OpenCodeColors.textStrong)
                Text("Related actions in one capsule, such as a sheet header's Edit and Close. Each segment is its own button. Active marks the mode it toggles as on.")
                    .font(OpenCodeTypography.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textBase)
            }

            HStack(spacing: 8) {
                OpenCodeChoiceBadge(label: "Enabled", selected: enabled, action: { enabled.toggle() })
                OpenCodeChoiceBadge(label: "Editing", selected: editing, action: { editing.toggle() })
            }

            // As in a sheet header: title, then the group.
            HStack(spacing: 12) {
                Text("Filter by project")
                    .font(OpenCodeTypography.heading)
                    .foregroundStyle(OpenCodeColors.textStrong)
                    .frame(maxWidth: .infinity, alignment: .leading)
                OpenCodeButtonGroup(items: [
                    OpenCodeButtonGroupItem(
                        id: "edit",
                        variant: .text(editing ? "Done" : "Edit"),
                        state: !enabled && !editing ? .disabled : editing ? .active : .normal,
                        action: {
                            editing.toggle()
                            lastAction = editing ? "Edit" : "Done"
                        }
                    ),
                    OpenCodeButtonGroupItem(
                        id: "close",
                        variant: .icon(.close),
                        accessibilityLabel: "Close",
                        action: { lastAction = "Close" }
                    ),
                ])
            }

            Text("Last action: \(lastAction)")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textBase)

            Text("States")
                .font(OpenCodeTypography.heading)
                .foregroundStyle(OpenCodeColors.textStrong)
            VStack(alignment: .leading, spacing: 8) {
                ForEach(Self.stateRows, id: \.name) { name, state, title in
                    HStack(spacing: 12) {
                        Text(verbatim: name)
                            .font(OpenCodeTypography.caption)
                            .foregroundStyle(OpenCodeColors.textBase)
                            .frame(width: 72, alignment: .leading)
                        OpenCodeButtonGroup(items: [
                            OpenCodeButtonGroupItem(id: "text", variant: .text(.verbatim(title)), state: state, action: {}),
                            OpenCodeButtonGroupItem(id: "close", variant: .icon(.close), accessibilityLabel: "Close", action: {}),
                        ])
                    }
                }
                HStack(spacing: 12) {
                    Text(verbatim: "Icons")
                        .font(OpenCodeTypography.caption)
                        .foregroundStyle(OpenCodeColors.textBase)
                        .frame(width: 72, alignment: .leading)
                    OpenCodeButtonGroup(items: [
                        OpenCodeButtonGroupItem(id: "prev", variant: .icon(.chevronLeft), accessibilityLabel: "Previous", action: {}),
                        OpenCodeButtonGroupItem(id: "next", variant: .icon(.chevronRight), accessibilityLabel: "Next", action: {}),
                    ])
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

#Preview {
    ButtonGroupGalleryView()
        .padding()
        .openCodeTheme()
}
