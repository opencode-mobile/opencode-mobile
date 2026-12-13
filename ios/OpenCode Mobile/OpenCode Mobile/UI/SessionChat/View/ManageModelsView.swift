import SwiftUI

/// Manage models (#1278): a switch per model, grouped by provider, with Show all, Hide all and
/// Reset to default per provider. Lists every model, hidden ones too. Opened from the model
/// sheet; the choices stay on this device for the current server.
struct ManageModelsView: View {
    /// Read in `body`, so the screen follows the catalog and the observed preferences store.
    let options: () -> [ModelSelectionOption]
    let preferences: () -> ModelPreferences
    let onSetVisible: (ModelSelectionOption, Bool) -> Void
    let onProviderAction: (String, ProviderVisibilityAction) -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var filter = ""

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
                VStack(alignment: .leading, spacing: 8) {
                    Text("session_chat.manage_models.intro")
                        .font(OpenCodeTypography.bodySecondary)
                        .foregroundStyle(OpenCodeColors.textWeak)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 16)
                    OpenCodeTextInput(text: $filter, hint: "session_chat_sheet.picker.filter_models_hint", kind: .filter)
                        .padding(.horizontal, 16)
                    if providers.isEmpty {
                        Text("session_chat_sheet.picker.no_models_match")
                            .font(OpenCodeTypography.bodySecondary)
                            .foregroundStyle(OpenCodeColors.textWeak)
                            .frame(maxWidth: .infinity)
                            .padding(.top, 24)
                    }
                    ForEach(providers) { provider in
                        section(provider)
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

    @ViewBuilder
    private func section(_ provider: ManagedModelProvider) -> some View {
        OpenCodeSectionHeader(title: .verbatim(provider.label), variant: .plain)
        HStack(spacing: 8) {
            OpenCodeButton(
                variant: .compactText(title: "session_chat.manage_models.show_all"),
                enabled: !provider.allVisible,
                contrast: .low,
                action: { onProviderAction(provider.id, .showAll) }
            )
            .accessibilityIdentifier("manageModelsShowAll:\(provider.id)")
            OpenCodeButton(
                variant: .compactText(title: "session_chat.manage_models.hide_all"),
                enabled: !provider.noneVisible,
                contrast: .low,
                action: { onProviderAction(provider.id, .hideAll) }
            )
            .accessibilityIdentifier("manageModelsHideAll:\(provider.id)")
            OpenCodeButton(
                variant: .compactText(title: "session_chat.manage_models.reset"),
                enabled: provider.hasOverrides,
                contrast: .low,
                action: { onProviderAction(provider.id, .reset) }
            )
            .accessibilityIdentifier("manageModelsReset:\(provider.id)")
        }
        .padding(.horizontal, 16)
        ForEach(provider.models) { model in
            OpenCodeListItem(
                title: .verbatim(model.option.modelLabel),
                subtitle: Self.visibilitySource(model),
                style: .card,
                accessory: .toggle(
                    isOn: Binding(
                        get: { model.isVisible },
                        set: { onSetVisible(model.option, $0) }
                    ),
                    accessibilityLabel: .verbatim(model.option.modelLabel)
                )
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("manageModel:\(model.id)")
        }
    }

    /// Says whether the switch follows the default or the user's choice.
    static func visibilitySource(_ model: ManagedModel) -> OpenCodeText {
        switch (model.isOverridden, model.isVisible) {
        case (false, true): "session_chat.manage_models.auto_shown"
        case (false, false): "session_chat.manage_models.auto_hidden"
        case (true, true): "session_chat.manage_models.shown_by_you"
        case (true, false): "session_chat.manage_models.hidden_by_you"
        }
    }
}
