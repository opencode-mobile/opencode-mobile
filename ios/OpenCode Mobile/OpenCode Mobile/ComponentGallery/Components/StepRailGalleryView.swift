import SwiftUI

struct StepRailGalleryView: View {
    enum Sample: String, CaseIterable, Identifiable {
        case liveTurn = "Live turn"
        case oneRunning = "One running"
        case parallel = "Parallel + child"
        case folded = "Folded, failed"
        case finished = "Finished"
        case declined = "Declined with note"
        case pending = "Pending"
        case failedChild = "Failed child"

        var id: String { rawValue }
    }

    @State private var sample: Sample = .liveTurn
    @State private var tick = 0
    @State private var unfolded = false
    @State private var startMs = Int64(Date().timeIntervalSince1970 * 1000)

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            VStack(alignment: .leading, spacing: 8) {
                Text("State")
                    .font(OpenCodeTypography.button)
                    .foregroundStyle(OpenCodeColors.textStrong)
                OpenCodeChipFlowLayout(spacing: 8, lineSpacing: 8) {
                    ForEach(Sample.allCases) { option in
                        OpenCodeChoiceBadge(
                            label: .verbatim(option.rawValue),
                            selected: sample == option,
                            action: {
                                sample = option
                                unfolded = false
                            }
                        )
                    }
                }
            }

            ForEach(Sample.allCases.filter { $0 == sample }) { current in
                Self.rail(for: current, startMs: startMs, tick: tick, unfolded: unfolded, onFoldTap: { unfolded.toggle() })
                    .task {
                        guard current == .liveTurn else { return }
                        while !Task.isCancelled {
                            try? await Task.sleep(for: .seconds(StepRailGalleryLiveTurn.tickSeconds))
                            tick += 1
                        }
                    }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    @ViewBuilder
    static func rail(
        for sample: Sample,
        startMs: Int64,
        tick: Int = 0,
        unfolded: Bool = false,
        onFoldTap: @escaping () -> Void = {}
    ) -> some View {
        switch sample {
        case .liveTurn:
            let turn = StepRailGalleryLiveTurn.rows(at: tick, startMs: startMs)
            OpenCodeStepRail(steps: turn.steps, isLive: true, thinking: turn.thinking)
        case .oneRunning:
            OpenCodeStepRail(
                steps: [
                    .step(id: "read", title: "SessionChatView.swift", status: .completed),
                    .step(id: "grep", title: "timelineStyle", detail: "14 matches", status: .completed),
                    .step(id: "bash", title: "Running xcodebuild test -scheme OpenCode…", status: .running, startedAtMs: startMs),
                ],
                isLive: true
            )
        case .parallel:
            OpenCodeStepRail(
                steps: [
                    .step(id: "read", title: "Package.swift", status: .completed),
                    .step(id: "edit", title: "Editing TimelineBlocks.swift", status: .running, startedAtMs: startMs - 3_000),
                    .step(id: "grep", title: "Searching stepRail", status: .running, startedAtMs: startMs, isBranch: true),
                    .childSession(
                        id: "child",
                        agent: "explore",
                        description: "Find every timeline caller",
                        status: .running,
                        startedAtMs: startMs - 42_000,
                        detail: "Find every timeline caller · 6 tools so far"
                    ),
                ],
                isLive: true
            )
        case .folded:
            OpenCodeStepRail(
                steps: unfolded
                    ? [
                        .step(id: "1", title: "README.md", status: .completed),
                        .step(id: "2", title: "Ran swift build", detail: "Exited with code 1", status: .failed),
                        .step(id: "3", title: "Thought · 2.1s", status: .completed),
                        .step(id: "4", title: "TimelineBlocks.swift", status: .completed, additions: 18, deletions: 4),
                        .step(id: "5", title: "Ran swift test", detail: "12 passed", status: .completed),
                        .step(id: "6", title: "SessionChatTimeline.swift", status: .completed, additions: 6),
                    ]
                    : [
                        .fold(count: 3, status: .failed),
                        .step(id: "4", title: "TimelineBlocks.swift", status: .completed, additions: 18, deletions: 4),
                        .step(id: "5", title: "Ran swift test", detail: "12 passed", status: .completed),
                        .step(id: "6", title: "SessionChatTimeline.swift", status: .completed, additions: 6),
                    ],
                isLive: true,
                thinking: true,
                onFoldTap: onFoldTap
            )
        case .finished:
            OpenCodeStepRail(
                steps: [
                    .step(id: "1", title: "Thought · 4.0s", status: .completed),
                    .step(id: "2", title: "OpenCodeStepRail.swift", status: .completed, additions: 120),
                    .childSession(
                        id: "child",
                        agent: "review",
                        description: "Standards review of #779",
                        status: .completed,
                        detail: "Standards review of #779"
                    ),
                    .step(id: "3", title: "Ran xcodebuild test", status: .interrupted),
                ]
            )
        case .declined:
            OpenCodeStepRail(
                steps: [
                    .step(
                        id: "1", title: "Ran npm test", detail: "Declined", status: .interrupted,
                        note: "Your note: Run the tests with --watch=false instead"
                    ),
                    .step(id: "2", title: "Thought · 2.1s", status: .completed),
                ]
            )
        case .pending:
            OpenCodeStepRail(
                steps: [
                    .step(id: "1", title: "Package.swift", status: .completed),
                    .step(id: "2", title: "Running npm test", status: .pending, startedAtMs: startMs - 1_000),
                ],
                isLive: true
            )
        case .failedChild:
            OpenCodeStepRail(
                steps: [
                    .step(id: "1", title: "Package.swift", status: .completed),
                    .childSession(
                        id: "child",
                        agent: "explore",
                        status: .failed,
                        startedAtMs: startMs - 18_000,
                        endedAtMs: startMs,
                        detail: "Rate limited"
                    ),
                ]
            )
        }
    }
}

/// A scripted turn that loops: steps start and settle one after another, two
/// run in parallel (the second branches, then rejoins the rail when the first
/// settles), and settled steps fold once there are more than four.
private enum StepRailGalleryLiveTurn {
    static let tickSeconds = 1.0

    private struct ScriptStep {
        let id: String
        let title: String
        let detail: String?
        let start: Int
        let end: Int
    }

    private static let script: [ScriptStep] = [
        ScriptStep(id: "s0", title: "Thought · 1.2s", detail: nil, start: 0, end: 1),
        ScriptStep(id: "s1", title: "SessionChatView.swift", detail: nil, start: 1, end: 3),
        ScriptStep(id: "s2", title: "Searching stepRail", detail: "14 matches", start: 3, end: 5),
        ScriptStep(id: "s3", title: "Editing OpenCodeStepRail.swift", detail: nil, start: 5, end: 8),
        ScriptStep(id: "s4", title: "Running swift build", detail: nil, start: 6, end: 10),
        ScriptStep(id: "s5", title: "Package.swift", detail: nil, start: 10, end: 11),
        ScriptStep(id: "s6", title: "Running swift test", detail: "12 passed", start: 12, end: 15),
        ScriptStep(id: "s7", title: "Thought · 0.8s", detail: nil, start: 15, end: 16),
    ]
    private static let turnEndTick = 16
    private static let loopTicks = 19
    private static let foldThreshold = 4
    private static let foldKeep = 3

    static func rows(at tick: Int, startMs: Int64) -> (steps: [OpenCodeStepRailItem], thinking: Bool) {
        let t = tick % loopTicks
        let tickMs = Int64(tickSeconds * 1000)
        let loopStartMs = startMs + Int64(tick - t) * tickMs
        var previousRunning = false
        let present = script.filter { $0.start <= t }.map { step -> (ScriptStep, Bool, Bool) in
            let running = t < step.end
            defer { previousRunning = running }
            return (step, running, running && previousRunning)
        }
        let settled = present.filter { !$0.1 }
        let foldCount = settled.count > foldThreshold ? settled.count - foldKeep : 0
        let foldedIDs = Set(settled.prefix(foldCount).map(\.0.id))
        var steps: [OpenCodeStepRailItem] = foldCount > 0 ? [.fold(count: foldCount)] : []
        for (step, running, isBranch) in present where !foldedIDs.contains(step.id) {
            steps.append(.step(
                id: step.id,
                title: step.title,
                detail: running ? nil : step.detail,
                status: running ? .running : .completed,
                startedAtMs: loopStartMs + Int64(step.start) * tickMs,
                isBranch: isBranch
            ))
        }
        // The turn ends a tick after its last step settles; the rail then rests until the loop restarts.
        let thinking = t <= turnEndTick && !present.contains { $0.1 }
        return (steps, thinking)
    }
}

#Preview {
    StepRailGalleryView()
        .padding()
        .openCodeTheme()
}
