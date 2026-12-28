import SwiftUI

struct ActivityLineGalleryView: View {
    enum Sample: String, CaseIterable, Identifiable {
        case running = "Running"
        case runningWithAgent = "Running, with agent"
        case finished = "Finished"
        case finishedFailed = "Finished, failed"
        case longFailed = "Long, failed"
        case thought = "Thought"
        case betweenMessages = "Between messages"

        var id: String { rawValue }
    }

    @State private var lastTap: String?
    @State private var startMs = Int64(Date().timeIntervalSince1970 * 1000)

    var body: some View {
        VStack(alignment: .leading, spacing: 20) {
            ForEach(Sample.allCases) { sample in
                VStack(alignment: .leading, spacing: 8) {
                    Text(verbatim: sample.rawValue)
                        .font(OpenCodeTypography.button)
                        .foregroundStyle(OpenCodeColors.textStrong)
                    Self.lines(for: sample, startMs: startMs) { lastTap = $0 }
                }
            }
            Text(verbatim: lastTap ?? "Tap a line to open the activity sheet; tap an agent's line to open its child session.")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textWeaker)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    @ViewBuilder
    static func lines(
        for sample: Sample,
        startMs: Int64,
        onTap: @escaping (String) -> Void = { _ in }
    ) -> some View {
        let openActivity = { onTap("Line tapped: opens the activity sheet") }
        switch sample {
        case .running:
            line("Running ./gradlew test", .running(startedAtMs: startMs - 4_000), openActivity)
        case .runningWithAgent:
            OpenCodeActivityLineStack {
                OpenCodeActivityLine(
                    text: "Editing InvoiceTotals.kt",
                    state: .running(startedAtMs: startMs - 2_000),
                    onTap: openActivity
                )
                OpenCodeActivityLine(
                    text: "Explore: Searching roundTotal",
                    state: .running(startedAtMs: startMs - 9_000),
                    destination: .childSession,
                    onTap: { onTap("Agent line tapped: opens its child session") }
                )
            }
        case .finished:
            line("Edited 2 files \u{00B7} Ran 2 commands", .finished(failedCount: 0), openActivity)
        case .finishedFailed:
            line("Edited 2 files \u{00B7} Ran 2 commands", .finished(failedCount: 1), openActivity)
        case .longFailed:
            line(
                "Edited 2 files \u{00B7} Ran 2 commands \u{00B7} Used Explore \u{00B7} Read orders.json \u{00B7} Searched roundTotal",
                .finished(failedCount: 1),
                openActivity
            )
        case .thought:
            line("Thought", .finished(failedCount: 0), openActivity)
        case .betweenMessages:
            VStack(alignment: .leading, spacing: 8) {
                message("Found it. Each line is rounded before tax is added, so the cents drift.")
                line("Edited 2 files \u{00B7} Ran 2 commands", .finished(failedCount: 0), openActivity)
                message("Totals are now rounded once, after tax. All 148 tests pass.")
            }
        }
    }

    private static func line(
        _ text: String,
        _ state: OpenCodeActivityLineState,
        _ onTap: @escaping () -> Void
    ) -> some View {
        OpenCodeActivityLineStack {
            OpenCodeActivityLine(text: text, state: state, onTap: onTap)
        }
    }

    private static func message(_ text: String) -> some View {
        Text(verbatim: text)
            .openCodeFont(.body)
            .foregroundStyle(OpenCodeColors.textStrong)
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}

#Preview {
    ActivityLineGalleryView()
        .padding()
        .openCodeTheme()
}
