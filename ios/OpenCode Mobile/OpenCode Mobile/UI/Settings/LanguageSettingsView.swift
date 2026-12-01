import SwiftUI

/// Settings → Language (#1162): one choice among "Use device language" and the shipped languages.
/// The rows keep one order in every app language, so a chosen row stays where it was tapped.
/// A search field above the list filters it.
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
            VStack(spacing: 0) {
                searchField
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        // Shown while searching too, so a language picked from the results says when it applies.
                        relaunchNotice
                        if !model.state.searching {
                            deviceSection
                            OpenCodeSectionHeader(title: "language.section.languages")
                        }
                        languageRows
                        if !model.state.searching {
                            note("language.note")
                                .padding(.top, 8)
                        }
                    }
                    .padding(.top, 8)
                    .padding(.bottom, 24)
                }
                .scrollDismissesKeyboard(.interactively)
                .openCodeFocusGroup(.vertical)
                .accessibilityIdentifier("languageSettingsContent")
            }
            .openCodeReadableColumn()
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

    private var searchField: some View {
        OpenCodeTextInput(
            text: Binding(get: { model.query }, set: { model.query = $0 }),
            hint: "language.search.hint",
            kind: .search
        )
        .padding(.horizontal, 16)
        .padding(.top, 12)
        .padding(.bottom, 4)
        .accessibilityIdentifier("languageSearch")
    }

    @ViewBuilder
    private var relaunchNotice: some View {
        if let notice = model.state.relaunchNotice {
            Text(openCode: notice)
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textInteractiveBase)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 16)
                .padding(.bottom, 8)
                .accessibilityIdentifier("languageRelaunchNotice")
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
                action: { model.useDeviceLanguage() },
                trailing: { radio(selected: model.state.followsDevice) }
            )
            .accessibilityAddTraits(model.state.followsDevice ? .isSelected : [])
            .padding(.horizontal, 16)
            .accessibilityIdentifier("languageUseDevice")
        }
    }

    private var languageRows: some View {
        let rows = model.state.visibleRows
        return LazyVStack(spacing: 8) {
            if rows.isEmpty {
                note(noMatch(model.query.trimmingCharacters(in: .whitespacesAndNewlines)))
                    .padding(.horizontal, -16)
                    .padding(.vertical, 8)
                    .accessibilityIdentifier("languageNoMatch")
            }
            ForEach(rows) { row in
                OpenCodeListItem(
                    title: .verbatim(row.title),
                    subtitle: .verbatim(row.subtitle),
                    style: .card,
                    action: { model.select(row.id) },
                    trailing: { radio(selected: row.selected) }
                )
                .accessibilityAddTraits(row.selected ? .isSelected : [])
                .accessibilityIdentifier("language:\(row.id)")
            }
        }
        .padding(.horizontal, 16)
    }

    private func radio(selected: Bool) -> some View {
        OpenCodeIconImage(icon: selected ? .radioButtonChecked : .radioButtonUnchecked, size: 20)
            .foregroundStyle(selected ? OpenCodeColors.interactive : OpenCodeColors.iconBase)
            .accessibilityHidden(true)
    }

    private func noMatch(_ query: String) -> OpenCodeText {
        OpenCodeText(LocalizedStringResource(
            "language.search.no_match",
            defaultValue: "No languages match “\(query)”",
            comment: "Shown instead of the list of languages when none matches the search. The argument is the typed search text."
        ))
    }

    private func note(_ text: OpenCodeText) -> some View {
        Text(openCode: text)
            .font(OpenCodeTypography.caption)
            .foregroundStyle(OpenCodeColors.textWeak)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
    }
}
