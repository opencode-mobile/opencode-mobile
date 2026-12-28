import Observation
import SwiftUI

/// What a quiet status draws: always a dot, and a line of text only while `showsText`.
struct OpenCodeQuietConnectionStatus: Equatable {
    var dot: OpenCodeSessionConnectionStatus
    /// Status named by the text; kept while the text fades out.
    var text: OpenCodeSessionConnectionStatus
    var showsText = false
}

/// Turns the reported connection status into the calmer one on screen.
@Observable
final class OpenCodeQuietConnectionStatusState {
    /// How long a connection attempt shows only its dot, so a quick reconnect moves nothing.
    static let connectingDelay: Duration = .seconds(2)
    /// How long a problem has to last before it shows. Coming back to the foreground can report
    /// the stopped stream as offline for a moment before it starts again.
    static let problemDelay: Duration = .milliseconds(300)
    /// Once the status text is up it stays at least this long, so it never flashes.
    static let minimumTextDuration: Duration = .milliseconds(800)

    private(set) var displayed: OpenCodeQuietConnectionStatus

    @ObservationIgnored private var textShownAt: ContinuousClock.Instant?
    @ObservationIgnored private let now: () -> ContinuousClock.Instant
    @ObservationIgnored private let sleep: (Duration) async throws -> Void

    init(
        initial: OpenCodeSessionConnectionStatus,
        now: @escaping () -> ContinuousClock.Instant = { .now },
        sleep: @escaping (Duration) async throws -> Void = { try await Task.sleep(for: $0) }
    ) {
        displayed = OpenCodeQuietConnectionStatus(dot: initial, text: initial)
        self.now = now
        self.sleep = sleep
    }

    /// Moves the display to `status`; cancel it when a newer status arrives.
    func show(_ status: OpenCodeSessionConnectionStatus) async throws {
        switch status {
        case .live:
            if let textShownAt {
                try await sleep(Self.minimumTextDuration - textShownAt.duration(to: now()))
            }
            textShownAt = nil
            displayed.dot = status
            displayed.showsText = false
        case .connecting:
            if !displayed.showsText {
                displayed.dot = status
                try await sleep(Self.connectingDelay)
            }
            showText(status)
        case .offline, .authFailed:
            try await sleep(Self.problemDelay)
            showText(status)
        }
    }

    private func showText(_ status: OpenCodeSessionConnectionStatus) {
        if !displayed.showsText { textShownAt = now() }
        displayed = OpenCodeQuietConnectionStatus(dot: status, text: status, showsText: true)
    }
}

/// Title, dot and chevron on one line, with the status text under them only while it is needed.
struct OpenCodeTopBarQuietTitle: View {
    let title: OpenCodeText
    let status: OpenCodeSessionConnectionStatus
    let minHeight: CGFloat
    let onTitleClick: (() -> Void)?
    let titleMenuExpanded: Bool

    @State private var quiet: OpenCodeQuietConnectionStatusState
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.locale) private var locale

    init(
        title: OpenCodeText,
        status: OpenCodeSessionConnectionStatus,
        minHeight: CGFloat,
        onTitleClick: (() -> Void)?,
        titleMenuExpanded: Bool
    ) {
        self.title = title
        self.status = status
        self.minHeight = minHeight
        self.onTitleClick = onTitleClick
        self.titleMenuExpanded = titleMenuExpanded
        _quiet = State(initialValue: OpenCodeQuietConnectionStatusState(initial: status))
    }

    var body: some View {
        Group {
            if let onTitleClick {
                Button(action: onTitleClick) { content }
                    .buttonStyle(.plain)
                    .openCodeKeyboardFocusable(
                        .roundedRectangle(cornerRadius: OpenCodeRadius.small),
                        activate: onTitleClick
                    )
            } else {
                content.accessibilityElement(children: .ignore)
            }
        }
        .accessibilityLabel("\(title.resolved), \(String(localized: quiet.displayed.dot.accessibilityLabel))")
        .accessibilityIdentifier("liveUpdatesStatus")
        .task(id: status) {
            // Throws only when a newer status cancels it.
            try? await quiet.show(status)
        }
    }

    private var content: some View {
        ZStack(alignment: .leading) {
            // Both lines always have their room, so the content below never moves, at any text size.
            VStack(spacing: 0) {
                Text(verbatim: " ").font(OpenCodeTypography.title)
                Text(verbatim: " ").font(OpenCodeTypography.caption)
            }
            .hidden()
            .accessibilityHidden(true)
            lines
        }
        .frame(minHeight: minHeight)
        .contentShape(Rectangle())
    }

    private var lines: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 6) {
                Text(openCode: title)
                    .font(OpenCodeTypography.title)
                    .foregroundStyle(OpenCodeColors.textStrong)
                    .lineLimit(1)
                    .truncationMode(.tail)
                Circle()
                    .fill(quiet.displayed.dot.dotColor)
                    .frame(width: 7, height: 7)
                if onTitleClick != nil {
                    OpenCodeTopBarTitleChevron(expanded: titleMenuExpanded, tint: OpenCodeColors.textStrong)
                }
            }
            if quiet.displayed.showsText {
                Text(statusText)
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textBase)
                    .lineLimit(1)
                    .transition(
                        .asymmetric(
                            insertion: .opacity.animation(.easeOut(duration: 0.16).delay(0.08)),
                            removal: .opacity.animation(.easeOut(duration: 0.08))
                        )
                    )
            }
        }
        .animation(reduceMotion ? nil : .easeInOut(duration: 0.22), value: quiet.displayed)
    }

    /// The shared lowercase status word, starting a line of its own here.
    private var statusText: String {
        let word = String(localized: quiet.displayed.text.label)
        return word.prefix(1).uppercased(with: locale) + word.dropFirst()
    }
}

/// Points up while the title's menu is open.
struct OpenCodeTopBarTitleChevron: View {
    let expanded: Bool
    let tint: Color

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        OpenCodeIconImage(icon: .keyboardArrowDown, size: 18)
            .foregroundStyle(tint)
            .fixedSize()
            .rotationEffect(.degrees(expanded ? 180 : 0))
            .animation(reduceMotion ? nil : .easeInOut(duration: 0.22), value: expanded)
            .accessibilityHidden(true)
    }
}
