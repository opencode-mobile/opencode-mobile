import SwiftUI

/// Whether an Activity Line names the step running now or says what the run did.
enum OpenCodeActivityLineState: Equatable, Sendable {
    /// Shimmering text with live elapsed time from `startedAtMs`.
    case running(startedAtMs: Int64?)
    /// Still text; `failedCount` above 0 adds a muted "1 failed" that never truncates.
    case finished(failedCount: Int)
}

/// What a tap on an Activity Line opens, for the accessibility hint.
enum OpenCodeActivityLineDestination: Equatable, Sendable {
    case activity
    case childSession
}

/// Activity Line (#1403): a run of an agent's steps as one muted, tappable line of text with a
/// chevron, for the Minimal timeline. Long text truncates; the elapsed time, "1 failed" and the
/// chevron stay. The row is a full tap target but takes up less height in the layout
/// (`OpenCodeActivityLineStack`), so it reads as text between messages.
struct OpenCodeActivityLine: View {
    let text: String
    let state: OpenCodeActivityLineState
    var destination: OpenCodeActivityLineDestination = .activity
    let onTap: () -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.openCodeTextScale) private var textScale

    var body: some View {
        Button(action: onTap) {
            HStack(spacing: ActivityLineMetrics.spacing) {
                label
                trailing
                OpenCodeActivityChevron(placement: .line)
            }
            .frame(maxWidth: .infinity, minHeight: ActivityLineMetrics.tapHeight, alignment: .leading)
            .contentShape(Rectangle())
        }
        .buttonStyle(ActivityLinePressStyle())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(accessibilityLabel)
        .accessibilityHint(hint)
        .accessibilityAddTraits(.isButton)
        .openCodeKeyboardFocusable(.insetRoundedRectangle(cornerRadius: OpenCodeRadius.small), activate: onTap)
    }

    private var isRunning: Bool {
        if case .running = state { return true }
        return false
    }

    @ViewBuilder
    private var label: some View {
        let font = OpenCodeTypography.Style.bodySecondary.font(scale: textScale)
        if isRunning, !reduceMotion {
            OpenCodeRunningShimmerText(text: text, font: font, emphasis: .card)
        } else {
            Text(text)
                .font(font)
                .foregroundStyle(OpenCodeColors.textBase)
                .lineLimit(1)
                .truncationMode(.tail)
        }
    }

    @ViewBuilder
    private var trailing: some View {
        switch state {
        case .running(let startedAtMs):
            if let startedAtMs {
                OpenCodeLiveElapsedText(startedAtMs: startedAtMs, emphasis: .card)
            }
        case .finished(let failedCount):
            if failedCount > 0 {
                Text(verbatim: "\u{00B7} " + Self.failedText(failedCount))
                    .openCodeFont(.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textBase)
                    .lineLimit(1)
                    .fixedSize()
                    .padding(.leading, ActivityLineMetrics.separatorInset)
            }
        }
    }

    private var accessibilityLabel: String {
        switch state {
        case .running(let startedAtMs):
            guard let startedAtMs else { return text }
            let elapsed = OpenCodeStepRailElapsed.format(
                startedAtMs: startedAtMs,
                endMs: OpenCodeStepRailElapsed.nowMs(Date())
            )
            return "\(text), \(elapsed)"
        case .finished(let failedCount):
            return failedCount > 0 ? "\(text), \(Self.failedText(failedCount))" : text
        }
    }

    private var hint: Text {
        switch destination {
        case .activity: Text("component.activity_card.opens_activity_hint")
        case .childSession: Text("component.activity_card.opens_child_session_hint")
        }
    }

    /// "1 failed" / "3 failed".
    static func failedText(_ count: Int) -> String {
        String(localized: LocalizedStringResource("component.activity_line.failed_count", defaultValue: "\(count) failed"))
    }
}

/// The lines of one run, one under the other. Each keeps its full tap target; the space above and
/// below overlaps the gap to the neighbouring messages instead of adding to it.
struct OpenCodeActivityLineStack<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 0) { content }
            .padding(.vertical, -ActivityLineMetrics.verticalBleed)
    }
}

private enum ActivityLineMetrics {
    static let spacing: CGFloat = 6
    /// Pulls "· 1 failed" in to a word space, so it reads as the summary's last part.
    static let separatorInset: CGFloat = -2
    static let tapHeight: CGFloat = 44
    /// The gap between blocks of a message, so the tap target reaches the neighbours, not into them.
    static let verticalBleed: CGFloat = 8
    /// How far the press highlight extends past the text on each side.
    static let pressBleed: CGFloat = 8
    static let pressFadeOut: Double = 0.15
}

private struct ActivityLinePressStyle: ButtonStyle {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .background {
                RoundedRectangle(cornerRadius: OpenCodeRadius.small, style: .continuous)
                    .fill(OpenCodeColors.surfaceBaseHover)
                    .padding(.horizontal, -ActivityLineMetrics.pressBleed)
                    .opacity(configuration.isPressed ? 1 : 0)
            }
            .animation(
                reduceMotion || configuration.isPressed ? nil : .easeOut(duration: ActivityLineMetrics.pressFadeOut),
                value: configuration.isPressed
            )
    }
}

#if DEBUG
#Preview("Activity Line") {
    let now = Int64(Date().timeIntervalSince1970 * 1000)
    VStack(alignment: .leading, spacing: 16) {
        OpenCodeActivityLineStack {
            OpenCodeActivityLine(text: "Running ./gradlew test", state: .running(startedAtMs: now - 4_000)) {}
            OpenCodeActivityLine(
                text: "Explore: checking other callers",
                state: .running(startedAtMs: now - 9_000),
                destination: .childSession
            ) {}
        }
        OpenCodeActivityLineStack {
            OpenCodeActivityLine(
                text: "Edited 2 files \u{00B7} Ran 2 commands \u{00B7} Used Explore \u{00B7} Read orders.json",
                state: .finished(failedCount: 1)
            ) {}
        }
    }
    .padding()
    .openCodeTheme()
}
#endif
