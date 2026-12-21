import SwiftUI

struct OverflowMenuGalleryView: View {
    @State private var menuExpanded = false
    @State private var anchoredExpanded = false
    @State private var trailingAnchoredExpanded = false
    @State private var entriesEnabled = true
    @State private var selectionRowsEnabled = false
    @State private var showDestructive = false
    @State private var showDivider = false
    @State private var showHeadings = false
    @State private var itemCount = 2

    private var entries: [OpenCodeOverflowMenuEntry] {
        var items: [OpenCodeOverflowMenuEntry] = [
            OpenCodeOverflowMenuEntry(
                title: "Session context",
                icon: selectionRowsEnabled ? .check : .architecture,
                enabled: entriesEnabled,
                heading: showHeadings ? "Inspect" : nil,
                trailing: showHeadings ? .count(3, accessibilityLabel: "3 uncommitted files") : nil,
                accessibilityLabel: selectionRowsEnabled ? "Session context, selected" : nil,
                action: {}
            ),
            OpenCodeOverflowMenuEntry(
                title: "Copy session ID",
                icon: selectionRowsEnabled ? nil : .contentCopy,
                enabled: entriesEnabled,
                dividerAbove: showDivider,
                action: {}
            ),
        ]

        if showHeadings {
            items.insert(
                OpenCodeOverflowMenuEntry(
                    title: "Start a new session",
                    icon: .add,
                    enabled: entriesEnabled,
                    heading: "Session",
                    trailing: .shortcut("/new"),
                    action: {}
                ),
                at: 0
            )
        }

        if itemCount >= 3 {
            items.append(
                OpenCodeOverflowMenuEntry(
                    title: "Settings",
                    icon: .settings,
                    enabled: entriesEnabled,
                    action: {}
                )
            )
        }

        if itemCount >= 4 {
            items.append(
                OpenCodeOverflowMenuEntry(
                    title: "Search",
                    icon: .search,
                    enabled: entriesEnabled,
                    action: {}
                )
            )
        }

        if showDestructive {
            items.append(
                OpenCodeOverflowMenuEntry(
                    title: "Delete",
                    icon: .close,
                    enabled: entriesEnabled,
                    destructive: true,
                    action: {}
                )
            )
        }

        return items
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            VStack(alignment: .leading, spacing: 16) {
                Text("Overflow menu")
                    .font(OpenCodeTypography.button)
                    .foregroundStyle(OpenCodeColors.textStrong)

                ControlGroup(title: "State") {
                    OpenCodeChoiceBadge(
                        label: "Entries enabled",
                        selected: entriesEnabled,
                        action: { entriesEnabled.toggle() }
                    )
                    OpenCodeChoiceBadge(
                        label: "Selection rows",
                        selected: selectionRowsEnabled,
                        action: { selectionRowsEnabled.toggle() }
                    )
                    OpenCodeChoiceBadge(
                        label: "Destructive",
                        selected: showDestructive,
                        action: { showDestructive.toggle() }
                    )
                    OpenCodeChoiceBadge(
                        label: "Divider",
                        selected: showDivider,
                        action: { showDivider.toggle() }
                    )
                    OpenCodeChoiceBadge(
                        label: "Headings & trailing",
                        selected: showHeadings,
                        action: { showHeadings.toggle() }
                    )
                }

                ControlGroup(title: "Entry count") {
                    HStack(spacing: 8) {
                        ForEach([2, 3, 4], id: \.self) { count in
                            OpenCodeChoiceBadge(
                                label: "\(count)",
                                selected: itemCount == count,
                                action: { itemCount = count }
                            )
                        }
                    }
                }

                Text(
                    "Use the overflow icon in the live top bar preview, or the + button for the anchored " +
                        "menu. Switch controls to review enabled, disabled, and aligned selection states."
                )
                .font(OpenCodeTypography.bodySecondary)
                .foregroundStyle(OpenCodeColors.textBase)
            }
            .padding(.horizontal, 16)

            OpenCodeTopBarOverflowHost(
                isPresented: $menuExpanded,
                entries: entries
            ) {
                OpenCodeTopBar(
                    title: "Session",
                    leading: .back(action: {}),
                    actions: [
                        .icon(.moreVert, accessibilityLabel: "More options", action: { menuExpanded = true }),
                    ],
                    showDivider: true
                )
            }

            HStack {
                OpenCodeAnchoredOverflowHost(
                    isPresented: $anchoredExpanded,
                    entries: entries
                ) {
                    OpenCodeButton(
                        variant: .iconCircle(.add, accessibilityLabel: "Add attachment"),
                        contrast: .low,
                        action: { anchoredExpanded = true }
                    )
                }
                Spacer()
                // A More button at the end of a row: the menu hangs below it from the trailing edge.
                OpenCodeAnchoredOverflowHost(
                    isPresented: $trailingAnchoredExpanded,
                    entries: entries,
                    placement: .belowTrailing
                ) {
                    OpenCodeButton(
                        variant: .iconCircle(.moreVert, accessibilityLabel: "More options"),
                        contrast: .text,
                        action: { trailingAnchoredExpanded = true }
                    )
                }
            }
            .padding(.horizontal, 16)
        }
    }
}

private struct ControlGroup<Content: View>: View {
    let title: String
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(title)
                .font(OpenCodeTypography.button)
                .foregroundStyle(OpenCodeColors.textStrong)

            content()
        }
    }
}

#Preview {
    ScrollView {
        OverflowMenuGalleryView()
    }
    .openCodeTheme()
}
