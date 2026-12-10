import SwiftUI
import UIKit

extension ExternalOpener {
    /// The app's opener. Views read it from `\.externalOpener`; its default is this one, so content
    /// that doesn't inherit the environment (bottom sheets, timeline cells) reaches it too.
    static let app = ExternalOpener(
        systemOpen: { await UIApplication.shared.open($0) },
        settings: ExternalSettingsLinks(
            app: UIApplication.openSettingsURLString,
            notifications: UIApplication.openNotificationSettingsURLString
        ),
        copy: { UIPasteboard.general.string = $0 },
        onFailure: { failure in
            DiagnosticLog.warning(.external, failure.logLine)
            ProductAnalytics.logExternalOpenFailed(failure)
        }
    )
}

private struct ExternalOpenerKey: EnvironmentKey {
    static var defaultValue: any ExternalOpening { ExternalOpener.app }
}

extension EnvironmentValues {
    /// Opens links and Settings pages. Feature code uses this and never calls the system itself.
    var externalOpener: any ExternalOpening {
        get { self[ExternalOpenerKey.self] }
        set { self[ExternalOpenerKey.self] = newValue }
    }
}

extension ExternalOpenFeedback {
    /// The snackbar for a failed open.
    var snackbarMessage: OpenCodeSnackbarMessage {
        let text: String
        switch message {
        case .linkUnavailable:
            text = String(localized: "external_open.no_handler_link")
        case .settingsUnavailable:
            text = String(localized: "external_open.settings_failed")
        }
        return OpenCodeSnackbarMessage(
            text: text,
            actionLabel: copyable == nil ? nil : String(localized: "external_open.copy_link"),
            id: id
        )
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
    /// its failure message.
    func externalOpener(_ opener: ExternalOpener) -> some View {
        environment(\.externalOpener, opener)
            .environment(\.openURL, opener.openURLAction)
            .externalOpenFeedbackHost(opener, placement: .root)
    }

    /// Shows `opener`'s failure message over this view. A bottom sheet covers the root's host, so
    /// the sheet has its own.
    /// `bottomInset` lifts the message where this view ignores the safe area.
    func externalOpenFeedbackHost(
        _ opener: ExternalOpener,
        placement: ExternalOpenFeedbackPlacement,
        bottomInset: CGFloat = 0
    ) -> some View {
        modifier(ExternalOpenFeedbackHost(opener: opener, placement: placement, bottomInset: bottomInset))
    }
}

enum ExternalOpenFeedbackPlacement {
    /// Under any window overlay: hidden while one is up, which shows the message itself.
    case root
    /// Inside a window overlay.
    case overlay

    func shows(overlayPresented: Bool) -> Bool {
        switch self {
        case .root: !overlayPresented
        case .overlay: true
        }
    }
}

private struct ExternalOpenFeedbackHost: ViewModifier {
    let opener: ExternalOpener
    let placement: ExternalOpenFeedbackPlacement
    let bottomInset: CGFloat

    func body(content: Content) -> some View {
        let shown = placement.shows(overlayPresented: OpenCodeWindowOverlayRegistry.shared.hasOverlay)
            ? opener.feedback
            : nil
        content.overlay {
            OpenCodeSnackbarHost(
                message: shown?.snackbarMessage,
                onDismissed: { if let shown { opener.dismissFeedback(shown.id) } },
                onAction: { opener.copyFeedbackLink($0.id) }
            )
            .padding(.bottom, bottomInset)
        }
    }
}
