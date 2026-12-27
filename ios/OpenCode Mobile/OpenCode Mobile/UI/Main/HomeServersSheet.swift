import SwiftUI

/// List rows carry a 16pt inset of their own; this brings their content to the sheet's 20pt edge,
/// in line with the title.
private let serversSheetRowInset: CGFloat = 4
/// The sheet insets its pinned part by 20pt, so rows there step back out by the row's own inset.
private let serversSheetPinnedRowOutset: CGFloat = -16
private let serversSheetCheckSize: CGFloat = 18

/// Body of Home's Servers sheet: every saved server in one list, the current one first and checked.
struct HomeServersSheetContent: View {
    let servers: HomeServersChrome
    /// The current server rejected the saved sign-in: its row says so and offers Re-pair.
    let signInFailed: Bool
    let badge: (ConnectionProfile) -> BadgeIdentity
    let onSelectActive: () -> Void
    let onSwitch: (ConnectionProfile) -> Void
    let onRepair: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            if let active = servers.active {
                OpenCodeListItem(
                    title: .verbatim(active.displayName),
                    subtitle: host(active),
                    status: signInFailed
                        ? ConnectionProfileListMeta.status(active, isActive: true, signInFailed: true)
                        : nil,
                    subtitleTruncation: .middle,
                    startDecorator: .badge(badge(active)),
                    action: onSelectActive,
                    trailing: {
                        OpenCodeIconImage(icon: .check, size: serversSheetCheckSize)
                            .foregroundStyle(OpenCodeColors.interactive)
                            .accessibilityHidden(true)
                    },
                    footer: signInFailed ? AnyView(repairFooter) : nil
                )
                .accessibilityAddTraits(.isSelected)
            }
            ForEach(servers.others, id: \.id) { profile in
                OpenCodeListItem(
                    title: .verbatim(profile.displayName),
                    subtitle: host(profile),
                    subtitleTruncation: .middle,
                    startDecorator: .badge(badge(profile)),
                    action: { onSwitch(profile) }
                )
            }
        }
        .padding(.horizontal, serversSheetRowInset)
    }

    private func host(_ profile: ConnectionProfile) -> OpenCodeText {
        .verbatim(ConnectionProfileIdentity.hostLabel(profile.baseURL))
    }

    private var repairFooter: some View {
        HStack(alignment: .center, spacing: 12) {
            Text("home.servers_sheet.sign_in_failed_hint")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textBase)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 0)
            OpenCodeButton(variant: .compactText(title: "home.servers_sheet.repair"), action: onRepair)
                .accessibilityIdentifier("homeServersRepair")
        }
    }
}

/// Pinned under the list, so both stay in reach however many servers are saved.
struct HomeServersSheetActions: View {
    let onAdd: () -> Void
    let onManage: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            Rectangle()
                .fill(OpenCodeColors.borderWeakerBase)
                .frame(height: 1)
                .padding(.bottom, 8)
            Group {
                OpenCodeListItem(
                    title: "servers.add",
                    startDecorator: .iconCircle(.add),
                    action: onAdd
                )
                OpenCodeListItem(
                    title: "home.servers_sheet.manage",
                    startDecorator: .iconCircle(.settings),
                    accessory: .disclosure,
                    action: onManage
                )
            }
            .padding(.horizontal, serversSheetPinnedRowOutset)
        }
    }
}
