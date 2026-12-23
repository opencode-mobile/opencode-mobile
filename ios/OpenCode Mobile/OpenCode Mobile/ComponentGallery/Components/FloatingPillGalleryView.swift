import SwiftUI

struct FloatingPillGalleryView: View {
    @State private var log = "Tap a pill"
    @State private var turnDone = false

    private static let layouts: [(title: String, layout: OpenCodeFloatingPillLayout)] = [
        ("Icon + label", .iconLabel(icon: .callSplit, label: "+128 −14")),
        ("Icon only", .iconOnly(icon: .arrowDownward, accessibilityLabel: "Scroll to end")),
        ("Live counter", .counter(label: "1 subagent · 2 shells")),
        ("Live counter, waiting item", .counter(label: "general needs input · 2 running", waiting: true)),
        ("Label + close", .closable(label: "Request failed")),
        ("Icon + label + close", .closable(label: "Try dictation", icon: .mic)),
        ("Label only", .label("+3")),
        ("Summary (round, count badge)", .summary(count: 3)),
        ("Progress ring", .progress(label: "Speech model 26%", fraction: 0.26)),
        ("Progress ring, no known end", .progress(label: "Setting up…", fraction: nil)),
    ]

    var body: some View {
        VStack(alignment: .leading, spacing: 20) {
            Text("Every layout in every state, then compact. Needs attention adds an amber ring; a waiting counter swaps its working indicator for a pulsing dot; done shows a check.")
                .font(OpenCodeTypography.bodySecondary)
                .foregroundStyle(OpenCodeColors.textBase)
                .fixedSize(horizontal: false, vertical: true)

            ForEach(Self.layouts, id: \.title) { entry in
                VStack(alignment: .leading, spacing: 10) {
                    Text(entry.title)
                        .font(OpenCodeTypography.heading)
                        .foregroundStyle(OpenCodeColors.textStrong)
                    ForEach(OpenCodeFloatingPillState.allCases, id: \.self) { state in
                        HStack(spacing: 12) {
                            Text(state.spokenName)
                                .font(OpenCodeTypography.caption)
                                .foregroundStyle(OpenCodeColors.textWeak)
                                .frame(width: 104, alignment: .leading)
                            OpenCodeFloatingPill(
                                layout: entry.layout,
                                state: state,
                                action: { log = "Tapped \(entry.layout.label), \(state.spokenName)" },
                                onClose: { log = "Dismissed \(entry.layout.label)" }
                            )
                        }
                    }
                }
            }

            VStack(alignment: .leading, spacing: 10) {
                Text("Compact (keyboard up)")
                    .font(OpenCodeTypography.heading)
                    .foregroundStyle(OpenCodeColors.textStrong)
                Text("Each layout above, left to right, shrunk to its mark. Layouts without one show a dot in the state's colour.")
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
                    .fixedSize(horizontal: false, vertical: true)
                ForEach(OpenCodeFloatingPillState.allCases, id: \.self) { state in
                    HStack(spacing: 12) {
                        Text(state.spokenName)
                            .font(OpenCodeTypography.caption)
                            .foregroundStyle(OpenCodeColors.textWeak)
                            .frame(width: 96, alignment: .leading)
                        HStack(spacing: 6) {
                            ForEach(Self.layouts, id: \.title) { entry in
                                OpenCodeFloatingPill(
                                    layout: entry.layout,
                                    state: state,
                                    compact: true,
                                    action: { log = "Tapped compact \(entry.layout.label), \(state.spokenName)" }
                                )
                            }
                        }
                    }
                }
            }

            VStack(alignment: .leading, spacing: 10) {
                Text("Turn status")
                    .font(OpenCodeTypography.heading)
                    .foregroundStyle(OpenCodeColors.textStrong)
                Text("One pill for the whole turn. The working indicator's dots fade into the check; attention and failed never fold.")
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
                // The indicator drawn large, so its dots can be checked by eye.
                HStack(spacing: 40) {
                    OpenCodeBinaryIndicator(
                        color: OpenCodeColors.textBase,
                        checkColor: OpenCodeColors.textStrong,
                        done: turnDone,
                        size: 48
                    )
                    OpenCodeBinaryIndicator(color: OpenCodeColors.textBase, size: 48)
                }
                .accessibilityIdentifier("galleryBinaryIndicator")
                HStack(spacing: 8) {
                    OpenCodeTurnStatusPill(phase: turnDone ? .done : .working(label: "Working"))
                    OpenCodeTurnStatusPill(phase: turnDone ? .done : .working(label: "Working"), compact: true)
                }
                Button(turnDone ? "Back to Working" : "Finish turn") { turnDone.toggle() }
                    .font(OpenCodeTypography.button)
                OpenCodeTurnStatusPill(
                    phase: .attention(label: "Review permission", mark: .arrowUp),
                    action: { log = "Tapped Review permission" }
                )
                OpenCodeTurnStatusPill(
                    phase: .attention(label: "Answer question", mark: .arrowUp),
                    action: { log = "Tapped Answer question" }
                )
                OpenCodeTurnStatusPill(phase: .attention(label: "Waiting for you", mark: .pulsingDot))
                OpenCodeTurnStatusPill(
                    phase: .attention(label: "general needs input", mark: .pulsingDot),
                    action: { log = "Tapped general needs input" }
                )
                OpenCodeTurnStatusPill(phase: .working(label: "Retrying"))
                OpenCodeTurnStatusPill(phase: .working(label: "Compacting…"))
                OpenCodeTurnStatusPill(phase: .working(label: "Sending 40%"))
                OpenCodeTurnStatusPill(
                    phase: .failed(label: "Request failed"),
                    action: { log = "Tapped Request failed" },
                    onClose: { log = "Closed Request failed" }
                )
            }

            Text(log)
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

#Preview {
    ScrollView {
        FloatingPillGalleryView()
            .padding()
    }
    .openCodeTheme()
}
