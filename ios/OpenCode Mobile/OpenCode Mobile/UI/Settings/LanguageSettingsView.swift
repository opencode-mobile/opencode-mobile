import SwiftUI

/// Settings → Language (#1162): follow the device or pick one of the shipped languages.
struct LanguageSettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var model = LanguageSettingsViewModel()

    /// Set when shown as the trailing root of the tablet Settings split view.
    var detailControl: OpenCodeSplitPaneDetailControl? = nil

    var body: some View {
        VStack(spacing: 0) {
            OpenCodeTopBar(
                title: "language.title",
                leading: OpenCodeSplitPane.detailLeading(detailControl, back: { dismiss() }),
                showDivider: true
            )
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    deviceSection
                    OpenCodeSectionHeader(title: "language.section.languages")
                    languageRows
                    note("language.note")
                        .padding(.top, 8)
                }
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
            .openCodeFocusGroup(.vertical)
            .openCodeReadableColumn()
            .accessibilityIdentifier("languageSettingsContent")
        }
        .navigationBarBackButtonHidden(true)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(OpenCodeColors.backgroundBase)
        .task {
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.settingsLanguage,
                presentation: detailControl == nil
                    ? ProductAnalytics.Presentation.route
                    : ProductAnalytics.Presentation.embedded
            )
        }
    }

    private var deviceSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            OpenCodeListItem(
                title: "language.use_device.title",
                subtitle: model.state.deviceSubtitle,
                style: .card,
                textFlow: .wrapped,
                startDecorator: .icon(.smartphone, accessibilityLabel: "language.use_device.title"),
                accessory: .toggle(
                    isOn: Binding(
                        get: { model.state.followsDevice },
                        set: { model.setFollowsDevice($0) }
                    ),
                    accessibilityLabel: "language.use_device.title"
                )
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("languageUseDevice")

            if let notice = model.state.relaunchNotice {
                Text(openCode: notice)
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textInteractiveBase)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 16)
                    .accessibilityIdentifier("languageRelaunchNotice")
            }
        }
    }

    private var languageRows: some View {
        LazyVStack(spacing: 8) {
            ForEach(model.state.rows) { row in
                OpenCodeListItem(
                    title: .verbatim(row.title),
                    subtitle: .verbatim(row.subtitle),
                    enabled: !model.state.followsDevice,
                    style: .card,
                    action: { model.select(row.id) },
                    trailing: {
                        OpenCodeIconImage(
                            icon: row.selected ? .radioButtonChecked : .radioButtonUnchecked,
                            size: 20
                        )
                        .foregroundStyle(row.selected ? OpenCodeColors.interactive : OpenCodeColors.iconBase)
                        .accessibilityHidden(true)
                    }
                )
                .accessibilityAddTraits(row.selected ? .isSelected : [])
                .accessibilityIdentifier("language:\(row.id)")
            }
        }
        .padding(.horizontal, 16)
    }

    private func note(_ text: OpenCodeText) -> some View {
        Text(openCode: text)
            .font(OpenCodeTypography.caption)
            .foregroundStyle(OpenCodeColors.textWeak)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
    }
}
