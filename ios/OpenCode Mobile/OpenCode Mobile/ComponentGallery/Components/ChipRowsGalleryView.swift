import SwiftUI

struct ChipRowsGalleryView: View {
    @State private var selected = "all"
    @State private var many = true

    private static let projects = [
        "opencode-mobile", "api-client", "playground", "docs-site", "design-tokens",
        "cli", "website", "billing", "auth-service",
    ]

    private var ids: [String] {
        ["all"] + Array(Self.projects.prefix(many ? Self.projects.count : 3))
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("Chip rows")
                .font(OpenCodeTypography.heading)
                .foregroundStyle(OpenCodeColors.textStrong)
            Text("Choice chips in two rows of about equal width, in order, scrolling sideways together. The selected chip scrolls into view.")
                .font(OpenCodeTypography.bodySecondary)
                .foregroundStyle(OpenCodeColors.textBase)

            HStack(spacing: 8) {
                OpenCodeChoiceBadge(label: "4 chips", selected: !many) { many = false }
                OpenCodeChoiceBadge(label: "10 chips", selected: many) { many = true }
            }

            OpenCodeChipRows(selectedID: selected) {
                ForEach(ids, id: \.self) { id in
                    OpenCodeMenuChip(
                        variant: .choice,
                        title: .verbatim(id == "all" ? "All" : id),
                        leading: id == "all" ? .icon(.widgets) : .letter(BadgeGlyph(id.first ?? "?"), LetterAccent.allCases[(ids.firstIndex(of: id) ?? 0) % LetterAccent.allCases.count]),
                        selected: id == selected,
                        action: { selected = id }
                    )
                    .id(id)
                }
            }
            .padding(.horizontal, -16)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .onChange(of: many) { _, _ in
            if !ids.contains(selected) { selected = "all" }
        }
    }
}

#Preview {
    ChipRowsGalleryView()
        .padding()
        .openCodeTheme()
}
