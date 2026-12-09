import Foundation
import Observation

/// Something outside the app that the system opens: a link or a Settings page.
public nonisolated enum ExternalTarget: Equatable, Sendable {
    /// A web page: `http` and `https` only (`ExternalLinkPolicy.isOpenable`).
    case web(URL)
    /// A link a page hands to the system: `http`, `https`, `mailto` and `tel`.
    case systemLink(URL)
    /// The app's page in Settings.
    case appSettings
    /// The app's notification settings; falls back to its page in Settings.
    case notificationSettings

    public var kind: ExternalOpenFailure.Kind {
        switch self {
        case .web: .web
        case .systemLink: .systemLink
        case .appSettings: .appSettings
        case .notificationSettings: .notificationSettings
        }
    }

    /// The link, for a link target.
    var link: URL? {
        switch self {
        case let .web(url), let .systemLink(url): url
        case .appSettings, .notificationSettings: nil
        }
    }
}

public nonisolated enum ExternalOpenResult: Equatable, Sendable {
    case opened
    /// The system has nothing that opens it. `copyable` is the link, for a link target.
    case noHandler(copyable: String?)
    /// The link policy doesn't allow it; nothing was handed to the system.
    case rejected
}

/// What goes to logs and analytics when an open fails. Identifiers only: it cannot hold the link.
public nonisolated struct ExternalOpenFailure: Equatable, Sendable {
    public enum Kind: String, Sendable, CaseIterable {
        case web
        case systemLink = "system_link"
        case appSettings = "app_settings"
        case notificationSettings = "notification_settings"
    }

    public enum Reason: String, Sendable, CaseIterable {
        case noHandler = "no_handler"
        case rejected
    }

    public static let eventName = "external_open_failed"

    public let kind: Kind
    public let reason: Reason

    public init(kind: Kind, reason: Reason) {
        self.kind = kind
        self.reason = reason
    }

    /// The diagnostic log line.
    public var logLine: String { "\(Self.eventName) kind=\(kind.rawValue) reason=\(reason.rawValue)" }
}

/// What the app tells the user after a failed open. Each app words and shows it its own way.
public nonisolated struct ExternalOpenFeedback: Equatable, Identifiable, Sendable {
    public enum Message: Equatable, Sendable {
        /// No app on the device opens the link.
        case linkUnavailable
        /// Settings didn't open.
        case settingsUnavailable
    }

    public let id: UInt64
    public let message: Message
    /// The link a "Copy link" action copies; nil shows no action.
    public let copyable: String?

    public init(id: UInt64, message: Message, copyable: String?) {
        self.id = id
        self.message = message
        self.copyable = copyable
    }
}

/// The system's own Settings links (`UIApplication.openSettingsURLString` and
/// `openNotificationSettingsURLString`), passed in so this package stays free of UIKit.
public nonisolated struct ExternalSettingsLinks: Equatable, Sendable {
    public let app: String
    public let notifications: String

    public init(app: String, notifications: String) {
        self.app = app
        self.notifications = notifications
    }
}

/// Opens links and Settings pages for feature code, which never calls the system itself.
public protocol ExternalOpening: AnyObject {
    /// Opens `target` and reports how it went. A failure is logged and, unless `quiet`, shown to the
    /// user; `offersCopy: false` leaves "Copy link" out, for a screen that has its own copy button.
    @discardableResult
    func open(_ target: ExternalTarget, quiet: Bool, offersCopy: Bool) async -> ExternalOpenResult
}

public extension ExternalOpening {
    @discardableResult
    func open(_ target: ExternalTarget) async -> ExternalOpenResult {
        await open(target, quiet: false, offersCopy: true)
    }

    /// Opens `target` from a button or link tap, which cannot wait for the result.
    @discardableResult
    func request(_ target: ExternalTarget, quiet: Bool = false, offersCopy: Bool = true) -> Task<ExternalOpenResult, Never> {
        Task { await self.open(target, quiet: quiet, offersCopy: offersCopy) }
    }
}

/// The one place a link or Settings page is handed to the system. It applies the link policy,
/// reports a failure to `onFailure` and keeps the message for the app's host to show.
@Observable
public final class ExternalOpener: ExternalOpening {
    /// The message to show, until `dismissFeedback` clears it.
    public private(set) var feedback: ExternalOpenFeedback?

    @ObservationIgnored private let systemOpen: (URL) async -> Bool
    @ObservationIgnored private let settings: ExternalSettingsLinks
    @ObservationIgnored private let copy: (String) -> Void
    @ObservationIgnored private let onFailure: (ExternalOpenFailure) -> Void
    @ObservationIgnored private var lastFeedbackID: UInt64 = 0

    /// - Parameters:
    ///   - systemOpen: Hands a URL to the system; false when nothing opened it.
    ///   - copy: Puts a link on the clipboard, for "Copy link".
    ///   - onFailure: Logs a failed open.
    public init(
        systemOpen: @escaping (URL) async -> Bool,
        settings: ExternalSettingsLinks,
        copy: @escaping (String) -> Void,
        onFailure: @escaping (ExternalOpenFailure) -> Void
    ) {
        self.systemOpen = systemOpen
        self.settings = settings
        self.copy = copy
        self.onFailure = onFailure
    }

    /// The URLs to try for `target`, in order; nil when the link policy rejects it. An empty list
    /// is a Settings link the system didn't give.
    public nonisolated static func plan(for target: ExternalTarget, settings: ExternalSettingsLinks) -> [URL]? {
        switch target {
        case let .web(url):
            ExternalLinkPolicy.isOpenable(url) ? [url] : nil
        case let .systemLink(url):
            ExternalLinkPolicy.isSystemLink(url) ? [url] : nil
        case .appSettings:
            [settings.app].compactMap(URL.init(string:))
        case .notificationSettings:
            [settings.notifications, settings.app].compactMap(URL.init(string:))
        }
    }

    @discardableResult
    public func open(_ target: ExternalTarget, quiet: Bool, offersCopy: Bool) async -> ExternalOpenResult {
        guard let plan = Self.plan(for: target, settings: settings) else {
            onFailure(ExternalOpenFailure(kind: target.kind, reason: .rejected))
            return .rejected
        }
        for url in plan where await systemOpen(url) {
            return .opened
        }
        onFailure(ExternalOpenFailure(kind: target.kind, reason: .noHandler))
        let link = target.link?.absoluteString
        if !quiet {
            lastFeedbackID += 1
            feedback = ExternalOpenFeedback(
                id: lastFeedbackID,
                message: link == nil ? .settingsUnavailable : .linkUnavailable,
                copyable: offersCopy ? link : nil
            )
        }
        return .noHandler(copyable: link)
    }

    /// "Copy link" on the message with this id.
    public func copyFeedbackLink(_ id: UInt64) {
        guard let feedback, feedback.id == id, let link = feedback.copyable else { return }
        copy(link)
    }

    /// The message with this id is gone from the screen. A newer one stays.
    public func dismissFeedback(_ id: UInt64) {
        guard feedback?.id == id else { return }
        feedback = nil
    }
}
