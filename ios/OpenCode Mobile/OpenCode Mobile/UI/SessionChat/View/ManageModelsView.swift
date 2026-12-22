import SwiftUI

/// Manage models (#1278): a switch per model in one grouped card per provider, with Show all,
/// Hide all and Reset to default in each provider's menu. Lists every model, hidden ones too.
/// Opened from the model sheet; the choices stay on this device for the current server.
struct ManageModelsView: View {
    /// Read in `body`, so the screen follows the catalog and the observed preferences store.
    let options: () -> [ModelSelectionOption]
    let preferences: () -> ModelPreferences
    let onSetVisible: (ModelSelectionOption, Bool) -> Void
    let onProviderAction: (String, ProviderVisibilityAction) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var filter = ""
    /// The provider whose bulk-action menu is open.
    @State private var menuProviderID: String?

    private var providers: [ManagedModelProvider] {
        ManagedModels.providers(options: options(), preferences: preferences(), filter: filter)
    }

    var body: some View {
        VStack(spacing: 0) {
            OpenCodeTopBar(
                title: "session_chat.model_picker.manage",
                leading: .back(action: { dismiss() }),
                showDivider: true
            )
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    OpenCodeTextInput(text: $filter, hint: "session_chat_sheet.picker.filter_models_hint", kind: .filter)
                        .padding(.horizontal, Self.contentInset)
                    if providers.isEmpty {
                        Text("session_chat_sheet.picker.no_models_match")
                            .font(OpenCodeTypography.bodySecondary)
                            .foregroundStyle(OpenCodeColors.textWeak)
                            .frame(maxWidth: .infinity)
                            .padding(.top, 24)
                    } else {
                        ForEach(providers) { provider in
                            section(provider)
                        }
                        Text("session_chat.manage_models.intro")
                            .font(OpenCodeTypography.caption)
                            .foregroundStyle(OpenCodeColors.textWeak)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(.horizontal, Self.contentInset)
                            .padding(.top, 16)
                    }
                }
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
            .openCodeFocusGroup(.vertical)
            .openCodeReadableColumn()
            .accessibilityIdentifier("manageModelsContent")
        }
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(OpenCodeColors.backgroundBase)
        .onAppear {
            DiagnosticLog.info(.chat, "model.visibility screen open providers=\(providers.count)")
        }
    }

    /// A filtered list shows part of each provider, so the count and bulk actions step aside.
    private var showsSummary: Bool {
        filter.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    /// One grouped card per provider. Its header carries how many models are shown and the
    /// menu with Show all, Hide all and Reset to default.
    @ViewBuilder
    private func section(_ provider: ManagedModelProvider) -> some View {
        HStack(alignment: .bottom, spacing: 4) {
            OpenCodeSectionHeader(
                title: .verbatim(provider.label),
                trailing: showsSummary ? .detail(Self.shownCount(provider)) : nil,
                inset: .flush
            )
            if showsSummary {
                OpenCodeAnchoredOverflowHost(
                    isPresented: menuBinding(provider.id),
                    entries: menuEntries(provider),
                    placement: .belowTrailing
                ) {
                    OpenCodeButton(
                        variant: .iconCircle(.moreVert, accessibilityLabel: "component.overflow_menu.more_options"),
                        contrast: .text,
                        action: { menuProviderID = provider.id }
                    )
                    .accessibilityIdentifier("manageModelsMenu:\(provider.id)")
                }
                // The header's line of text is shorter than the button: the button hangs past
                // it evenly, so its glyph sits on the line.
                .frame(height: Self.headerLineHeight)
            }
        }
        .padding(.horizontal, Self.contentInset)
        .padding(.bottom, 4)
        OpenCodeListGroup(provider.models, id: \.id) { model in
            OpenCodeListItem(
                title: .verbatim(model.option.modelLabel),
                subtitle: Self.visibilitySource(model),
                titleTag: Self.titleTag(model.option),
                // Long model names stay whole on narrow phones.
                textFlow: .wrapped,
                accessory: .toggle(
                    isOn: Binding(
                        get: { model.isVisible },
                        set: { onSetVisible(model.option, $0) }
                    ),
                    accessibilityLabel: .verbatim(model.option.modelLabel)
                )
            )
            .accessibilityIdentifier("manageModel:\(model.id)")
        }
        .padding(.horizontal, Self.contentInset)
    }

    private func menuBinding(_ providerID: String) -> Binding<Bool> {
        Binding(
            get: { menuProviderID == providerID },
            set: { open in menuProviderID = open ? providerID : nil }
        )
    }

    private func menuEntries(_ provider: ManagedModelProvider) -> [OpenCodeOverflowMenuEntry] {
        [
            OpenCodeOverflowMenuEntry(
                id: "show-all",
                title: "session_chat.manage_models.show_all",
                icon: nil,
                enabled: provider.allows(.showAll),
                accessibilityIdentifier: "manageModelsShowAll:\(provider.id)",
                action: { onProviderAction(provider.id, .showAll) }
            ),
            OpenCodeOverflowMenuEntry(
                id: "hide-all",
                title: "session_chat.manage_models.hide_all",
                icon: nil,
                enabled: provider.allows(.hideAll),
                accessibilityIdentifier: "manageModelsHideAll:\(provider.id)",
                action: { onProviderAction(provider.id, .hideAll) }
            ),
            OpenCodeOverflowMenuEntry(
                id: "reset",
                title: "session_chat.manage_models.reset",
                icon: nil,
                enabled: provider.allows(.reset),
                accessibilityIdentifier: "manageModelsReset:\(provider.id)",
                action: { onProviderAction(provider.id, .reset) }
            ),
        ]
    }

    private static let contentInset: CGFloat = 16
    /// The section header's text line with its bottom padding, which the menu button centers on.
    private static let headerLineHeight: CGFloat = 24

    /// "5 of 7": how many of the provider's models are shown.
    static func shownCount(_ provider: ManagedModelProvider) -> OpenCodeText {
        let shown = provider.shownCount
        let total = provider.models.count
        return OpenCodeText(LocalizedStringResource(
            "session_chat.manage_models.shown_count",
            defaultValue: "\(shown) of \(total)"
        ))
    }

    /// The model's Free and Latest badges as one tag after its name.
    static func titleTag(_ option: ModelSelectionOption) -> OpenCodeText? {
        let tags = ModelBadgeText.tags(option).map(\.title.resolved)
        return tags.isEmpty ? nil : .localized(tags.joined(separator: " · "))
    }

    /// Says where the switch's state comes from, when that is not the default "shown
    /// automatically": the user's choice, or the automatic rule hiding the model.
    static func visibilitySource(_ model: ManagedModel) -> OpenCodeText? {
        switch (model.isOverridden, model.isVisible) {
        case (false, true): nil
        case (false, false): "session_chat.manage_models.auto_hidden"
        case (true, true): "session_chat.manage_models.shown_by_you"
        case (true, false): "session_chat.manage_models.hidden_by_you"
        }
    }
}
