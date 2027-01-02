import SwiftUI

struct DictationCardGalleryView: View {
    enum Sample: String, CaseIterable, Identifiable {
        case interactive = "Interactive"
        case recordingQuiet = "Recording, quiet"
        case recordingLoud = "Recording, loud"
        case recordingLong = "Recording, long"
        case recordingNoText = "Recording, no text yet"
        case draftNoText = "Draft, no text yet"
        case draftRecording = "Draft, recording"
        case draftReview = "Draft, review"
        case rerecording = "Re-recording"
        case transcribing = "Transcribing"
        case reviewOne = "Review, 1"
        case reviewFour = "Review, 4"
        case reviewMany = "Review, many"
        case selected = "Selected"
        case permissionDenied = "Permission denied"
        case modelNotInstalled = "Model not installed"
        case modelDownloading = "Downloading"
        case modelDownloadStarting = "Download starting"
        case modelDownloadFailed = "Download failed"
        case recognizerError = "Recognizer error"

        var id: String { rawValue }

        /// The level slider drives the recording field, or the download's progress.
        var usesLevel: Bool {
            switch self {
            case .interactive, .recordingQuiet, .recordingLoud, .recordingLong, .recordingNoText, .draftNoText, .draftRecording, .rerecording,
                 .modelDownloading: true
            default: false
            }
        }

        var defaultLevel: Double {
            switch self {
            case .recordingQuiet: 0.08
            case .recordingLoud: 0.9
            default: 0.45
            }
        }

        func state(level: Double, startedAt: Date) -> OpenCodeDictationCardState {
            var card = sampleState(level: level, startedAt: startedAt)
            card.sendEnabled = true
            card.sending = self == .transcribing
            return card
        }

        private func sampleState(level: Double, startedAt: Date) -> OpenCodeDictationCardState {
            let take = OpenCodeDictationCardTake(
                committed: "Then open a pull request ",
                volatile: "with a short summary",
                level: level,
                startedAt: startedAt
            )
            switch self {
            case .interactive, .recordingQuiet, .recordingLoud:
                return OpenCodeDictationCardState(phase: .recording, recordings: Array(Self.recordings.prefix(1)), take: take)
            case .recordingLong:
                // Taller than the card, so it shows the newest words and hides the first.
                return OpenCodeDictationCardState(
                    phase: .recording,
                    take: OpenCodeDictationCardTake(committed: Self.longText, level: level, startedAt: startedAt)
                )
            case .recordingNoText:
                return OpenCodeDictationCardState(
                    phase: .recording,
                    take: OpenCodeDictationCardTake(level: level, startedAt: startedAt)
                )
            case .draftNoText:
                return OpenCodeDictationCardState(
                    phase: .recording,
                    draftBefore: "I had never",
                    take: OpenCodeDictationCardTake(level: level, startedAt: startedAt)
                )
            case .draftRecording:
                return OpenCodeDictationCardState(
                    phase: .recording,
                    draftBefore: "I had never",
                    take: OpenCodeDictationCardTake(
                        committed: "seen this crash before the last update.", level: level, startedAt: startedAt
                    )
                )
            case .draftReview:
                // The cursor was inside the draft, so its end follows the recordings.
                return OpenCodeDictationCardState(
                    phase: .review,
                    draftBefore: "Before you start:\n",
                    draftAfter: " Thanks!",
                    recordings: Array(Self.recordings.prefix(2))
                )
            case .rerecording:
                var replacing = take
                replacing.replacesID = 2
                return OpenCodeDictationCardState(phase: .recording, recordings: Array(Self.recordings.prefix(3)), take: replacing)
            case .transcribing:
                // Done was tapped six seconds in, a moment ago, so the field has folded.
                var done = take
                done.startedAt = startedAt.addingTimeInterval(-7)
                done.level = 0
                done.durationSeconds = 6
                return OpenCodeDictationCardState(
                    phase: .transcribing,
                    recordings: Array(Self.recordings.prefix(1)),
                    take: done
                )
            case .reviewOne:
                return OpenCodeDictationCardState(phase: .review, recordings: Array(Self.recordings.prefix(1)))
            case .reviewFour:
                return OpenCodeDictationCardState(phase: .review, recordings: Array(Self.recordings.prefix(4)))
            case .reviewMany:
                return OpenCodeDictationCardState(phase: .review, recordings: Self.recordings)
            case .selected:
                return OpenCodeDictationCardState(phase: .review, recordings: Array(Self.recordings.prefix(4)), selectedID: 2)
            case .permissionDenied:
                return OpenCodeDictationCardState(phase: .unavailable(.permissionDenied))
            case .modelNotInstalled:
                return OpenCodeDictationCardState(phase: .unavailable(.modelNotInstalled), languageLabel: "English")
            case .modelDownloading:
                return OpenCodeDictationCardState(
                    phase: .unavailable(.modelDownloading(progress: level)),
                    languageLabel: "English"
                )
            case .modelDownloadStarting:
                return OpenCodeDictationCardState(
                    phase: .unavailable(.modelDownloading(progress: nil)),
                    languageLabel: "English"
                )
            case .modelDownloadFailed:
                return OpenCodeDictationCardState(phase: .unavailable(.modelDownloadFailed), languageLabel: "English")
            case .recognizerError:
                return OpenCodeDictationCardState(phase: .unavailable(.recognizerError("")))
            }
        }

        static let longText = [
            "Start with the failing checkout test and find out why it fails.",
            "Run the unit tests for the composer with a subagent.",
            "If anything fails, fix it before you touch the gallery.",
            "Then check the largest text size and the dark theme.",
            "Keep the screenshots to the gallery only.",
            "Mention what you could not verify on a device.",
            "Open a pull request with a short summary.",
            "These are the newest words.",
        ].joined(separator: " ")

        static let recordings: [OpenCodeDictationCardRecording] = [
            "Run the unit tests for the composer with a subagent.",
            "If anything fails, fix it before you touch the gallery.",
            "Then open a pull request with a short summary.",
            "Keep the screenshots to the gallery only.",
            "Check the largest text size too.",
            "And the dark theme.",
            "Mention what you could not verify on a device.",
            "Last one: tag the design review.",
        ].enumerated().map { index, text in
            OpenCodeDictationCardRecording(id: index + 1, text: text, durationSeconds: Double(3 + index * 2))
        }
    }

    @State private var sample = Sample.interactive
    @State private var level = 0.45
    @State private var startedAt = Date()
    @State private var demo = DictationCardGalleryDemo()

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text(verbatim: "Variant")
                .font(OpenCodeTypography.button)
                .foregroundStyle(OpenCodeColors.textStrong)

            OpenCodeChipFlowLayout(spacing: 8, lineSpacing: 8) {
                ForEach(Sample.allCases) { option in
                    OpenCodeChoiceBadge(
                        label: .verbatim(option.rawValue),
                        selected: sample == option,
                        action: {
                            sample = option
                            level = option.defaultLevel
                            startedAt = Date()
                        }
                    )
                }
            }

            if sample.usesLevel {
                Text(verbatim: sample == .modelDownloading ? "Progress" : "Level")
                    .font(OpenCodeTypography.button)
                    .foregroundStyle(OpenCodeColors.textStrong)
                Slider(value: $level, in: 0 ... 1)
            }

            if sample == .interactive {
                Text(verbatim: "Scripted text stands in for speech: each take adds the next line.")
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
                interactiveCard
            } else {
                OpenCodeDictationCard(state: sample.state(level: level, startedAt: startedAt), onAction: { _ in })
                    // The card lives in the composer, so it follows Session Chat's text size.
                    .openCodeTextScale(.sessionChat)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .onChange(of: level) { _, level in demo.level(level) }
    }

    private var interactiveCard: some View {
        VStack(spacing: 12) {
            if let notice = demo.state.notice {
                OpenCodeSnackbarHost(
                    message: notice.snackbarMessage,
                    onDismissed: { demo.region.dismissNotice(id: notice.id) },
                    onAction: { _ in demo.region.undoNotice() }
                )
                .fixedSize(horizontal: false, vertical: true)
            }
            if let card = demo.state.dictation {
                OpenCodeDictationCard(state: card.cardState(sendEnabled: true), onAction: { demo.perform($0, level: level) })
                    .openCodeTextScale(.sessionChat)
            } else {
                Text(verbatim: demo.inserted.isEmpty ? "No dictation." : demo.inserted)
                    .font(OpenCodeTypography.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textWeak)
                    .frame(maxWidth: .infinity, alignment: .leading)
                OpenCodeButton(
                    variant: .iconCircle(.mic, accessibilityLabel: .verbatim("Dictate")),
                    size: .large,
                    action: { demo.begin(level: level) }
                )
            }
        }
        .animation(.easeInOut(duration: 0.2), value: demo.state.notice?.id)
    }
}

/// A real `ComposerDictation` behind the gallery card, with scripted text for each take.
@MainActor
@Observable
private final class DictationCardGalleryDemo {
    private(set) var state = ComposerDictationState()
    private(set) var inserted = ""
    @ObservationIgnored let region = ComposerDictation(host: "gallery")
    @ObservationIgnored private var line = 0

    init() {
        region.onChange = { [weak self] in self?.sync() }
        region.onLevelChange = { [weak self] _ in self?.sync() }
        region.onInsert = { [weak self] text in self?.inserted = "Inserted: \(text)" }
        region.onSend = { [weak self] text in self?.inserted = "Sent in demo: \(text)" }
    }

    func begin(level: Double) {
        inserted = ""
        region.begin(languageLabel: "English", onDevice: true)
        speak(level: level)
    }

    func perform(_ action: OpenCodeDictationCardAction, level: Double) {
        region.perform(action)
        switch action {
        case .done, .send:
            guard case let .finish(takeID) = state.dictation?.sessionDemand else { return }
            let text = state.dictation?.take?.heard ?? ""
            Task { @MainActor [weak self] in
                // Long enough to see Transcribing.
                try? await Task.sleep(for: .milliseconds(900))
                self?.region.takeFinished(takeID: takeID, text: text)
            }
        case .recordMore, .rerecord, .clear:
            speak(level: level)
        default:
            break
        }
    }

    func level(_ level: Double) {
        region.level(level)
    }

    private func speak(level: Double) {
        let lines = Self.lines
        region.partial(committed: lines[line % lines.count], volatile: "")
        region.level(level)
        line += 1
    }

    private func sync() {
        state = region.state
    }

    private static let lines = [
        "Run the unit tests for the composer with a subagent.",
        "If anything fails, fix it first.",
        "Then open a pull request with a short summary.",
        "Keep the screenshots to the gallery only.",
    ]
}

#Preview {
    DictationCardGalleryView()
        .padding()
        .openCodeTheme()
}
