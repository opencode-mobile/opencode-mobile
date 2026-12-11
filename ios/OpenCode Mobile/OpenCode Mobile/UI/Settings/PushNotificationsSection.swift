import FactoryKit
import SwiftUI
import UIKit

/// A saved Connection Profile's Notifications section (#1171): Off, Needs me or Everything, with
/// a note when the choice can't take effect.
struct PushNotificationsSection: View {
    @State private var model: PushNotificationsSettingsViewModel
    @Environment(\.externalOpener) private var externalOpener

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
        VStack(alignment: .leading, spacing: 8) {
            VStack(alignment: .leading, spacing: 0) {
                OpenCodeSectionHeader(title: "push.settings.title", inset: .flush)
                Text("push.settings.footnote")
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .accessibilityIdentifier("pushNotificationsFootnote")
            }
            ForEach(PushNotificationLevel.allCases, id: \.self) { level in
                levelRow(level)
            }
            if model.state.isSaving {
                savingLine
            } else if let notice = Self.notice(for: model.state) {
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

    /// Shown while a choice is sent; the rows stay usable.
    private var savingLine: some View {
        HStack(spacing: 8) {
            ProgressView()
                .controlSize(.small)
            Text("push.settings.saving")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textBase)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("pushNotificationsSaving")
    }

    private var noticeAction: OpenCodeInlineNoticeAction? {
        if model.state.offersSystemSettings {
            return OpenCodeInlineNoticeAction(title: "dictation.action.open_settings", action: openSystemSettings)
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
        externalOpener.request(.notificationSettings)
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
        case .serverUpdateNeeded: "push.settings.status.update_server"
        case .permissionDenied: "push.settings.status.permission_denied"
        case .failed: "push.settings.status.retry_later"
        }
    }
}
