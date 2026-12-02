import FactoryKit
import SwiftUI
import UIKit

/// A saved Connection Profile's Notifications section (#1171): Off, Needs me or Everything, with
/// a note when the choice can't take effect.
struct PushNotificationsSection: View {
    @State private var model: PushNotificationsSettingsViewModel

    init(profileID: String) {
        _model = State(initialValue: PushNotificationsSettingsViewModel(
            profileID: profileID,
            service: Container.shared.pushNotificationService()
        ))
    }

    init(model: PushNotificationsSettingsViewModel) {
        _model = State(initialValue: model)
    }

    var body: some View {
        if model.isVisible {
            content
        }
    }

    private var content: some View {
        VStack(alignment: .leading, spacing: 8) {
            OpenCodeSectionHeader(title: "push.settings.title", inset: .flush)
            ForEach(PushNotificationLevel.allCases, id: \.self) { level in
                levelRow(level)
            }
            if let notice = Self.notice(for: model.state) {
                OpenCodeInlineNotice(
                    message: notice,
                    tone: model.state.status == .failed ? .error : .neutral,
                    variant: .banner,
                    action: noticeAction
                )
                .accessibilityIdentifier("pushNotificationsNotice")
            }
        }
        .task { await model.load() }
        .accessibilityIdentifier("pushNotificationsSection")
    }

    private var noticeAction: OpenCodeInlineNoticeAction? {
        if model.state.offersSystemSettings {
            return OpenCodeInlineNoticeAction(title: "dictation.action.open_settings", action: openSystemSettings)
        }
        if model.state.offersPluginSetup {
            return OpenCodeInlineNoticeAction(title: "push.settings.action.setup_plugin") {
                Task { await model.setUpPlugin() }
            }
        }
        return nil
    }

    private func levelRow(_ level: PushNotificationLevel) -> some View {
        let selected = model.state.isLoaded && model.state.level == level
        return OpenCodeListItem(
            title: Self.title(for: level),
            subtitle: Self.subtitle(for: level),
            enabled: model.state.levelsEnabled,
            style: .card,
            textFlow: .wrapped,
            action: { Task { await model.select(level) } },
            trailing: {
                OpenCodeIconImage(icon: selected ? .radioButtonChecked : .radioButtonUnchecked, size: 20)
                    .foregroundStyle(selected ? OpenCodeColors.interactive : OpenCodeColors.iconBase)
                    .accessibilityHidden(true)
            }
        )
        .accessibilityAddTraits(selected ? .isSelected : [])
        .accessibilityIdentifier("pushLevel:\(level.rawValue)")
    }

    private func openSystemSettings() {
        guard let url = URL(string: UIApplication.openNotificationSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }

    static func title(for level: PushNotificationLevel) -> OpenCodeText {
        switch level {
        case .off: "push.settings.level.off"
        case .needsMe: "push.settings.level.needs_me"
        case .everything: "push.settings.level.everything"
        }
    }

    static func subtitle(for level: PushNotificationLevel) -> OpenCodeText {
        switch level {
        case .off: "push.settings.level.off.subtitle"
        case .needsMe: "push.settings.level.needs_me.subtitle"
        case .everything: "push.settings.level.everything.subtitle"
        }
    }

    static func notice(for state: PushNotificationsSettingsState) -> OpenCodeText? {
        switch state.status {
        case .none: nil
        case .unavailableInBuild: "push.settings.status.unavailable"
        case .requiresV2: "push.settings.status.requires_v2"
        case .pluginNeeded: pluginNeeded(relayOrigin: state.relayOrigin)
        case .pluginInstalling: "push.settings.status.plugin_installing"
        case .usingPlugin: "push.settings.status.using_plugin"
        case .permissionDenied: "push.settings.status.permission_denied"
        case .failed: "push.settings.status.retry_later"
        }
    }

    /// The plugin note, and the alternative: the server owner allows this app's relay
    /// (anomalyco/opencode#67567, after opencode 2.4.3).
    static func pluginNeeded(relayOrigin: String?) -> OpenCodeText {
        let needed = String(
            localized: "push.settings.status.plugin_needed",
            defaultValue: "This server needs the OpenCode Mobile notifications plugin."
        )
        guard let relayOrigin else { return .localized(needed) }
        let relay = String(
            localized: "push.settings.status.plugin_needed.relay",
            defaultValue: "Or, on opencode newer than 2.4.3, set OPENCODE_EXPERIMENTAL_PUSH_RELAYS=\(relayOrigin) on the server and restart it."
        )
        return .localized(needed + "\n" + relay)
    }
}
