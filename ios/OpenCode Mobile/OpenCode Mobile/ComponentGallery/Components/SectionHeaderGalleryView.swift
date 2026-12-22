import SwiftUI

struct SectionHeaderGalleryView: View {
    @State private var clearCount = 0
    @State private var windowIndex = 2
    private let windows = [4, 12, 24, 72]

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            galleryHeading("Label", detail: "Uppercase group label above rows.")
            VStack(spacing: 0) {
                OpenCodeSectionHeader(title: "Server")
                OpenCodeListItem(title: "Servers", subtitle: "Manage connection profiles")
                OpenCodeListItem(title: "Reconnect on launch", subtitle: "Restore the last live session")
            }

            galleryHeading("Plain with count", detail: "Free text kept as written, with a quiet item count.")
            VStack(spacing: 0) {
                OpenCodeSectionHeader(
                    title: "Sources/App/Features/SessionChat",
                    variant: .plain,
                    trailing: .count(3)
                )
                OpenCodeListGroup(["SessionChatView.swift", "SessionChatViewModel.swift", "Timeline.swift"], id: \.self) { path in
                    OpenCodeListItem(title: .verbatim(path))
                }
                .padding(.horizontal, 16)
            }

            galleryHeading("Label with detail", detail: "A quiet detail, such as how much of the group below is on.")
            VStack(spacing: 0) {
                OpenCodeSectionHeader(title: "Globex", trailing: .detail("3 of 5"))
                OpenCodeListGroup(["Globex Large 2", "Globex Medium 2", "Globex Small 2"], id: \.self) { model in
                    OpenCodeListItem(title: .verbatim(model))
                }
                .padding(.horizontal, 16)
            }

            galleryHeading("Plain with action", detail: "Compact text action scoped to the group below.")
            VStack(spacing: 0) {
                OpenCodeSectionHeader(
                    title: "\(max(3 - clearCount, 0)) waiting",
                    variant: .plain,
                    trailing: .action("Clear all", { clearCount += 1 })
                )
                OpenCodeListItem(title: "Add unit tests for the parser")
                OpenCodeListItem(title: "Update the README")
            }

            galleryHeading("Label with value", detail: "A tinted value after the title; the title opens its setting (Recent window).")
            VStack(spacing: 0) {
                OpenCodeSectionHeader(
                    title: "Recent",
                    value: OpenCodeSectionHeaderValue(
                        text: RecentWindowLabel.short(windows[windowIndex]),
                        accessibilityLabel: .verbatim("Recent, Recent window: \(windows[windowIndex]) hours"),
                        action: { windowIndex = (windowIndex + 1) % windows.count }
                    ),
                    trailing: .action("All sessions", {})
                )
                OpenCodeListItem(title: "Refactor navigation", subtitle: "opencode-mobile")
            }

            galleryHeading("Flush", detail: "No horizontal inset when the container already positions it.")
            VStack(alignment: .leading, spacing: 0) {
                OpenCodeSectionHeader(title: "Context breakdown", inset: .flush)
                RoundedRectangle(cornerRadius: 4)
                    .fill(OpenCodeColors.borderWeakBase)
                    .frame(height: 8)
            }
            .padding(.horizontal, 16)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func galleryHeading(_ title: String, detail: String) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(title)
                .font(OpenCodeTypography.heading)
                .foregroundStyle(OpenCodeColors.textStrong)
            Text(detail)
                .font(OpenCodeTypography.bodySecondary)
                .foregroundStyle(OpenCodeColors.textBase)
        }
    }
}

#Preview {
    SectionHeaderGalleryView()
        .padding(.vertical)
        .openCodeTheme()
}
