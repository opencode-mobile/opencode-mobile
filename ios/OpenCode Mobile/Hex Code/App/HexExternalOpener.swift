import OpenCodeKit
import os
import SwiftUI
import UIKit

extension ExternalOpener {
    /// Hex Code's opener. Views read it from `\.externalOpener`; the in-app browser's model, which
    /// is no view, takes it as its default.
    static let hex = ExternalOpener(
        systemOpen: { await UIApplication.shared.open($0) },
        settings: ExternalSettingsLinks(
            app: UIApplication.openSettingsURLString,
            notifications: UIApplication.openNotificationSettingsURLString
        ),
        copy: { UIPasteboard.general.string = $0 },
        // The kind and the reason only, never the link.
        onFailure: { failure in HexLog.links.warning("\(failure.logLine, privacy: .public)") }
    )
}

private struct ExternalOpenerKey: EnvironmentKey {
    static var defaultValue: any ExternalOpening { ExternalOpener.hex }
}

extension EnvironmentValues {
    /// Opens links and Settings pages. Feature code uses this and never calls the system itself.
    var externalOpener: any ExternalOpening {
        get { self[ExternalOpenerKey.self] }
        set { self[ExternalOpenerKey.self] = newValue }
    }
}

extension ExternalOpenFeedback {
    /// The notice for a failed open. Its title is one line, so it is shorter than OpenCode Mobile's.
    var toast: HexToastItem {
        let title: String
        switch message {
        case .linkUnavailable:
            title = String(localized: "external.no_handler_link", defaultValue: "No app can open this link")
        case .settingsUnavailable:
            title = String(localized: "external.settings_failed", defaultValue: "Couldn't open Settings")
        }
        let action = copyable.map { _ in
            HexToastItem.Action(title: String(localized: "external.copy_link", defaultValue: "Copy link"))
        }
        // Long enough to read and reach the button.
        return HexToastItem(tone: .info, title: title, action: action, duration: action == nil ? 4 : 8)
    }
}

extension ExternalOpener {
    /// What `\.openURL` runs under `.externalOpener(_:)`: a web link through the opener.
    var openURLAction: OpenURLAction {
        OpenURLAction { [self] url in
            request(.web(url))
            return .handled
        }
    }
}

extension View {
    /// Root of the app: gives `opener` to the views below, sends `\.openURL` through it and shows
    /// its failure notice.
    func externalOpener(_ opener: ExternalOpener) -> some View {
        environment(\.externalOpener, opener)
            .environment(\.openURL, opener.openURLAction)
            .externalOpenFeedbackHost(opener)
    }

    /// Shows `opener`'s failure notice over this view, `top` pt under the safe area. A sheet or
    /// cover that opens links has its own: it covers the root's.
    func externalOpenFeedbackHost(_ opener: ExternalOpener, top: CGFloat = HexTopBarMetrics.pageToastTop) -> some View {
        modifier(ExternalOpenFeedbackHost(opener: opener, top: top))
    }
}

private struct ExternalOpenFeedbackHost: ViewModifier {
    let opener: ExternalOpener
    let top: CGFloat
    @State private var toasts = HexToaster()

    func body(content: Content) -> some View {
        content
            .hexToastHost(toasts, top: top)
            .onChange(of: opener.feedback, initial: true) { _, feedback in
                guard let feedback else { return toasts.dismiss() }
                toasts.show(feedback.toast) { opener.copyFeedbackLink(feedback.id) }
            }
            // The notice timed out or its action ran: the message is done on every host.
            .onChange(of: toasts.current == nil) { _, hidden in
                if hidden, let feedback = opener.feedback { opener.dismissFeedback(feedback.id) }
            }
    }
}
