import SwiftUI
import UIKit

/// The Notifications screen in Settings (#1273): every saved server with its own level, and
/// what a server needs before it can send notifications.
struct NotificationsSettingsView: View {
    /// The command shown to update a server's opencode. Not translated.
    static let upgradeCommand = "opencode upgrade"

    let model: NotificationsSettingsViewModel
    /// The server to scroll to and briefly highlight, such as from Edit server.
    var focusProfileID: String? = nil
    /// Set when shown as the trailing root of the tablet Settings split view.
    var detailControl: OpenCodeSplitPaneDetailControl? = nil
    /// Off for previews and snapshots built from a fixed state.
    var loadsOnAppear = true

    @Environment(\.dismiss) private var dismiss
    @Environment(\.externalOpener) private var externalOpener
    @Environment(\.scenePhase) private var scenePhase
    @State private var highlightedID: String?
    @State private var focused = false

    var body: some View {
        VStack(spacing: 0) {
            OpenCodeTopBar(
                title: "push.settings.title",
                subtitle: model.screenSummary,
                leading: OpenCodeSplitPane.detailLeading(detailControl, back: { dismiss() }),
                showDivider: true
            )
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(alignment: .leading, spacing: 8) {
                        header
                        sections
                    }
                    .padding(.top, 8)
                    .padding(.bottom, 24)
                }
                .openCodeFocusGroup(.vertical)
                .openCodeReadableColumn()
                .accessibilityIdentifier("notificationsSettingsContent")
                .task(id: model.isProbed && model.listsAll) { await focus(proxy) }
            }
        }
        .overlay {
            OpenCodeSnackbarHost(
                message: model.message.map { OpenCodeSnackbarMessage(text: PushNotificationsText.message($0).resolved) },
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
        .onChange(of: scenePhase) { _, phase in
            // Back from system settings: the banner and pills follow the permission.
            if phase == .active, loadsOnAppear {
                Task { await model.refreshAuthorization() }
            }
        }
    }

    // MARK: Header

    @ViewBuilder
    private var header: some View {
        Text("push.settings.intro")
            .font(OpenCodeTypography.bodySecondary)
            .foregroundStyle(OpenCodeColors.textWeak)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .accessibilityIdentifier("notificationsIntro")
        if !model.isAvailable {
            OpenCodeInlineNotice(message: "push.settings.status.unavailable", variant: .banner)
                .padding(.horizontal, 16)
                .accessibilityIdentifier("notificationsUnavailable")
        } else if model.permissionDenied {
            OpenCodeInlineNotice(
                message: "push.settings.status.permission_denied",
                tone: .error,
                variant: .banner,
                action: OpenCodeInlineNoticeAction(title: "dictation.action.open_settings") {
                    externalOpener.request(.notificationSettings)
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("notificationsPermissionDenied")
        }
    }

    // MARK: Sections

    @ViewBuilder
    private var sections: some View {
        let ready = model.readyRows
        let setup = model.setupRows
        if !ready.isEmpty {
            OpenCodeSectionHeader(title: "push.settings.section.ready")
            ForEach(ready) { row in
                card(row)
            }
        }
        if !setup.isEmpty {
            OpenCodeSectionHeader(title: "push.settings.section.needs_setup")
            ForEach(setup) { row in
                card(row)
            }
        }
    }

    private func card(_ row: NotificationsServerRow) -> some View {
        let pill = row.pill(permissionDenied: model.permissionDenied)
        return OpenCodeListItem(
            title: .verbatim(row.name),
            subtitle: PushNotificationsText.versionLine(version: row.version, hostLabel: row.hostLabel, isActive: row.isActive),
            status: PushNotificationsText.pill(pill),
            selected: highlightedID == row.id,
            style: .card,
            textFlow: .wrapped,
            startDecorator: .letter(letterCharacter(for: row.name), letterAccent(for: row.id.isEmpty ? row.name : row.id)),
            trailing: {
                if pill == .saving {
                    ProgressView()
                        .controlSize(.small)
                        .accessibilityHidden(true)
                }
            },
            footer: AnyView(footer(row))
        )
        .padding(.horizontal, 16)
        .id(row.id)
        .accessibilityIdentifier("notificationsServer:\(row.id)")
    }

    @ViewBuilder
    private func footer(_ row: NotificationsServerRow) -> some View {
        switch row.section {
        case .ready:
            NotificationsLevelPicker(row: row, enabled: model.isAvailable) { level in
                Task { await model.select(level, profileID: row.id) }
            }
        case .updateNeeded:
            NotificationsUpdateBanner(
                row: row,
                onCopy: {
                    UIPasteboard.general.string = Self.upgradeCommand
                    model.commandCopied()
                },
                onCheckAgain: { Task { await model.checkAgain(profileID: row.id) } }
            )
        case .requiresV2:
            Text("push.settings.requires_v2_detail")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textBase)
                .frame(maxWidth: .infinity, alignment: .leading)
                .accessibilityIdentifier("notificationsRequiresV2:\(row.id)")
        }
    }

    // MARK: Focus

    /// Scrolls to `focusProfileID` once every server is listed and sorted, and highlights it for
    /// a moment.
    private func focus(_ proxy: ScrollViewProxy) async {
        guard !focused, let focusProfileID, model.isProbed, model.listsAll,
              model.row(id: focusProfileID) != nil else { return }
        focused = true
        withAnimation { proxy.scrollTo(focusProfileID, anchor: .center) }
        highlightedID = focusProfileID
        try? await Task.sleep(for: .seconds(1.5))
        withAnimation(.easeOut(duration: 0.3)) { highlightedID = nil }
    }
}

/// Off, Needs me and Everything for one server, with the chosen level's description. A choice
/// applies on tap.
private struct NotificationsLevelPicker: View {
    let row: NotificationsServerRow
    let enabled: Bool
    let onSelect: (PushNotificationLevel) -> Void

    private var usable: Bool { enabled && row.levels.state.levelsEnabled }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            OpenCodeSegmentedControl(
                options: PushNotificationLevel.allCases.map { level in
                    OpenCodeSegmentedControlOption(
                        id: level,
                        title: PushNotificationsText.title(for: level),
                        accessibilityIdentifier: "pushLevel:\(row.id):\(level.rawValue)"
                    )
                },
                selection: row.level,
                onSelect: { level in
                    guard usable else { return }
                    onSelect(level)
                }
            )
            .disabled(!usable)
            .opacity(usable ? 1 : 0.5)
            Text(openCode: PushNotificationsText.subtitle(for: row.level))
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
                .frame(maxWidth: .infinity, alignment: .leading)
            if row.showsRetryLater {
                OpenCodeInlineNotice(message: "push.settings.status.retry_later")
                    .accessibilityIdentifier("notificationsRetryLater:\(row.id)")
            }
        }
    }
}

/// How to update a server's opencode: the command with Copy, then Check again.
private struct NotificationsUpdateBanner: View {
    let row: NotificationsServerRow
    let onCopy: () -> Void
    let onCheckAgain: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(openCode: PushNotificationsText.updateInstructions(name: row.name, version: row.version))
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textBase)
                .frame(maxWidth: .infinity, alignment: .leading)
            HStack(spacing: 8) {
                OpenCodeCodeSnippet(NotificationsSettingsView.upgradeCommand, surface: .base)
                    .textSelection(.enabled)
                OpenCodeButton(
                    variant: .iconCircle(.contentCopy, accessibilityLabel: "push.settings.copy_command"),
                    contrast: .low,
                    action: onCopy
                )
                .accessibilityIdentifier("notificationsCopyCommand:\(row.id)")
            }
            if row.isChecking {
                HStack(spacing: 8) {
                    ProgressView()
                        .controlSize(.small)
                    Text("push.settings.checking")
                        .font(OpenCodeTypography.caption)
                        .foregroundStyle(OpenCodeColors.textBase)
                }
                .accessibilityElement(children: .combine)
                .accessibilityIdentifier("notificationsChecking:\(row.id)")
            } else {
                OpenCodeButton(
                    variant: .compactText(title: "push.settings.check_again"),
                    contrast: .low,
                    action: onCheckAgain
                )
                .accessibilityIdentifier("notificationsCheckAgain:\(row.id)")
            }
        }
        .padding(12)
        .background(
            OpenCodeColors.warning.opacity(0.1),
            in: RoundedRectangle(cornerRadius: 8, style: .continuous)
        )
    }
}

/// The Notifications row in Edit server (#1273): this server's state, opening the Notifications
/// screen on it.
struct NotificationsEditServerRow: View {
    let profileID: String
    /// Shared with the Notifications screen it opens, so the row follows a change made there.
    let model: NotificationsSettingsViewModel
    /// Off for previews and snapshots built from a fixed state.
    var loads = true
    let action: () -> Void

    var body: some View {
        OpenCodeListItem(
            title: "push.settings.title",
            subtitle: PushNotificationsText.editRowSubtitle(
                row: model.row(id: profileID),
                isAvailable: model.isAvailable,
                permissionDenied: model.permissionDenied
            ),
            style: .card,
            startDecorator: .icon(.bell, accessibilityLabel: "push.settings.title"),
            accessory: .disclosure,
            action: action
        )
        .accessibilityIdentifier("editServerNotifications")
        .task(id: profileID) {
            guard loads, model.row(id: profileID) == nil || !model.isProbed else { return }
            await model.load(onlyProfileID: profileID)
        }
    }
}
