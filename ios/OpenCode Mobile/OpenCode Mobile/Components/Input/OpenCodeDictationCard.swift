import SwiftUI

enum OpenCodeDictationCardPhase: Equatable {
    case recording
    /// Done or Send was tapped; the final text is on its way.
    case transcribing
    case review
    case unavailable(OpenCodeDictationUnavailableReason)
}

struct OpenCodeDictationCardRecording: Equatable, Identifiable {
    let id: Int
    let text: String
    let durationSeconds: Double
}

/// The take being recorded or transcribed.
struct OpenCodeDictationCardTake: Equatable {
    var replacesID: Int?
    var committed: String = ""
    var volatile: String = ""
    /// Microphone level, 0...1.
    var level: Double = 0
    var startedAt: Date
    /// Set once Done stops the clock.
    var durationSeconds: Double?
}

enum DictationReviewWarning: Equatable {
    case changed, incomplete
}

struct OpenCodeDictationCardState: Equatable {
    var phase: OpenCodeDictationCardPhase
    /// Only chat offers Send. A blocked composer still offers Done and Insert.
    var sendEnabled: Bool?
    var sending = false
    var warning: DictationReviewWarning?
    /// The prompt's text around the cursor, where the dictation goes in.
    var draftBefore = ""
    var draftAfter = ""
    var recordings: [OpenCodeDictationCardRecording] = []
    var selectedID: Int?
    var take: OpenCodeDictationCardTake?
    /// Names the speech model in the model states.
    var languageLabel: String = ""
    /// False when the engine writes text only after Done, so the pause tip would be wrong.
    var textAtPauses = true
    /// Try-out from Speech models ("Trying Parakeet V2 · English"): nothing is inserted, and the review's primary
    /// returns to the models.
    var tryOutTag: String?
}

/// What a tap on the card asks for. The card holds no state; its host decides.
enum OpenCodeDictationCardAction: Equatable {
    case cancelRecording
    case done
    case send
    case reviewInstead
    case discard
    case clearSelection
    case recordMore
    case rerecord
    case insert
    case select(Int)
    case deleteSelected
    case clear
    /// An unavailable card's Cancel.
    case close
    /// An unavailable card's recovery: Open Settings, Download or Retry.
    case unavailableAction
}

/// What the card says for a state. Pure, so the copy rules are testable.
extension OpenCodeDictationCardState {
    var isReview: Bool { phase == .review }
    var isCapturing: Bool { phase == .recording || phase == .transcribing }

    var selectedPosition: Int? {
        selectedID.flatMap { id in recordings.firstIndex { $0.id == id } }.map { $0 + 1 }
    }

    /// Recording, Re-recording N, or Transcribing.
    var statusLabel: String {
        if phase == .transcribing { return OpenCodeDictationCardCopy.statusTranscribing }
        if let replaced = take?.replacesID, let index = recordings.firstIndex(where: { $0.id == replaced }) {
            return OpenCodeDictationCardCopy.statusRerecording(index + 1)
        }
        return OpenCodeDictationCardCopy.statusRecording
    }

    /// "2 of 4" with a selection, else "4 recordings".
    var reviewLabel: String {
        if let position = selectedPosition {
            return OpenCodeDictationCardCopy.selectedPosition(position, count: recordings.count)
        }
        return OpenCodeDictationCardCopy.recordingCount(recordings.count)
    }

    var totalSeconds: Double {
        recordings.reduce(0) { $0 + $1.durationSeconds }
    }

    /// Clear sits in the review header unless a recording is selected.
    var showsClear: Bool { isReview && selectedID == nil }

    var sendTitle: OpenCodeText {
        let adding = take != nil && take?.replacesID == nil
        return recordings.count + (adding ? 1 : 0) > 1 ? "dictation.send_all" : "component.composer.send"
    }

    var primaryTitle: OpenCodeText {
        // Beside Send, the button says where it leads instead.
        if isCapturing { return sendEnabled == nil ? "dictation.done" : "dictation.review" }
        if tryOutTag != nil { return "speech_models.back_to_models" }
        return selectedID != nil && recordings.count > 1 ? "dictation.insert_all" : "dictation.insert"
    }

    var hint: OpenCodeText {
        selectedID == nil ? "dictation.hint_select" : "dictation.hint_rerecord"
    }

    /// "Text appears when you pause" while a take has no text yet.
    var showsPauseTip: Bool {
        phase == .recording && textAtPauses && (take.map { ($0.committed + $0.volatile).trimmingCharacters(in: .whitespacesAndNewlines).isEmpty } ?? false)
    }

    /// mm:ss, both padded, as on the card.
    static func clock(_ seconds: Double) -> String {
        let whole = max(0, Int(seconds.isFinite ? seconds : 0))
        return String(format: "%02d:%02d", whole / 60, whole % 60)
    }
}

/// Card copy with arguments.
enum OpenCodeDictationCardCopy {
    static var statusRecording: String {
        String(localized: "dictation.status_recording", defaultValue: "Recording")
    }

    static var statusTranscribing: String {
        String(localized: "dictation.status_transcribing", defaultValue: "Transcribing")
    }

    static func statusRerecording(_ position: Int) -> String {
        String(localized: LocalizedStringResource("dictation.status_rerecording", defaultValue: "Re-recording \(position)"))
    }

    static func recordingCount(_ count: Int) -> String {
        String(localized: LocalizedStringResource("dictation.recording_count", defaultValue: "\(count) recordings"))
    }

    static func selectedPosition(_ position: Int, count: Int) -> String {
        String(localized: LocalizedStringResource("dictation.selected_position", defaultValue: "\(position) of \(count)"))
    }

    static func recordingDescription(position: Int, count: Int, text: String) -> String {
        String(localized: LocalizedStringResource(
            "dictation.recording_position_description",
            defaultValue: "\(position) of \(count): \(text)"
        ))
    }
}

enum OpenCodeDictationUnavailableReason: Equatable {
    case permissionDenied
    case modelNotInstalled
    /// iOS is fetching the speech model. `progress` is 0...1, or nil before iOS reports any.
    case modelDownloading(progress: Double?)
    case modelDownloadFailed
    case recognizerError(String)

    /// The system that owns the speech model; a name, so never translated.
    private static let speechSystemName = "iOS"

    /// Model copy names iOS, so a slow system download is not read as an app fault.
    func title(languageLabel: String) -> String {
        let model = languageLabel.isEmpty
            ? String(localized: "dictation.speech_model", defaultValue: "speech model")
            : String(localized: LocalizedStringResource(
                "dictation.language_speech_model",
                defaultValue: "\(languageLabel) speech model"
            ))
        let system = Self.speechSystemName
        switch self {
        case .permissionDenied:
            return String(localized: "dictation.microphone_off", defaultValue: "Microphone access is off")
        case .modelNotInstalled:
            return String(localized: LocalizedStringResource(
                "dictation.model_not_installed_title",
                defaultValue: "\(system) needs its \(model)"
            ))
        case .modelDownloading:
            return String(localized: LocalizedStringResource(
                "dictation.model_downloading_title",
                defaultValue: "\(system) is downloading the \(model)"
            ))
        case .modelDownloadFailed:
            return String(localized: LocalizedStringResource(
                "dictation.model_download_failed_title",
                defaultValue: "\(system) couldn't download the \(model)"
            ))
        case let .recognizerError(message):
            let trimmed = message.trimmingCharacters(in: .whitespacesAndNewlines)
            return trimmed.isEmpty ? String(localized: "dictation.stopped", defaultValue: "Dictation stopped") : trimmed
        }
    }

    var detail: String? {
        let system = Self.speechSystemName
        switch self {
        case .permissionDenied, .recognizerError:
            return nil
        case .modelNotInstalled:
            return String(localized: LocalizedStringResource(
                "dictation.model_not_installed_detail",
                defaultValue: "Dictation runs on this device, so your voice is never uploaded. \(system) downloads the model once and keeps it for every app."
            ))
        case .modelDownloading:
            return String(
                localized: "dictation.model_downloading_detail",
                defaultValue: "This is a system download. It keeps going if you close this card."
            )
        case .modelDownloadFailed:
            return String(
                localized: "dictation.model_download_failed_detail",
                defaultValue: "Check the connection and free storage on this device, then try again."
            )
        }
    }

    var actionTitle: OpenCodeText {
        switch self {
        case .permissionDenied: "dictation.action.open_settings"
        case .modelNotInstalled: "dictation.action.download"
        case .modelDownloading: "dictation.action.downloading"
        case .modelDownloadFailed: "dictation.action.try_again"
        case .recognizerError: "common.retry"
        }
    }

    var actionEnabled: Bool {
        if case .modelDownloading = self { return false }
        return true
    }
}

/// Print dictation: the recording field and its status, or the review header, above the
/// transcript and one row of actions; or why dictation cannot start. Stateless: the host owns
/// the state and answers every `OpenCodeDictationCardAction`.
struct OpenCodeDictationCard: View {
    let state: OpenCodeDictationCardState
    var onAction: (OpenCodeDictationCardAction) -> Void
    /// A host with a pinned footer hides these and places `OpenCodeDictationCardActionRow` there,
    /// so a long transcript never pushes Insert out of reach.
    var showsActions: Bool = true

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        Group {
            switch state.phase {
            case let .unavailable(reason):
                VStack(spacing: 16) {
                    OpenCodeDictationUnavailableBody(reason: reason, languageLabel: state.languageLabel)
                    if showsActions {
                        OpenCodeDictationCardActionRow(state: state, onAction: onAction)
                    }
                }
            case .recording, .transcribing, .review:
                printBody
            }
        }
        .accessibilityElement(children: .contain)
        .onAppear {
            // The card replaces the prompt; say why the field went away.
            if let announcement { AccessibilityNotification.Announcement(announcement).post() }
        }
        .onChange(of: announcement) { _, text in
            guard let text else { return }
            AccessibilityNotification.Announcement(text).post()
        }
    }

    private var printBody: some View {
        VStack(alignment: .leading, spacing: 0) {
            if let tag = state.tryOutTag {
                Text(verbatim: tag)
                    .openCodeFont(.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
                    .lineLimit(1)
                    .padding(.bottom, 8)
            }
            if state.isReview {
                OpenCodeDictationHint(text: state.hint)
                    .transition(.opacity)
            }
            Group {
                if state.isReview {
                    OpenCodeDictationReviewHeader(state: state, onAction: onAction)
                } else if let take = state.take {
                    OpenCodeDictationRecordingHeader(label: state.statusLabel, take: take)
                }
            }
            .transition(.opacity)
            .padding(.bottom, 14)
            if let warning = state.warning {
                Text(warning == .changed ? "dictation.changed" : "dictation.incomplete" as LocalizedStringKey)
                    .openCodeFont(.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textStrong)
                    .padding(.bottom, 8)
            }
            transcript
            if showsActions {
                OpenCodeDictationCardActionRow(state: state, onAction: onAction)
                    .padding(.top, 16)
            }
        }
        .padding(.horizontal, 4)
        .padding(.top, 4)
        .animation(reduceMotion ? .easeInOut(duration: 0.2) : Self.resizeAnimation, value: state.isReview)
    }

    private var transcript: some View {
        VStack(alignment: .leading, spacing: 4) {
            OpenCodeDictationTranscript(
                recordings: state.recordings,
                draftBefore: state.draftBefore,
                draftAfter: state.draftAfter,
                selectedID: state.selectedID,
                live: state.take.map { take in
                    OpenCodeDictationTranscript.Live(
                        replacesID: take.replacesID,
                        committed: take.committed,
                        volatile: take.volatile,
                        listening: state.phase == .recording
                    )
                },
                interactive: state.isReview,
                maxHeight: state.isReview ? Self.reviewMaxHeight : Self.recordingMaxHeight,
                onSelect: { onAction(.select($0)) }
            )
            if state.showsPauseTip {
                Text("dictation.pause_hint")
                    .openCodeFont(.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
            }
        }
        // Spare room goes below the tip, so the tip stays with the text it explains.
        .frame(minHeight: state.isReview ? 0 : Self.recordingMinHeight, alignment: .top)
    }

    /// Spoken when the phase or the selection changes; the clock is never announced.
    private var announcement: String? {
        switch state.phase {
        case .recording, .transcribing: state.statusLabel
        case .review: state.reviewLabel
        case .unavailable: nil
        }
    }

    /// The prototype's resize: about 360 ms on the app's standard ease-out.
    private static let resizeAnimation = Animation.timingCurve(0.22, 0.72, 0.24, 1, duration: 0.36)
    private static let recordingMaxHeight: CGFloat = 215
    private static let reviewMaxHeight: CGFloat = 286
    private static let recordingMinHeight: CGFloat = 88
}

/// The live mark, Recording / Re-recording N / Transcribing and the elapsed time above the dot field.
struct OpenCodeDictationRecordingHeader: View {
    let label: String
    let take: OpenCodeDictationCardTake

    @Environment(\.openCodeTextScale) private var textScale
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                OpenCodePulsingDot(
                    color: OpenCodeColors.textStrong,
                    diameter: 8,
                    animated: !reduceMotion && take.durationSeconds == nil
                )
                Text(verbatim: label)
                    .font(statusFont)
                    .tracking(1.2)
                    .textCase(.uppercase)
                    .foregroundStyle(OpenCodeColors.textBase)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
                Spacer(minLength: 8)
                clock
            }
            .padding(.bottom, 10)
            .overlay(alignment: .bottom) {
                Rectangle()
                    .fill(OpenCodeColors.textWeak)
                    .frame(height: 1)
            }
            OpenCodeDictationDotField(
                level: take.level,
                startedAt: take.startedAt,
                doneAt: take.durationSeconds.map { take.startedAt.addingTimeInterval($0) }
            )
        }
    }

    @ViewBuilder
    private var clock: some View {
        Group {
            if let frozen = take.durationSeconds {
                clockText(frozen)
            } else {
                TimelineView(.periodic(from: take.startedAt, by: 1)) { context in
                    clockText(context.date.timeIntervalSince(take.startedAt))
                }
            }
        }
        // Read once with the status, never every second.
        .accessibilityHidden(true)
    }

    private func clockText(_ seconds: Double) -> some View {
        Text(verbatim: OpenCodeDictationCardState.clock(seconds))
            .font(statusFont)
            .monospacedDigit()
            .foregroundStyle(OpenCodeColors.textBase)
    }

    private var statusFont: Font {
        OpenCodeTypography.Style.caption.font(scale: textScale).monospaced().weight(.medium)
    }
}

/// The collapsed header of Review: the halftone mark, the count or "2 of 4", Clear or delete,
/// and the total time.
struct OpenCodeDictationReviewHeader: View {
    let state: OpenCodeDictationCardState
    let onAction: (OpenCodeDictationCardAction) -> Void

    @Environment(\.openCodeTextScale) private var textScale

    var body: some View {
        HStack(spacing: 10) {
            OpenCodeDictationReviewMark()
                .opacity(0.86)
            Text(verbatim: state.reviewLabel)
                .font(OpenCodeTypography.Style.bodySecondary.font(scale: textScale).weight(.medium))
                .foregroundStyle(OpenCodeColors.textBase)
                .lineLimit(1)
                .truncationMode(.tail)
                .layoutPriority(1)
            Spacer(minLength: 0)
            if state.selectedID != nil {
                OpenCodeButton(
                    variant: .iconCircle(.delete, accessibilityLabel: "dictation.delete_recording"),
                    contrast: .text,
                    action: { onAction(.deleteSelected) }
                )
            } else if state.showsClear {
                OpenCodeButton(
                    variant: .compactText(title: "dictation.clear"),
                    contrast: .text,
                    action: { onAction(.clear) }
                )
                .fixedSize()
            }
            Text(verbatim: OpenCodeDictationCardState.clock(state.totalSeconds))
                .font(OpenCodeTypography.Style.caption.font(scale: textScale).monospaced().weight(.medium))
                .monospacedDigit()
                .foregroundStyle(OpenCodeColors.textBase)
                .fixedSize()
        }
        .frame(minHeight: 48)
        .padding(.bottom, 4)
        .overlay(alignment: .bottom) {
            Rectangle()
                .fill(OpenCodeColors.textWeak)
                .frame(height: 1)
        }
    }
}

/// "Tap text to select a recording" above a review.
struct OpenCodeDictationHint: View {
    let text: OpenCodeText

    var body: some View {
        HStack(spacing: 7) {
            OpenCodeIconImage(icon: .edit, size: 15)
                .foregroundStyle(OpenCodeColors.iconWeakBase)
                .accessibilityHidden(true)
            Text(openCode: text)
                .openCodeFont(.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.bottom, 10)
    }
}

/// Always one row: round icon buttons, then one pill that fills the rest. For an unavailable
/// card, Cancel and the recovery action.
struct OpenCodeDictationCardActionRow: View {
    let state: OpenCodeDictationCardState
    let onAction: (OpenCodeDictationCardAction) -> Void

    var body: some View {
        switch state.phase {
        case let .unavailable(reason):
            VStack(spacing: 8) {
                OpenCodeButton(
                    variant: .fullWidthText(title: "common.cancel"),
                    contrast: .low,
                    action: { onAction(.close) }
                )
                .accessibilityLabel(Text("dictation.cancel_description"))
                OpenCodeButton(
                    variant: .fullWidthText(title: reason.actionTitle),
                    enabled: reason.actionEnabled,
                    action: { onAction(.unavailableAction) }
                )
            }
        case .transcribing where state.sending:
            HStack(spacing: 8) {
                Text("dictation.will_send")
                    .openCodeFont(.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textBase)
                    .frame(maxWidth: .infinity, alignment: .leading)
                OpenCodeButton(
                    variant: .pillText(title: "dictation.review_instead", fillsWidth: true),
                    size: .large,
                    contrast: .low,
                    action: { onAction(.reviewInstead) }
                )
            }
        case .recording, .transcribing:
            let recording = state.phase == .recording
            HStack(spacing: 8) {
                round(.close, label: "dictation.cancel_recording", enabled: recording, action: .cancelRecording)
                pill(enabled: recording, action: .done)
            }
        case .review:
            HStack(spacing: 8) {
                if state.selectedID == nil {
                    round(.close, label: "dictation.discard", action: .discard)
                } else {
                    round(.arrowBack, label: "dictation.clear_selection", action: .clearSelection)
                }
                round(
                    .mic,
                    label: state.selectedID == nil ? "dictation.record_more" : "dictation.rerecord",
                    action: state.selectedID == nil ? .recordMore : .rerecord
                )
                pill(enabled: !state.recordings.isEmpty, action: .insert)
            }
        }
    }

    private func round(
        _ icon: OpenCodeIcon,
        label: OpenCodeText,
        enabled: Bool = true,
        action: OpenCodeDictationCardAction
    ) -> some View {
        OpenCodeButton(
            variant: .iconCircle(icon, accessibilityLabel: label),
            size: .large,
            enabled: enabled,
            contrast: .low,
            action: { onAction(action) }
        )
    }

    @ViewBuilder
    private func pill(enabled: Bool, action: OpenCodeDictationCardAction) -> some View {
        OpenCodeButton(
            variant: .pillText(title: state.primaryTitle, fillsWidth: true),
            size: .large,
            enabled: enabled,
            contrast: state.sendEnabled == nil ? .high : .low,
            action: { onAction(action) }
        )
        if let sendEnabled = state.sendEnabled, state.phase != .transcribing {
            OpenCodeButton(
                variant: .pillText(title: state.sendTitle, fillsWidth: true),
                size: .large,
                enabled: sendEnabled && enabled,
                action: { onAction(.send) }
            )
        }
    }
}

/// Why dictation cannot start, with the model download's progress.
struct OpenCodeDictationUnavailableBody: View {
    let reason: OpenCodeDictationUnavailableReason
    let languageLabel: String

    var body: some View {
        VStack(spacing: 8) {
            Text(reason.title(languageLabel: languageLabel))
                .openCodeFont(.body)
                .foregroundStyle(OpenCodeColors.textStrong)
                .multilineTextAlignment(.center)
            if case let .modelDownloading(progress) = reason {
                downloadProgress(progress)
            }
            if let detail = reason.detail {
                Text(detail)
                    .openCodeFont(.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textWeak)
                    .multilineTextAlignment(.center)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 20)
    }

    private func downloadProgress(_ progress: Double?) -> some View {
        let clamped = progress.map { min(1, max(0, $0.isFinite ? $0 : 0)) }
        let label = clamped.map { "\(Int(($0 * 100).rounded()))%" }
            ?? String(localized: "dictation.starting", defaultValue: "Starting…")
        return VStack(spacing: 6) {
            Group {
                if let clamped {
                    ProgressView(value: clamped)
                } else {
                    ProgressView()
                        .progressViewStyle(.linear)
                }
            }
            .tint(OpenCodeColors.textStrong)
            .accessibilityLabel(Text("dictation.downloading_model"))
            .accessibilityValue(label)
            Text(label)
                .openCodeFont(.bodySecondary)
                .foregroundStyle(OpenCodeColors.textWeak)
                .monospacedDigit()
                .accessibilityHidden(true)
        }
        .padding(.vertical, 4)
    }
}

#if DEBUG
#Preview("Print dictation") {
    let now = Date()
    let recordings = [
        OpenCodeDictationCardRecording(id: 1, text: "Run the tests with a subagent.", durationSeconds: 8),
        OpenCodeDictationCardRecording(id: 2, text: "Then open a pull request.", durationSeconds: 3),
    ]
    return ScrollView {
        VStack(spacing: 24) {
            OpenCodeDictationCard(
                state: OpenCodeDictationCardState(
                    phase: .recording,
                    take: OpenCodeDictationCardTake(level: 0.6, startedAt: now)
                ),
                onAction: { _ in }
            )
            OpenCodeDictationCard(
                state: OpenCodeDictationCardState(phase: .review, recordings: recordings, selectedID: 2),
                onAction: { _ in }
            )
        }
        .padding()
    }
    .openCodeTheme()
}
#endif
