import SwiftUI

/// Manage models (#1278): a switch per model, with Show all, Hide all and Reset to default in
/// each provider's menu. A provider lists its first few shown models and a footer opens the
/// rest, hidden ones too; a search looks through every model.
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
    /// Providers whose full list is open.
    @State private var openProviderIDs: Set<String> = []
    /// The preferences when the screen opened, which decide the short lists.
    @State private var preferencesAtOpen: ModelPreferences?
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var providers: [ManagedModelProvider] {
        ManagedModels.providers(options: options(), preferences: preferences(), filter: filter)
    }

    var body: some View {
        let providers = providers
        return VStack(spacing: 0) {
            OpenCodeTopBar(
                title: "session_chat.model_picker.manage",
                leading: .back(action: { dismiss() }),
                showDivider: true
            )
            ScrollViewReader { scroll in
                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        OpenCodeTextInput(text: $filter, hint: "session_chat.manage_models.search_hint", kind: .search)
                            .padding(.horizontal, Self.contentInset)
                        if providers.isEmpty {
                            Text("session_chat_sheet.picker.no_models_match")
                                .font(OpenCodeTypography.bodySecondary)
                                .foregroundStyle(OpenCodeColors.textWeak)
                                .frame(maxWidth: .infinity)
                                .padding(.top, 24)
                        } else {
                            ForEach(providers) { provider in
                                if provider.id != providers.first?.id {
                                    Rectangle()
                                        .fill(OpenCodeColors.borderWeakBase)
                                        .frame(height: 1)
                                        .padding(.top, 8)
                                        .accessibilityHidden(true)
                                }
                                section(provider, scroll: scroll)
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
        }
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(OpenCodeColors.backgroundBase)
        .onAppear {
            if preferencesAtOpen == nil { preferencesAtOpen = preferences() }
            DiagnosticLog.info(.chat, "model.visibility screen open providers=\(providers.count)")
        }
    }

    /// A filtered list shows part of each provider, so the count and bulk actions step aside.
    private var showsSummary: Bool {
        filter.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    /// A provider's header, with how many models are shown and the menu with Show all, Hide all
    /// and Reset to default, then its models.
    @ViewBuilder
    private func section(_ provider: ManagedModelProvider, scroll: ScrollViewProxy) -> some View {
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
                .padding(.trailing, -Self.menuOutset)
            }
        }
        .padding(.horizontal, Self.contentInset)
        .padding(.bottom, 4)
        .id(provider.id)
        ForEach(rows(provider)) { model in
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
        if hasFooter(provider) {
            footer(provider, scroll: scroll)
        }
    }

    /// A search looks through every model; otherwise a provider lists a few until it is opened.
    private func rows(_ provider: ManagedModelProvider) -> [ManagedModel] {
        !showsSummary || openProviderIDs.contains(provider.id) ? provider.models : shortList(provider)
    }

    private func shortList(_ provider: ManagedModelProvider) -> [ManagedModel] {
        provider.shortList(preferencesAtOpen: preferencesAtOpen ?? preferences())
    }

    private func hasFooter(_ provider: ManagedModelProvider) -> Bool {
        showsSummary && shortList(provider).count < provider.models.count
    }

    /// Opens the provider's full list, or goes back to the short one.
    private func footer(_ provider: ManagedModelProvider, scroll: ScrollViewProxy) -> some View {
        let open = openProviderIDs.contains(provider.id)
        return Button {
            guard open else {
                openProviderIDs.insert(provider.id)
                return
            }
            // Closing a long list from its end would otherwise leave the user among other
            // providers, so the provider's name comes back into view.
            withAnimation(reduceMotion ? nil : .snappy) {
                _ = openProviderIDs.remove(provider.id)
                scroll.scrollTo(provider.id)
            }
        } label: {
            HStack(spacing: 6) {
                Text(open ? HomeProjectCopy.showFewer : Self.seeAll(provider.models.count))
                    .font(OpenCodeTypography.bodySecondary)
                    .multilineTextAlignment(.leading)
                OpenCodeIconImage(icon: .keyboardArrowDown, size: 18)
                    .rotationEffect(.degrees(open ? 180 : 0))
                    .accessibilityHidden(true)
                Spacer(minLength: 0)
            }
            .foregroundStyle(OpenCodeColors.textBase)
            .padding(.horizontal, Self.contentInset)
            .frame(minHeight: 48)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("manageModelsFooter:\(provider.id)")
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
    /// Moves the menu button out by the room around its glyph, so the glyph ends where the
    /// switches do.
    private static let menuOutset: CGFloat = 11

    /// "5 of 7": how many of the provider's models are shown.
    static func shownCount(_ provider: ManagedModelProvider) -> OpenCodeText {
        let shown = provider.shownCount
        let total = provider.models.count
        return OpenCodeText(LocalizedStringResource(
            "session_chat.manage_models.shown_count",
            defaultValue: "\(shown) of \(total)"
        ))
    }

    /// "See all 32 models": lists them, unlike the menu's Show all, which turns them on.
    static func seeAll(_ count: Int) -> String {
        String(localized: LocalizedStringResource(
            "session_chat.manage_models.see_all",
            defaultValue: "See all \(count) models"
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
