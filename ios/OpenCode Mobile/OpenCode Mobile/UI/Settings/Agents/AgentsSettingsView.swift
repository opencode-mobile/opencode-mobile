import SwiftUI

/// Settings › Agents (#1278): each agent of the active server with its default model. Tapping
/// an agent chooses its default where the server allows it; otherwise the list is read-only.
struct AgentsSettingsView: View {
    let model: AgentsSettingsViewModel
    /// Set when shown as the trailing root of the tablet Settings split view.
    var detailControl: OpenCodeSplitPaneDetailControl? = nil
    /// Off for previews and snapshots built from a fixed state.
    var loadsOnAppear = true

    @Environment(\.dismiss) private var dismiss
    @State private var editingAgent: AgentModelDefault?
    @State private var chooserProviderID: String?

    var body: some View {
        VStack(spacing: 0) {
            OpenCodeTopBar(
                title: "settings.agents.title",
                leading: OpenCodeSplitPane.detailLeading(detailControl, back: { dismiss() }),
                showDivider: true
            )
            ScrollView {
                VStack(alignment: .leading, spacing: 8) {
                    content
                }
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
            .openCodeFocusGroup(.vertical)
            .openCodeReadableColumn()
            .accessibilityIdentifier("agentsSettingsContent")
        }
        .overlay {
            OpenCodeSnackbarHost(
                message: snackbar,
                onDismissed: { model.dismissMessage() }
            )
        }
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(OpenCodeColors.backgroundBase)
        .task {
            guard loadsOnAppear else { return }
            await model.loadIfNeeded()
        }
        .openCodeBottomSheet(
            isPresented: Binding(
                get: { editingAgent != nil },
                set: { presented in
                    if !presented {
                        editingAgent = nil
                        chooserProviderID = nil
                    }
                }
            ),
            title: chooserTitle,
            leadingAction: chooserProviderID == nil ? nil : OpenCodeBottomSheetHeaderAction(
                icon: .arrowBack,
                accessibilityLabel: "session_chat_sheet.picker.back_to_providers",
                action: { chooserProviderID = nil }
            ),
            height: .half,
            content: { chooserEntries }
        )
    }

    private var snackbar: OpenCodeSnackbarMessage? {
        switch model.message {
        case let .saved(agentName):
            OpenCodeSnackbarMessage(text: String(localized: LocalizedStringResource(
                "settings.agents.saved",
                defaultValue: "\(agentName) model saved"
            )))
        case .saveFailed:
            OpenCodeSnackbarMessage(text: String(localized: "settings.agents.save_failed"))
        case nil: nil
        }
    }

    @ViewBuilder
    private var content: some View {
        switch model.phase {
        case .idle, .loading:
            ProgressView()
                .frame(maxWidth: .infinity)
                .padding(.top, 24)
        case .noServer:
            OpenCodeInlineNotice(message: "settings.agents.no_server", variant: .banner)
                .padding(.horizontal, 16)
        case .failed:
            OpenCodeInlineNotice(
                message: "settings.agents.load_failed",
                tone: .error,
                variant: .banner,
                action: OpenCodeInlineNoticeAction(title: "common.retry") {
                    Task { await model.load() }
                }
            )
            .padding(.horizontal, 16)
        case .loaded:
            if model.isEditable {
                Text("settings.agents.intro")
                    .font(OpenCodeTypography.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textWeak)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 16)
            } else {
                OpenCodeInlineNotice(message: "settings.agents.read_only", variant: .banner)
                    .padding(.horizontal, 16)
                    .accessibilityIdentifier("agentsSettingsReadOnly")
            }
            if model.agents.isEmpty {
                Text("settings.agents.empty")
                    .font(OpenCodeTypography.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textWeak)
                    .frame(maxWidth: .infinity)
                    .padding(.top, 24)
            }
            section("settings.agents.section_primary", agents: model.primaryAgents)
            section("settings.agents.section_subagents", agents: model.subagents)
        }
    }

    @ViewBuilder
    private func section(_ title: OpenCodeText, agents: [AgentModelDefault]) -> some View {
        if !agents.isEmpty {
            OpenCodeSectionHeader(title: title)
            ForEach(agents) { agent in
                OpenCodeListItem(
                    title: .verbatim(agent.displayName),
                    subtitle: modelLabel(agent.model),
                    enabled: model.savingAgentID == nil || model.savingAgentID == agent.id,
                    style: .card,
                    textFlow: .wrapped,
                    startDecorator: .icon(.agent, accessibilityLabel: .verbatim(agent.displayName)),
                    accessory: model.isEditable ? .disclosure : nil,
                    action: model.isEditable ? { editingAgent = agent } : nil,
                    trailing: {
                        if model.savingAgentID == agent.id {
                            ProgressView()
                                .controlSize(.small)
                                .accessibilityHidden(true)
                        }
                    }
                )
                .padding(.horizontal, 16)
                .accessibilityIdentifier("agentsSettingsAgent:\(agent.id)")
            }
        }
    }

    /// The model's name from the catalog, else its id marked unavailable.
    private func modelLabel(_ reference: ModelReference?) -> OpenCodeText {
        guard let reference else { return "settings.agents.model_none" }
        if let option = model.option(for: reference) {
            return .verbatim(option.displayLabel)
        }
        return OpenCodeText(LocalizedStringResource(
            "settings.agents.model_unavailable",
            defaultValue: "\(reference.modelID) (unavailable)"
        ))
    }

    private var chooserTitle: OpenCodeText {
        if let chooserProviderID, let provider = model.catalog?.providers.first(where: { $0.id == chooserProviderID }) {
            return .verbatim(provider.label)
        }
        guard let editingAgent else { return .empty }
        return OpenCodeText(LocalizedStringResource(
            "settings.agents.pick_title",
            defaultValue: "\(editingAgent.displayName) model"
        ))
    }

    @ViewBuilder
    private var chooserEntries: some View {
        if let agent = editingAgent {
            let providers = model.catalog?.providers ?? []
            if let chooserProviderID, let provider = providers.first(where: { $0.id == chooserProviderID }) {
                ForEach(provider.models) { option in
                    OpenCodeBottomSheetEntry(
                        title: .verbatim(option.modelLabel),
                        subtitle: ModelBadgeText.detail(option, provider: false),
                        selected: agent.model?.providerID == option.providerID && agent.model?.modelID == option.modelID,
                        tags: ModelBadgeText.tags(option),
                        action: { choose(option, for: agent) }
                    )
                }
            } else {
                OpenCodeBottomSheetEntry(
                    title: "settings.agents.use_session_default",
                    selected: agent.model == nil,
                    action: { choose(nil, for: agent) }
                )
                ForEach(providers) { provider in
                    OpenCodeBottomSheetEntry(
                        title: .verbatim(provider.label),
                        selected: provider.id == agent.model?.providerID,
                        action: { chooserProviderID = provider.id }
                    )
                }
            }
        }
    }

    private func choose(_ option: ModelSelectionOption?, for agent: AgentModelDefault) {
        editingAgent = nil
        chooserProviderID = nil
        Task { await model.setModel(option, for: agent) }
    }
}
