import SwiftUI

/// Lines the health up with the row's title: the 32pt badge and the 12pt gap after it.
private let quickFooterTitleInset: CGFloat = 44
/// The list item's own padding around a footer, taken into the tap target.
private let quickFooterTapOutset: CGFloat = 12
/// Closes up the row's own bottom padding, so the line reads as part of the row above it.
private let quickFooterRowOverlap: CGFloat = 8

/// The active server's health under its row on Servers, such as
/// "Live · 236 ms · 28 reconnects in 24 h". Tapping it opens Server Health.
struct ServerHealthQuickFooter: View {
    let quickView: ServerHealthQuickView
    let onOpen: () -> Void

    var body: some View {
        Button(action: onOpen) {
            HStack(spacing: 6) {
                ServerHealthStatusDot(state: quickView.state)
                line
                    .font(OpenCodeTypography.caption.monospacedDigit())
                    .lineLimit(2)
                    .frame(maxWidth: .infinity, alignment: .leading)
                OpenCodeIconImage(icon: .chevronRight, size: 18)
                    .foregroundStyle(OpenCodeColors.textBase)
            }
            .padding(.leading, quickFooterTitleInset)
            .frame(minHeight: 20)
            .padding(.vertical, quickFooterTapOutset)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .padding(.vertical, -quickFooterTapOutset)
        .padding(.top, -quickFooterRowOverlap)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text("server_health.open_details"))
        .accessibilityValue(Text(verbatim: ([ServerHealthText.status(quickView.state).resolved] + details).joined(separator: ", ")))
        .accessibilityAddTraits(.isButton)
        .accessibilityIdentifier("serverHealthQuickView")
    }

    private var line: Text {
        let status = Text(openCode: ServerHealthText.status(quickView.state))
            .fontWeight(.semibold)
            .foregroundColor(ServerHealthText.statusColor(quickView.state))
        return details.reduce(status) { line, detail in
            line + Text(verbatim: " · \(detail)").foregroundColor(OpenCodeColors.textBase)
        }
    }

    private var details: [String] {
        [quickView.currentPingMs.map(ServerHealthFormat.milliseconds), quickView.reconnectsLabel?.resolved].compactMap { $0 }
    }
}

extension ServerHealthQuickView {
    /// Such as "28 reconnects in 24 h".
    var reconnectsLabel: OpenCodeText? {
        reconnects.map { count in
            OpenCodeText(LocalizedStringResource(
                "server_health.quick_view_reconnects",
                defaultValue: "\(count) reconnects in 24 h"
            ))
        }
    }
}
