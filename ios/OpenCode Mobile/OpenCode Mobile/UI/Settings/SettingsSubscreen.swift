import SwiftUI

/// The frame of a Settings sub-screen made of card rows: a top bar with Back (or the split
/// pane's sidebar control) and a scrolling column. Privacy & security, Storage and About use it
/// (#1250).
struct SettingsSubscreen<Rows: View>: View {
    let title: OpenCodeText
    let detailControl: OpenCodeSplitPaneDetailControl?
    let contentIdentifier: String
    @ViewBuilder let rows: () -> Rows
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 0) {
            OpenCodeTopBar(
                title: title,
                leading: OpenCodeSplitPane.detailLeading(detailControl, back: { dismiss() }),
                showDivider: true
            )
            ScrollView {
                VStack(spacing: 8) {
                    rows()
                }
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
            .openCodeFocusGroup(.vertical)
            .openCodeReadableColumn()
            .accessibilityIdentifier(contentIdentifier)
        }
        .navigationBarBackButtonHidden(true)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(OpenCodeColors.backgroundBase)
    }
}
