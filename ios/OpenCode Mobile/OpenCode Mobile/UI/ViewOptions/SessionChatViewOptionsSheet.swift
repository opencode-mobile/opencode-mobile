import SwiftUI

extension View {
    /// Session Chat's View options (#1250): how the chat shows a session, and the composer's Send
    /// while working mode. Session Chat's ⋯ menu and Settings › Session Chat open the same sheet.
    /// Send while working is hidden when the server cannot steer or queue (v1).
    ///
    /// - Parameter onFollowUpDelivery: applies a Send while working choice; by default it only
    ///   sets the preference. Session Chat also hands it to the open composer.
    func sessionChatViewOptionsSheet(
        isPresented: Binding<Bool>,
        supportsFollowUpDelivery: Bool,
        onFollowUpDelivery: ((FollowUpDelivery) -> Void)? = nil
    ) -> some View {
        modifier(SessionChatViewOptionsSheet(
            isPresented: isPresented,
            supportsFollowUpDelivery: supportsFollowUpDelivery,
            onFollowUpDelivery: onFollowUpDelivery
        ))
    }
}

private struct SessionChatViewOptionsSheet: ViewModifier {
    enum Page: Equatable {
        case options
        case timeline
        case followUp
    }

    @Binding var isPresented: Bool
    let supportsFollowUpDelivery: Bool
    let onFollowUpDelivery: ((FollowUpDelivery) -> Void)?
    @State private var page: Page = .options
    @State private var preferences = SessionChatDisplayPreferences.shared

    private let screenId = ProductAnalytics.Screen.sessionViewOptions

    func body(content: Content) -> some View {
        content
            .openCodeBottomSheet(
                isPresented: $isPresented,
                title: title,
                leadingAction: page == .options ? nil : OpenCodeBottomSheetHeaderAction(
                    icon: .arrowBack,
                    accessibilityLabel: "top_bar.back",
                    accessibilityIdentifier: "viewOptionsBack",
                    action: { page = .options }
                )
            ) {
                switch page {
                case .options: options
                case .timeline: timelineChoices
                case .followUp: followUpChoices
                }
            }
            .onChange(of: isPresented) { _, presented in
                guard presented else { return }
                page = .options
                ProductAnalytics.logScreenView(
                    screenId: screenId,
                    presentation: ProductAnalytics.Presentation.sheet,
                    trigger: ProductAnalytics.Trigger.present
                )
            }
            .onChange(of: supportsFollowUpDelivery) { _, supported in
                if !supported, page == .followUp { page = .options }
            }
    }

    private var title: OpenCodeText {
        switch page {
        case .options: "view_options.title"
        case .timeline: "settings.timeline_style.title"
        case .followUp: "settings.follow_up.title"
        }
    }

    @ViewBuilder
    private var options: some View {
        ForEach(SessionChatViewOptionsRow.rows(supportsFollowUpDelivery: supportsFollowUpDelivery), id: \.self) { row in
            switch row {
            case .timeline:
                OpenCodeListItem(
                    title: "settings.timeline_style.title",
                    subtitle: preferences.timelineStyle.settingsTitle,
                    startDecorator: .icon(.widgets, accessibilityLabel: "settings.timeline_style.title"),
                    accessory: .disclosure,
                    action: { page = .timeline }
                )
                .accessibilityIdentifier("viewOptionsTimeline")
            case .groupTools:
                OpenCodeListItem(
                    title: "settings.collapse_tool_calls.title",
                    subtitle: "settings.collapse_tool_calls.subtitle",
                    textFlow: .wrapped,
                    startDecorator: .icon(.collapseContent, accessibilityLabel: "settings.collapse_tool_calls.title"),
                    accessory: .toggle(
                        isOn: Binding(
                            get: { preferences.collapseConsecutiveToolCalls },
                            set: { newValue in
                                log(ProductAnalytics.Action.settingsToggleCollapseConsecutiveToolCalls)
                                preferences.setCollapseConsecutiveToolCalls(newValue)
                            }
                        ),
                        accessibilityLabel: "settings.collapse_tool_calls.title"
                    )
                )
                .accessibilityIdentifier("viewOptionsGroupTools")
            case .linkCards:
                OpenCodeListItem(
                    title: "settings.link_cards.title",
                    subtitle: "settings.link_cards.subtitle",
                    textFlow: .wrapped,
                    startDecorator: .icon(.link, accessibilityLabel: "settings.link_cards.title"),
                    accessory: .toggle(
                        isOn: Binding(
                            get: { preferences.linkCards },
                            set: { newValue in
                                log(ProductAnalytics.Action.settingsToggleLinkCards)
                                preferences.setLinkCards(newValue)
                            }
                        ),
                        accessibilityLabel: "settings.link_cards.title"
                    )
                )
                .accessibilityIdentifier("viewOptionsLinkCards")
            case .textSize:
                AppTextSizeSlider(region: .sessionChat, label: "view_options.text_size", screenId: screenId)
                    .openCodeBottomSheetContentInset()
                    .padding(.vertical, 8)
            case .sendWhileWorking:
                OpenCodeSectionHeader(title: "view_options.composer")
                OpenCodeListItem(
                    title: "settings.follow_up.title",
                    subtitle: ViewOptionsText.followUpSubtitle(preferences.followUpDelivery),
                    textFlow: .wrapped,
                    startDecorator: .icon(
                        preferences.followUpDelivery.settingsIcon,
                        accessibilityLabel: "settings.follow_up.title"
                    ),
                    accessory: .disclosure,
                    action: { page = .followUp }
                )
                .accessibilityIdentifier("viewOptionsSendWhileWorking")
            }
        }
    }

    @ViewBuilder
    private var timelineChoices: some View {
        ForEach(SessionChatTimelineStyle.allCases, id: \.self) { style in
            OpenCodeBottomSheetEntry(
                title: style.settingsTitle,
                subtitle: style.settingsSubtitle,
                selected: style == preferences.timelineStyle,
                action: {
                    ProductAnalytics.logUserAction(
                        screenId: screenId,
                        actionId: ProductAnalytics.Action.settingsTimelineStyle,
                        parameters: [ProductAnalytics.Param.mode: style.wireValue]
                    )
                    preferences.setTimelineStyle(style)
                    page = .options
                }
            )
        }
    }

    @ViewBuilder
    private var followUpChoices: some View {
        ForEach(FollowUpDelivery.allCases, id: \.self) { mode in
            OpenCodeBottomSheetEntry(
                title: mode.settingsTitle,
                startDecorator: .icon(mode.settingsIcon),
                selected: mode == preferences.followUpDelivery,
                action: {
                    if let onFollowUpDelivery {
                        onFollowUpDelivery(mode)
                    } else {
                        preferences.setFollowUpDelivery(mode)
                    }
                    page = .options
                }
            )
        }
    }

    private func log(_ actionId: String) {
        ProductAnalytics.logUserAction(screenId: screenId, actionId: actionId)
    }
}
