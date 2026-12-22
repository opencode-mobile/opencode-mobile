import SwiftUI

struct SegmentedControlGalleryView: View {
    @State private var mode: AppearanceMode
    @State private var showingDone = false
    @State private var unseen = true

    init(mode: AppearanceMode = .system) {
        _mode = State(initialValue: mode)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            OpenCodeSegmentedControl(
                options: AppearanceMode.allCases.map { OpenCodeSegmentedControlOption(id: $0, title: $0.title) },
                selection: mode,
                onSelect: { mode = $0 }
            )
            Text(openCode: mode.note)
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
            OpenCodeSegmentedControl(
                options: [
                    OpenCodeSegmentedControlOption(id: false, title: "Running", count: 2),
                    OpenCodeSegmentedControlOption(id: true, title: "Done", count: 12, unseen: unseen),
                ],
                selection: showingDone,
                onSelect: {
                    showingDone = $0
                    unseen = false
                }
            )
            Text("Disabled")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
            OpenCodeSegmentedControl(
                options: AppearanceMode.allCases.map { OpenCodeSegmentedControlOption(id: $0, title: $0.title) },
                selection: mode,
                isEnabled: false,
                onSelect: { _ in }
            )
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

#Preview {
    SegmentedControlGalleryView()
        .padding()
        .openCodeTheme()
}
