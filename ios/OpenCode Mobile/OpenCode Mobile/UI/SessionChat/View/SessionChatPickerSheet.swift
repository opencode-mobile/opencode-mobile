import SwiftUI

enum ComposerPickerKind {
    case model
    case mode
    /// Model options: reasoning effort, and a Fast switch for models with a fast speed.
    case variant

    var sheetTitle: OpenCodeText {
        switch self {
        case .model:
            "session_chat_sheet.picker.model"
        case .mode:
            "session_chat_sheet.picker.agent_mode"
        case .variant:
            "session_chat_sheet.picker.model_options"
        }
    }
}

/// What the model sheet does besides picking, reported to the Screen Model.
struct SessionChatModelPickerActions {
    let onSelectModel: (ModelSelectionOption) -> Void
    let onToggleFavorite: (ModelSelectionOption) -> Void
    let onManageModels: () -> Void
    let onSelectMode: (String) -> Void
    let onSelectVariant: (String) -> Void
    /// Done in Model options: effort and speed together.
    let onApplyModelOptions: (_ variant: String, _ fast: Bool) -> Void
}

struct SessionChatPickerSheetModifier: ViewModifier {
    @Binding var activePicker: ComposerPickerKind?
    @Binding var activeModelProviderID: String?
    @Binding var modelFilterText: String
    @Binding var modelTab: ModelPickerContent.Tab
    let composer: SessionChatComposerState
    let preferences: ModelPreferences
    let actions: SessionChatModelPickerActions

    /// Model options choices waiting for Done; nil follows the composer.
    @State private var stagedVariant: String?
    @State private var stagedFast: Bool?

    func body(content: Content) -> some View {
        content
            .openCodeBottomSheet(
                isPresented: pickerPresentedBinding,
                title: modelPickerSheetTitle,
                leadingAction: modelPickerHeaderLeadingAction,
                trailingAction: modelOptionsDoneAction,
                scrollTargetID: modelPickerScrollTargetID,
                height: sheetHeight,
                keyboard: showsModelFilter ? .keep : .dismiss,
                pinnedTop: { modelPickerPinnedTop },
                content: { pickerSheetEntries },
                pinnedBottom: { EmptyView() }
            )
            .onChange(of: activePicker) { _, _ in
                stagedVariant = nil
                stagedFast = nil
            }
    }

    private var pickerContent: ModelPickerContent {
        ModelPickerContent(options: composer.modelOptions, preferences: preferences, selected: composer.selectedModel?.option)
    }

    /// Matches Android: Model options and the model sheet's tabs show every row at once on a
    /// short phone; a long provider list scrolls at half height with its filter.
    private var sheetHeight: OpenCodeBottomSheetHeight {
        switch activePicker {
        case .variant:
            .fitAllContent
        case .model where activeModelProvider == nil:
            .fitAllContent
        case .model where showsModelFilter:
            .half
        default:
            .fitContent
        }
    }

    private var showsModelFilter: Bool {
        activePicker == .model &&
            activeModelProvider.map { $0.models.count > SessionChatPickers.modelFilterThreshold } == true
    }

    private var pickerPresentedBinding: Binding<Bool> {
        Binding(
            get: { activePicker != nil },
            set: { presented in
                if !presented {
                    if let picker = activePicker {
                        ProductAnalytics.logUserAction(
                            screenId: Self.screenId(for: picker),
                            actionId: Self.dismissActionId(for: picker)
                        )
                    }
                    activePicker = nil
                    activeModelProviderID = nil
                    modelFilterText = ""
                }
            },
        )
    }

    private static func screenId(for picker: ComposerPickerKind) -> String {
        switch picker {
        case .model: ProductAnalytics.Screen.sessionModelPicker
        case .mode: ProductAnalytics.Screen.sessionModePicker
        case .variant: ProductAnalytics.Screen.sessionVariantPicker
        }
    }

    private static func dismissActionId(for picker: ComposerPickerKind) -> String {
        switch picker {
        case .model: ProductAnalytics.Action.modelPickerDismiss
        case .mode: ProductAnalytics.Action.modePickerDismiss
        case .variant: ProductAnalytics.Action.variantPickerDismiss
        }
    }

    private var activeModelProvider: ModelSelectionProvider? {
        guard let activeModelProviderID else { return nil }
        return pickerContent.providers.first { $0.id == activeModelProviderID }
    }

    /// The picker name, or the open provider's label from the server, verbatim.
    private var modelPickerSheetTitle: OpenCodeText {
        guard activePicker == .model else { return activePicker?.sheetTitle ?? .empty }
        guard let provider = activeModelProvider else { return ComposerPickerKind.model.sheetTitle }
        return .verbatim(provider.label)
    }

    private var modelPickerHeaderLeadingAction: OpenCodeBottomSheetHeaderAction? {
        guard activePicker == .model, activeModelProvider != nil else { return nil }
        return OpenCodeBottomSheetHeaderAction(
            icon: .arrowBack,
            accessibilityLabel: "session_chat_sheet.picker.back_to_providers",
            action: {
                ProductAnalytics.logUserAction(
                    screenId: ProductAnalytics.Screen.sessionModelPicker,
                    actionId: ProductAnalytics.Action.modelPickerBackToProviders
                )
                activeModelProviderID = nil
                modelFilterText = ""
                modelTab = .providers
            }
        )
    }

    /// Model options stages effort and speed together, so it needs Done; a model without a
    /// fast speed applies an effort on tap.
    private var modelOptionsDoneAction: OpenCodeBottomSheetHeaderAction? {
        guard activePicker == .variant, composer.selectedFastOption != nil else { return nil }
        return OpenCodeBottomSheetHeaderAction(
            text: "common.done",
            accessibilityIdentifier: "modelOptionsDone",
            action: {
                actions.onApplyModelOptions(currentVariant, currentFast)
                activePicker = nil
            }
        )
    }

    private var currentFast: Bool { stagedFast ?? composer.isFastSelected }

    private var currentVariant: String {
        let variant = stagedVariant ?? composer.selectedVariant ?? ModelSelection.defaultVariantLabel
        return composer.modelOptionsVariants(fast: currentFast).contains(variant) ? variant : ModelSelection.defaultVariantLabel
    }

    private func filteredModels(in provider: ModelSelectionProvider) -> [ModelSelectionOption] {
        provider.models.filter { $0.matchesFilter(modelFilterText) }
    }

    private var modelPickerScrollTargetID: String? {
        guard activePicker == .model else { return nil }
        guard let provider = activeModelProvider else { return nil }
        guard let selected = composer.selectedStandardOption else { return nil }
        let filtered = filteredModels(in: provider)
        guard filtered.contains(where: { $0.id == selected.id }) else { return nil }
        return selected.id
    }

    @ViewBuilder
    private var modelPickerPinnedTop: some View {
        if activePicker == .model {
            if activeModelProvider == nil {
                OpenCodeSegmentedControl(
                    options: [
                        OpenCodeSegmentedControlOption(
                            id: ModelPickerContent.Tab.favorites,
                            title: "session_chat.model_picker.tab_favorites",
                            accessibilityIdentifier: "modelPickerTabFavorites"
                        ),
                        OpenCodeSegmentedControlOption(
                            id: ModelPickerContent.Tab.providers,
                            title: "session_chat.model_picker.tab_providers",
                            accessibilityIdentifier: "modelPickerTabProviders"
                        ),
                    ],
                    selection: modelTab,
                    onSelect: { modelTab = $0 }
                )
                .openCodeBottomSheetContentInset()
                .padding(.bottom, 8)
            } else if showsModelFilter {
                // Filter text is never sent; only the fact that filtering happened.
                ModelPickerFilterField(
                    text: $modelFilterText,
                    onFirstEdit: {
                        ProductAnalytics.logUserAction(
                            screenId: ProductAnalytics.Screen.sessionModelPicker,
                            actionId: ProductAnalytics.Action.modelPickerFilter
                        )
                    }
                )
            }
        }
    }

    private func isSelected(_ option: ModelSelectionOption) -> Bool {
        composer.selectedStandardOption?.id == option.id
    }

    private func modelEntry(_ option: ModelSelectionOption, showsProvider: Bool) -> some View {
        let favorite = preferences.isFavorite(option.preferenceKey)
        return OpenCodeBottomSheetEntry(
            title: .verbatim(option.modelLabel),
            subtitle: ModelBadgeText.detail(option, provider: showsProvider),
            selected: isSelected(option),
            tags: ModelBadgeText.tags(option),
            toggleAction: OpenCodeBottomSheetEntryToggleAction(
                icon: .star,
                isOn: favorite,
                accessibilityLabel: favorite
                    ? OpenCodeText(LocalizedStringResource(
                        "session_chat.model_picker.favorite_remove",
                        defaultValue: "Remove \(option.modelLabel) from favorites"
                    ))
                    : OpenCodeText(LocalizedStringResource(
                        "session_chat.model_picker.favorite_add",
                        defaultValue: "Add \(option.modelLabel) to favorites"
                    )),
                accessibilityIdentifier: "modelFavorite:\(option.id)",
                action: { actions.onToggleFavorite(option) }
            ),
            accessibilityIdentifier: "modelRow:\(option.id)",
            action: {
                actions.onSelectModel(option)
                activePicker = nil
                activeModelProviderID = nil
                modelFilterText = ""
            }
        )
        .id(option.id)
    }

    private var manageModelsEntry: some View {
        OpenCodeBottomSheetEntry(
            title: "session_chat.model_picker.manage",
            startDecorator: .icon(.eyeOff),
            endDecorator: .icon(.chevronRight),
            accessibilityIdentifier: "modelPickerManageModels",
            action: {
                activePicker = nil
                activeModelProviderID = nil
                modelFilterText = ""
                actions.onManageModels()
            }
        )
    }

    @ViewBuilder
    private func modelPickerEntries() -> some View {
        let content = pickerContent
        if let provider = activeModelProvider {
            let filtered = filteredModels(in: provider)
            if filtered.isEmpty {
                OpenCodeBottomSheetEntry(
                    title: "session_chat_sheet.picker.no_models_match",
                    enabled: false,
                    action: {}
                )
            } else {
                ForEach(filtered) { model in
                    modelEntry(model, showsProvider: false)
                }
            }
        } else if modelTab == .favorites {
            if let current = content.current {
                OpenCodeSectionHeader(title: "session_chat.model_picker.section_current")
                modelEntry(current, showsProvider: true)
            }
            OpenCodeSectionHeader(title: "session_chat.model_picker.section_favorites")
            if content.favorites.isEmpty {
                OpenCodeBottomSheetEntry(
                    title: "session_chat.model_picker.favorites_empty",
                    enabled: false,
                    action: {}
                )
            } else {
                ForEach(content.favorites) { model in
                    modelEntry(model, showsProvider: true)
                }
            }
            manageModelsEntry
        } else {
            if content.providers.isEmpty {
                OpenCodeBottomSheetEntry(
                    title: "session_chat.model_picker.all_hidden",
                    enabled: false,
                    action: {}
                )
            }
            ForEach(content.providers) { provider in
                OpenCodeBottomSheetEntry(
                    title: .verbatim(provider.label),
                    selected: provider.id == composer.selectedModel?.option.providerID,
                    action: {
                        ProductAnalytics.logUserAction(
                            screenId: ProductAnalytics.Screen.sessionModelPicker,
                            actionId: ProductAnalytics.Action.modelPickerSelectProvider
                        )
                        activeModelProviderID = provider.id
                        modelFilterText = ""
                    },
                )
            }
            manageModelsEntry
        }
    }

    @ViewBuilder
    private var modelOptionsEntries: some View {
        if composer.selectedFastOption != nil {
            OpenCodeSectionHeader(title: "session_chat.model_options.effort")
            ForEach(composer.modelOptionsVariants(fast: currentFast), id: \.self) { level in
                OpenCodeBottomSheetEntry(
                    title: SessionChatVariantText.label(level),
                    selected: level.compare(currentVariant, options: .caseInsensitive) == .orderedSame,
                    action: { stagedVariant = level },
                )
            }
            OpenCodeBottomSheetEntry(
                title: "session_chat.model_options.fast",
                subtitle: ModelBadgeText.fastHint(priceFactor: composer.fastPriceFactor),
                endDecorator: .toggle(isOn: currentFast),
                action: { stagedFast = !currentFast }
            )
            .accessibilityIdentifier("modelOptionsFast")
        } else {
            ForEach(composer.variantOptions, id: \.self) { level in
                OpenCodeBottomSheetEntry(
                    title: SessionChatVariantText.label(level),
                    selected: level.compare(
                        composer.selectedVariant ?? ModelSelection.defaultVariantLabel,
                        options: .caseInsensitive
                    ) == .orderedSame,
                    action: {
                        actions.onSelectVariant(level)
                        activePicker = nil
                    },
                )
            }
        }
    }

    @ViewBuilder
    private var pickerSheetEntries: some View {
        switch activePicker {
        case .model:
            modelPickerEntries()
        case .mode:
            ForEach(composer.selectableAgents) { agent in
                OpenCodeBottomSheetEntry(
                    title: .verbatim(agent.displayName),
                    selected: agent.id.compare(composer.selectedMode, options: .caseInsensitive) == .orderedSame,
                    action: {
                        actions.onSelectMode(agent.id)
                        activePicker = nil
                    },
                )
            }
        case .variant:
            modelOptionsEntries
        case .none:
            EmptyView()
        }
    }
}

/// Badges and details a model row shows, only from data the server gave.
enum ModelBadgeText {
    static func tags(_ option: ModelSelectionOption) -> [OpenCodeBottomSheetEntryTag] {
        var tags: [OpenCodeBottomSheetEntryTag] = []
        if option.isFree {
            tags.append(OpenCodeBottomSheetEntryTag(title: "session_chat.model_badge.free", tone: .success))
        }
        if option.isLatest {
            tags.append(OpenCodeBottomSheetEntryTag(title: "session_chat.model_badge.latest", tone: .accent))
        }
        return tags
    }

    /// Provider (on Favorites), context size and price per million tokens, joined by " · ".
    static func detail(_ option: ModelSelectionOption, provider: Bool) -> OpenCodeText? {
        var parts: [String] = []
        if provider { parts.append(option.providerLabel) }
        if let context = option.contextLimitTokens, context > 0 {
            parts.append(String(localized: LocalizedStringResource(
                "session_chat.model_badge.context",
                defaultValue: "\(compactTokens(context)) context"
            )))
        }
        if let price = price(option) {
            parts.append(price)
        }
        return parts.isEmpty ? nil : .verbatim(parts.joined(separator: " · "))
    }

    static func price(_ option: ModelSelectionOption) -> String? {
        guard !option.isFree, let input = option.inputCostPerMillion, let output = option.outputCostPerMillion else { return nil }
        return String(localized: LocalizedStringResource(
            "session_chat.model_badge.price",
            defaultValue: "\(usd(input)) / \(usd(output)) per 1M"
        ))
    }

    static func fastHint(priceFactor: Double?) -> OpenCodeText {
        guard let priceFactor, priceFactor > 0 else {
            return OpenCodeText(LocalizedStringResource(
                "session_chat.model_options.fast_cost_more",
                defaultValue: "Faster responses at a higher price"
            ))
        }
        let factor = priceFactor.formatted(.number.precision(.fractionLength(0 ... 1)))
        return OpenCodeText(LocalizedStringResource(
            "session_chat.model_options.fast_cost_factor",
            defaultValue: "Faster responses at \(factor)× the price"
        ))
    }

    static func compactTokens(_ tokens: Int64) -> String {
        tokens.formatted(.number.notation(.compactName).precision(.significantDigits(1 ... 3)))
    }

    static func usd(_ value: Double) -> String {
        value.formatted(.currency(code: "USD").precision(.fractionLength(0 ... 2)))
    }
}

private struct ModelPickerFilterField: View {
    @Binding var text: String
    let onFirstEdit: () -> Void
    @State private var loggedEdit = false

    var body: some View {
        OpenCodeTextInput(
            text: $text,
            hint: "session_chat_sheet.picker.filter_models_hint",
            kind: .filter
        )
        .onChange(of: text) { _, _ in
            guard !loggedEdit else { return }
            loggedEdit = true
            onFirstEdit()
        }
        .openCodeBottomSheetContentInset()
        .padding(.bottom, 8)
    }
}

extension View {
    func sessionChatPickerSheet(
        activePicker: Binding<ComposerPickerKind?>,
        activeModelProviderID: Binding<String?>,
        modelFilterText: Binding<String>,
        modelTab: Binding<ModelPickerContent.Tab>,
        composer: SessionChatComposerState,
        preferences: ModelPreferences,
        actions: SessionChatModelPickerActions
    ) -> some View {
        modifier(
            SessionChatPickerSheetModifier(
                activePicker: activePicker,
                activeModelProviderID: activeModelProviderID,
                modelFilterText: modelFilterText,
                modelTab: modelTab,
                composer: composer,
                preferences: preferences,
                actions: actions
            )
        )
    }
}
