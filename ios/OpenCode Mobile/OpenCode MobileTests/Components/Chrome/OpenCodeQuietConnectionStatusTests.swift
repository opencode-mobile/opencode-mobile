import Testing

@testable import OpenCode_Mobile

@MainActor
struct OpenCodeQuietConnectionStatusTests {
    /// Reports statuses the way the view does: a new one cancels the last.
    @MainActor
    private final class Harness {
        private let clock = ManualTestClock()
        private let state: OpenCodeQuietConnectionStatusState
        private var task: Task<Void, Never>?
        private var finished = true

        init(_ initial: OpenCodeSessionConnectionStatus) async {
            let clock = clock
            state = OpenCodeQuietConnectionStatusState(
                initial: initial,
                now: { clock.instant },
                sleep: { try await clock.sleep($0) }
            )
            await report(initial)
        }

        func report(_ status: OpenCodeSessionConnectionStatus) async {
            task?.cancel()
            await task?.value
            finished = false
            task = Task {
                try? await state.show(status)
                finished = true
            }
            await settle()
        }

        func elapse(_ duration: Duration) async {
            clock.advance(by: duration)
            await settle()
        }

        func expectShows(
            dot: OpenCodeSessionConnectionStatus,
            text: OpenCodeSessionConnectionStatus?,
            sourceLocation: SourceLocation = #_sourceLocation
        ) {
            let displayed = state.displayed
            #expect(displayed.dot == dot, sourceLocation: sourceLocation)
            #expect((displayed.showsText ? displayed.text : nil) == text, sourceLocation: sourceLocation)
        }

        /// Runs the current report until it is done or asleep on the clock.
        private func settle() async {
            while !finished, clock.pendingSleeps == 0 { await Task.yield() }
        }
    }

    @Test func quickReconnectOnlyChangesTheDot() async {
        let harness = await Harness(.live)
        await harness.report(.connecting)
        harness.expectShows(dot: .connecting, text: nil)
        await harness.elapse(.milliseconds(1_999))
        harness.expectShows(dot: .connecting, text: nil)

        await harness.report(.live)
        harness.expectShows(dot: .live, text: nil)
        await harness.elapse(.seconds(5))
        harness.expectShows(dot: .live, text: nil)
    }

    @Test func slowReconnectShowsTextAfterTwoSeconds() async {
        let harness = await Harness(.live)
        await harness.report(.connecting)
        await harness.elapse(.seconds(2))
        harness.expectShows(dot: .connecting, text: .connecting)

        await harness.elapse(.milliseconds(800))
        await harness.report(.live)
        harness.expectShows(dot: .live, text: nil)
    }

    @Test func textStaysForItsMinimumWithTheDotStillConnecting() async {
        let harness = await Harness(.live)
        await harness.report(.connecting)
        await harness.elapse(.seconds(2))
        await harness.elapse(.milliseconds(100))
        await harness.report(.live)
        await harness.elapse(.milliseconds(699))
        harness.expectShows(dot: .connecting, text: .connecting)
        await harness.elapse(.milliseconds(1))
        harness.expectShows(dot: .live, text: nil)
    }

    @Test func firstConnectionWaitsLikeAReconnect() async {
        let harness = await Harness(.connecting)
        harness.expectShows(dot: .connecting, text: nil)
        await harness.elapse(.seconds(2))
        harness.expectShows(dot: .connecting, text: .connecting)
    }

    @Test(arguments: [OpenCodeSessionConnectionStatus.offline, .authFailed])
    func problemsShowTextWithoutTheConnectingWait(problem: OpenCodeSessionConnectionStatus) async {
        let harness = await Harness(.live)
        await harness.report(problem)
        await harness.elapse(.milliseconds(300))
        harness.expectShows(dot: problem, text: problem)
    }

    @Test func offlineForAMomentOnReturnToTheForegroundShowsNothing() async {
        let harness = await Harness(.live)
        await harness.report(.offline)
        await harness.elapse(.milliseconds(50))
        harness.expectShows(dot: .live, text: nil)
        await harness.report(.connecting)
        await harness.elapse(.seconds(1))
        harness.expectShows(dot: .connecting, text: nil)
        await harness.report(.live)
        harness.expectShows(dot: .live, text: nil)
    }

    @Test func textStaysUpFromOfflineToConnecting() async {
        let harness = await Harness(.live)
        await harness.report(.offline)
        await harness.elapse(.seconds(5))
        await harness.report(.connecting)
        harness.expectShows(dot: .connecting, text: .connecting)
    }
}
