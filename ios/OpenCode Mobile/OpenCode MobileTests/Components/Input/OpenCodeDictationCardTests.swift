import CoreGraphics
import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct OpenCodeDictationCardTests {
    private let start = Date(timeIntervalSinceReferenceDate: 0)

    private func recordings(_ count: Int) -> [OpenCodeDictationCardRecording] {
        (1 ... max(1, count)).prefix(count).map {
            OpenCodeDictationCardRecording(id: $0, text: "Recording \($0)", durationSeconds: 61)
        }
    }

    // MARK: - Copy

    @Test func sendCountsTheNewRecordingButNotTheOneItReplaces() {
        var state = OpenCodeDictationCardState(phase: .recording, take: OpenCodeDictationCardTake(startedAt: start))
        #expect(state.sendEnabled == nil)
        #expect(state.sendTitle == "component.composer.send")
        state.recordings = recordings(1)
        #expect(state.sendTitle == "dictation.send_all")
        state.take?.replacesID = 1
        #expect(state.sendTitle == "component.composer.send")
    }

    @Test func status_namesRecordingRerecordingAndTranscribing() {
        var state = OpenCodeDictationCardState(
            phase: .recording,
            recordings: recordings(3),
            take: OpenCodeDictationCardTake(startedAt: start)
        )
        #expect(state.statusLabel == "Recording")

        state.take?.replacesID = 2
        #expect(state.statusLabel == "Re-recording 2")

        state.phase = .transcribing
        #expect(state.statusLabel == "Transcribing")
    }

    @Test func reviewLabel_countsOrShowsThePosition() {
        var state = OpenCodeDictationCardState(phase: .review, recordings: recordings(1))
        #expect(state.reviewLabel == "1 recording")

        state.recordings = recordings(4)
        #expect(state.reviewLabel == "4 recordings")

        state.selectedID = 2
        #expect(state.reviewLabel == "2 of 4")
        #expect(state.hint == "dictation.hint_rerecord")
        #expect(state.showsClear == false)
    }

    @Test func primaryTitle_isDoneWhileCapturingAndInsertAllOnlyWithASelectionOfMany() {
        var state = OpenCodeDictationCardState(
            phase: .recording,
            recordings: recordings(2),
            take: OpenCodeDictationCardTake(startedAt: start)
        )
        #expect(state.primaryTitle == "dictation.done")
        state.phase = .transcribing
        #expect(state.primaryTitle == "dictation.done")

        // Beside Send it names where it leads.
        state.sendEnabled = false
        #expect(state.primaryTitle == "dictation.review")

        state.phase = .review
        state.take = nil
        #expect(state.primaryTitle == "dictation.insert")
        #expect(state.hint == "dictation.hint_select")
        #expect(state.showsClear)
        state.selectedID = 1
        #expect(state.primaryTitle == "dictation.insert_all")
    }

    @Test func pauseTip_showsOnlyWhileATakeHasNoText() {
        var state = OpenCodeDictationCardState(phase: .recording, take: OpenCodeDictationCardTake(startedAt: start))
        #expect(state.showsPauseTip)

        state.take?.volatile = " "
        #expect(state.showsPauseTip)

        state.take?.volatile = "Run"
        #expect(state.showsPauseTip == false)

        state.take?.volatile = ""
        state.phase = .transcribing
        #expect(state.showsPauseTip == false)
    }

    @Test func clock_padsMinutesAndSeconds() {
        #expect(OpenCodeDictationCardState.clock(0) == "00:00")
        #expect(OpenCodeDictationCardState.clock(61.9) == "01:01")
        #expect(OpenCodeDictationCardState.clock(-4) == "00:00")
        #expect(OpenCodeDictationCardState.clock(.nan) == "00:00")
        #expect(OpenCodeDictationCardState(phase: .review, recordings: recordings(2)).totalSeconds == 122)
    }

    @Test func recordingDescription_readsPositionCountAndText() {
        #expect(
            OpenCodeDictationCardCopy.recordingDescription(position: 2, count: 4, text: "Open a PR")
                == "2 of 4: Open a PR"
        )
    }

    @Test func composerAction_routesUnavailableRecoveryByReason() {
        // The composer action is not Equatable; its description names the case.
        func route(_ action: OpenCodeDictationCardAction, _ phase: OpenCodeDictationCardPhase) -> String {
            String(describing: OpenCodeSessionComposer.composerAction(action, unavailable: phase))
        }
        #expect(route(.unavailableAction, .unavailable(.permissionDenied)) == "dictationOpenSettings")
        #expect(route(.unavailableAction, .unavailable(.modelDownloadFailed)) == "dictationDownload")
        #expect(route(.unavailableAction, .unavailable(.recognizerError(""))) == "dictationRetry")
        #expect(route(.close, .unavailable(.permissionDenied)) == "dictationCancel")
        #expect(route(.insert, .review) == "dictation(OpenCode_Mobile.OpenCodeDictationCardAction.insert)")
    }

    // MARK: - Transcript

    @Test func transcriptPieces_putTheTakeInPlaceOfTheRecordingItReplaces() {
        let live = OpenCodeDictationTranscript.Live(replacesID: 2, committed: "new", volatile: "", listening: false)
        let pieces = OpenCodeDictationTranscriptPiece.pieces(recordings: recordings(3), live: live)

        #expect(pieces.map(\.text) == ["Recording 1", "new", "Recording 3"])

        let appended = OpenCodeDictationTranscriptPiece.pieces(
            recordings: recordings(1),
            live: OpenCodeDictationTranscript.Live(replacesID: nil, committed: "", volatile: "", listening: true)
        )
        #expect(appended.map(\.text) == ["Recording 1", "Listening…"])
    }

    /// The transcript exactly as drawn.
    private func joined(
        before: String = "", after: String = "", recordings: [OpenCodeDictationCardRecording] = [],
        heard: String? = nil, listening: Bool = true
    ) -> String {
        OpenCodeDictationTranscriptPiece.joined(OpenCodeDictationTranscriptPiece.pieces(
            recordings: recordings,
            live: heard.map { .init(replacesID: nil, committed: $0, volatile: "", listening: listening) },
            draftBefore: before,
            draftAfter: after
        ))
    }

    @Test func transcript_continuesTheDraftAtTheCursor() {
        #expect(joined(before: "I had never", heard: "seen it") == "I had never seen it Listening…")
        #expect(joined(before: "Fix the", after: " please", heard: "bug", listening: false) == "Fix the bug please")
        #expect(joined(before: "Hi\n", recordings: recordings(1)) == "Hi\nRecording 1")
        // The preview reads as the text that Insert makes.
        #expect(joined(before: "Hello", after: " there", heard: "big", listening: false)
            == DictationInsertion.splice("big", into: "Hello there", at: 5).text)
    }

    @Test func transcript_putsListeningOnItsOwnLineUntilSomethingIsHeard() {
        #expect(joined(before: "I had never", heard: "") == "I had never\nListening…")
        #expect(joined(before: "Hi\n", heard: "") == "Hi\nListening…")
        #expect(joined(heard: "") == "Listening…")
        #expect(joined(before: "Fix the", after: " please", heard: "") == "Fix the Listening… please")
    }

    @Test func transcriptRanges_skipTheDraft() {
        let pieces = OpenCodeDictationTranscriptPiece.pieces(
            recordings: recordings(1), live: nil, draftBefore: "Hé", draftAfter: " end"
        )
        let ranges = OpenCodeDictationTranscriptPiece.recordingRanges(pieces)
        #expect(ranges.map(\.id) == [1])
        #expect(ranges.map(\.range) == [3 ..< 14])
    }

    @Test func transcriptRanges_countUTF16WithOneSpaceBetweenPieces() {
        let pieces = [
            OpenCodeDictationTranscriptPiece(kind: .recording(id: 7, text: "Hé 👋")),
            OpenCodeDictationTranscriptPiece(kind: .recording(id: 8, text: "ok")),
        ]
        let ranges = OpenCodeDictationTranscriptPiece.recordingRanges(pieces)

        #expect(ranges.map(\.id) == [7, 8])
        #expect(ranges.map(\.range) == [0 ..< 5, 6 ..< 8])
    }

    @Test func transcriptHit_findsARecordingButNeverTheTake() {
        let rects: [Int: [CGRect]] = [
            1: [CGRect(x: 0, y: 0, width: 50, height: 20)],
            OpenCodeDictationTranscriptPiece.liveRangeID: [CGRect(x: 60, y: 0, width: 50, height: 20)],
        ]

        #expect(OpenCodeDictationTranscriptLayout.hit(rects, at: CGPoint(x: 10, y: 10)) == 1)
        #expect(OpenCodeDictationTranscriptLayout.hit(rects, at: CGPoint(x: 70, y: 10)) == nil)
        #expect(OpenCodeDictationTranscriptLayout.hit(rects, at: CGPoint(x: 10, y: 80)) == nil)
    }
}

struct DictationDotFieldGeometryTests {
    @Test func grid_fillsTheWidthAtTheUnitPitchAndCentres() {
        let grid = DictationDotFieldGeometry.grid(width: 320, height: 100)

        #expect(grid.columns == 60)
        #expect(grid.rows == 19)
        #expect(abs(grid.inset.x - (320 - 5.25 * 60) / 2) < 0.001)
        #expect(DictationDotFieldGeometry.grid(width: 0, height: 100).columns == 0)
    }

    @Test func radius_staysWithinTheCapAndGrowsWithAmplitude() {
        let grid = DictationDotFieldGeometry.grid(width: 320, height: 100)
        let cap = DictationDotFieldGeometry.maxRadiusFraction * DictationDotFieldGeometry.unit
        var quiet: CGFloat = 0
        var loud: CGFloat = 0
        for column in 0 ..< grid.columns {
            for row in 0 ..< grid.rows {
                let low = DictationDotFieldGeometry.radius(column: column, row: row, in: grid, seconds: 1.7, amplitude: 0)
                let high = DictationDotFieldGeometry.radius(column: column, row: row, in: grid, seconds: 1.7, amplitude: 1)
                #expect(low >= 0 && low <= cap + 0.0001)
                #expect(high >= low - 0.0001 && high <= cap + 0.0001)
                quiet += low
                loud += high
            }
        }
        #expect(loud > quiet * 1.3)
    }

    @Test func radius_isZeroForAnEmptyGrid() {
        let grid = DictationDotFieldGeometry.grid(width: 2, height: 2)
        #expect(DictationDotFieldGeometry.radius(column: 0, row: 0, in: grid, seconds: 0, amplitude: 1) == 0)
    }

    @Test func fold_settlesOverItsDuration() {
        #expect(DictationDotFieldGeometry.foldRemaining(secondsSinceDone: 0) == 1)
        #expect(abs(DictationDotFieldGeometry.foldRemaining(secondsSinceDone: 0.325) - 0.5) < 0.001)
        #expect(DictationDotFieldGeometry.foldRemaining(secondsSinceDone: 0.65) == 0)
        #expect(DictationDotFieldGeometry.foldRemaining(secondsSinceDone: 5) == 0)
    }

    @Test func reducedMotion_stepsTheLevelCoarsely() {
        #expect(DictationDotFieldGeometry.steppedAmplitude(0.1) == 0)
        #expect(DictationDotFieldGeometry.steppedAmplitude(0.3) == 0.25)
        #expect(DictationDotFieldGeometry.steppedAmplitude(0.9) == 1)
        #expect(DictationDotFieldGeometry.steppedAmplitude(4) == 1)
    }

    @Test func smoother_attacksFastAndReleasesSlowly() {
        let smoother = DictationLevelSmoother()
        _ = smoother.advance(to: 1, at: 0)
        let rise = smoother.advance(to: 1, at: 0.05)
        #expect(rise > 0.5)

        _ = smoother.advance(to: 1, at: 1)
        let fall = 1 - smoother.advance(to: 0, at: 1.05)
        #expect(fall < rise)
    }

    @Test func reviewMark_hasTheTableOfDotsInsideItsBox() {
        let dots = DictationReviewMarkGeometry.dots
        #expect(dots.count == DictationReviewMarkGeometry.columns.reduce(0, +))
        #expect(dots.count == 41)
        let box = CGRect(origin: .zero, size: DictationReviewMarkGeometry.size)
        for dot in dots {
            #expect(dot.radius > 0)
            #expect(box.insetBy(dx: -0.5, dy: -0.5).contains(CGPoint(x: dot.center.x + dot.radius, y: dot.center.y)))
            #expect(box.contains(CGPoint(x: dot.center.x, y: dot.center.y - dot.radius)))
        }
        // The middle column: seven dots centred on the box, smaller away from the centre.
        let middle = dots.filter { abs($0.center.x - (1.5 + 2.9 * 3)) < 0.001 }
        #expect(middle.count == 7)
        #expect(middle.map(\.radius).max() == 1.38)
    }
}
