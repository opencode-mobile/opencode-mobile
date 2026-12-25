import DesignSystemKit
import SwiftUI

/// Pages of the `feedback` group, by catalogue id.
enum FeedbackPages {
    static let pages: [String: SpecimenPage] = [
        "spinner": SpecimenPage { SpinnerSpecimens() },
        "progressBar": SpecimenPage { ProgressBarSpecimens() },
        "progressRing": SpecimenPage { ProgressRingSpecimens() },
        "inlineNotice": SpecimenPage { InlineNoticeSpecimens() },
        "banner": SpecimenPage { BannerSpecimens() },
        "snackbar": SpecimenPage { SnackbarSpecimens() },
        "emptyState": SpecimenPage { EmptyStateSpecimens() },
        "statusLabel": SpecimenPage { StatusLabelSpecimens() },
    ]

    /// This group's part of the Compare overview.
    static let overview: SpecimenPage? = SpecimenPage { FeedbackOverview() }
}

private struct FeedbackOverview: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        HStack(spacing: theme.space.md) {
            DSSpinner(size: .large)
            DSText("Finding a route", role: .label)
        }
        DSProgressBar(value: 0.64, accessibilityLabel: "Upload")
        DSInlineNotice(title: "Storage is almost full", body: "Remove old files to keep saving.", tone: .warning)
        DSSnackbar("Moved to the archive", action: .button, actionLabel: "Undo")
        SpecimenFlow {
            DSStatusLabel("Connected", tone: .success)
            DSStatusLabel("Connecting", tone: .working)
        }
    }
}

private struct SpinnerSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Size") {
            SpecimenFlow {
                ForEach(DSSpinner.Size.allCases, id: \.self) { size in
                    Specimen(size.rawValue) { DSSpinner(size: size) }
                }
            }
        }
        SpecimenSection("Tone") {
            SpecimenFlow {
                ForEach(DSSpinner.Tone.allCases, id: \.self) { tone in
                    Specimen(tone.rawValue) {
                        DSSpinner(size: .large, tone: tone)
                            .padding(theme.space.sm)
                            .dsBox(DSBox(theme.fill(tone == .inverse ? .inverse : .ghost), radius: theme.shape.sm))
                    }
                }
            }
        }
        SpecimenSection("Every kind a style can pick") {
            SpecimenFlow {
                ForEach(DSSpinnerConfiguration.Kind.allCases, id: \.self) { kind in
                    Specimen(kind.rawValue) {
                        DSSpinner(size: .large)
                            .environment(\.dsTheme, theme.overriding("spinner", ["kind": kind.rawValue, "renderer": ""]))
                    }
                }
                Specimen("slab.spinner") {
                    DSSpinner(size: .large).environment(\.dsTheme, theme.overriding("spinner", ["renderer": "slab.spinner"]))
                }
            }
        }
    }
}

private struct ProgressBarSpecimens: View {
    @State private var value = 0.4

    var body: some View {
        SpecimenSection("Kind") {
            Specimen("determinate") { DSProgressBar(value: 0.64, accessibilityLabel: "Upload") }
            Specimen("indeterminate") { DSProgressBar(kind: .indeterminate, accessibilityLabel: "Upload") }
        }
        SpecimenSection("Tone") {
            ForEach(DSProgressBar.Tone.allCases, id: \.self) { tone in
                Specimen(tone.rawValue) { DSProgressBar(value: 0.64, tone: tone, accessibilityLabel: "Upload") }
            }
        }
        SpecimenSection("States") {
            Specimen("running") { DSProgressBar(value: 0.64, accessibilityLabel: "Upload") }
            Specimen("complete") { DSProgressBar(value: 0.64, isComplete: true, accessibilityLabel: "Upload") }
        }
        SpecimenSection("Value") {
            ForEach([0, 0.08, 0.5, 1], id: \.self) { value in
                Specimen(value.formatted(.percent)) { DSProgressBar(value: value, accessibilityLabel: "Upload") }
            }
        }
        SpecimenSection("Try it") {
            DSProgressBar(value: value, accessibilityLabel: "Upload")
            DSButton("Move on", emphasis: .secondary, size: .compact) { value = value >= 1 ? 0 : min(1, value + 0.2) }
        }
    }
}

private struct ProgressRingSpecimens: View {
    var body: some View {
        SpecimenSection("Size") {
            SpecimenFlow {
                ForEach(DSProgressRing.Size.allCases, id: \.self) { size in
                    Specimen(size.rawValue) { DSProgressRing(value: 0.64, label: "Synced", size: size) }
                }
            }
        }
        SpecimenSection("Complete") {
            SpecimenFlow {
                ForEach(DSProgressRing.Size.allCases, id: \.self) { size in
                    Specimen(size.rawValue) { DSProgressRing(value: 1, label: "Synced", size: size, isComplete: true) }
                }
            }
        }
    }
}

private struct InlineNoticeSpecimens: View {
    @State private var isShown = true

    var body: some View {
        SpecimenSection("Tone") {
            ForEach(DSInlineNotice.Tone.allCases, id: \.self) { tone in
                Specimen(tone.rawValue) { notice(tone: tone) }
            }
        }
        SpecimenSection("Action") {
            Specimen("none") { notice() }
            Specimen("link") { notice(action: .link, actionLabel: "Show album") }
            Specimen("dismiss") {
                if isShown {
                    notice(action: .dismiss, actionLabel: "Dismiss") { isShown = false }
                } else {
                    DSButton("Show again", emphasis: .secondary) { isShown = true }
                }
            }
        }
    }

    private func notice(
        tone: DSInlineNotice.Tone = .info,
        action: DSInlineNotice.Action = .none,
        actionLabel: String = "",
        onAction: @escaping () -> Void = {}
    ) -> DSInlineNotice {
        DSInlineNotice(
            title: "Backup finished", body: "Twelve photos were added to the album.", tone: tone,
            action: action, actionLabel: actionLabel, onAction: onAction
        )
    }
}

private struct BannerSpecimens: View {
    @State private var isShown = true

    var body: some View {
        SpecimenSection("Tone") {
            ForEach(DSBanner.Tone.allCases, id: \.self) { tone in
                Specimen(tone.rawValue) { DSBanner("A new version is ready to install.", tone: tone) }
            }
        }
        SpecimenSection("Action") {
            Specimen("none") { DSBanner("A new version is ready to install.") }
            Specimen("button") { DSBanner("A new version is ready to install.", action: .button, actionLabel: "Update") }
            Specimen("dismiss") {
                if isShown {
                    DSBanner("A new version is ready to install.", action: .dismiss, actionLabel: "Dismiss") { isShown = false }
                } else {
                    DSButton("Show again", emphasis: .secondary) { isShown = true }
                }
            }
        }
    }
}

private struct SnackbarSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Tone") {
            ForEach(DSSnackbar.Tone.allCases, id: \.self) { tone in
                Specimen(tone.rawValue) { DSSnackbar("Moved to the archive", tone: tone) }
            }
        }
        SpecimenSection("Action") {
            Specimen("none") { DSSnackbar("Moved to the archive") }
            Specimen("button") { DSSnackbar("Moved to the archive", action: .button, actionLabel: "Undo") }
        }
        SpecimenSection("Open it") { LiveSnackbar() }
        SpecimenSection("States") {
            ForEach(DSSnackbar.Phase.allCases, id: \.self) { phase in
                Specimen(phase.rawValue) {
                    DSSurface {
                        DSSnackbar("Moved to the archive", phase: phase)
                            .padding(theme.space.lg)
                            .frame(maxWidth: .infinity)
                            .clipped()
                    }
                }
            }
        }
    }
}

/// A small page that shows real snackbars at its bottom edge, one after another.
private struct LiveSnackbar: View {
    @State private var messages = DSSnackbarHostState()
    @State private var undone = 0
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSSurface {
            VStack(alignment: .leading, spacing: theme.space.md) {
                button("Show neutral") {
                    if await messages.show("Moved to the archive", actionLabel: "Undo") { undone += 1 }
                }
                button("Show success") { await messages.show("Link copied", tone: .success) }
                button("Show danger") { await messages.show("Could not save", tone: .danger, actionLabel: "Retry") }
                DSText("Undone \(undone) times", role: .caption, tone: .muted)
            }
            .padding(theme.space.lg)
            .padding(.bottom, theme.size.controlLg * 2)
            .frame(maxWidth: .infinity, alignment: .leading)
            .dsSnackbarHost(messages)
            .clipped()
        }
    }

    private func button(_ label: String, show: @escaping @MainActor () async -> Void) -> some View {
        DSButton(label, emphasis: .secondary, size: .compact) { Task { await show() } }
    }
}

private struct EmptyStateSpecimens: View {
    var body: some View {
        SpecimenSection("Kind") {
            Specimen("empty") {
                DSEmptyState(title: "Nothing here yet", body: "Trips you save show up in this list.", actionLabel: "Add a trip")
            }
            Specimen("error") {
                DSEmptyState(
                    kind: .error, title: "Could not load trips",
                    body: "The list did not arrive. Check the connection and try again.", actionLabel: "Try again"
                )
            }
            Specimen("noResults") {
                DSEmptyState(
                    kind: .noResults, title: "No matches",
                    body: "Try a shorter word or remove a filter.", actionLabel: "Clear search"
                )
            }
        }
    }
}

private struct StatusLabelSpecimens: View {
    var body: some View {
        SpecimenSection("Tone") {
            SpecimenFlow {
                Specimen("neutral") { DSStatusLabel("Paused") }
                Specimen("success") { DSStatusLabel("Connected", tone: .success) }
                Specimen("warning") { DSStatusLabel("Slow connection", tone: .warning) }
                Specimen("danger") { DSStatusLabel("Offline", tone: .danger) }
                Specimen("working") { DSStatusLabel("Connecting", tone: .working) }
            }
        }
    }
}
