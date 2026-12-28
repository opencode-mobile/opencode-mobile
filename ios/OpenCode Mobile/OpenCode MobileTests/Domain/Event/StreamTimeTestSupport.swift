import Foundation
@testable import OpenCode_Mobile

extension StreamTime {
    /// Stream time running `factor` times faster than the wall clock. The stream's waits keep
    /// their order and ratios, so backoff and recheck tests assert the same things in less time.
    nonisolated static func compressed(_ factor: Int) -> StreamTime {
        let start = ContinuousClock.now
        return StreamTime(
            now: { start + (ContinuousClock.now - start) * factor },
            sleep: { try await Task.sleep(for: $0 / factor) }
        )
    }

    /// This time, noting each wait the stream asks for. Tests check the asked-for wait; how long
    /// it really took depends on how busy the machine is.
    nonisolated func recording(into waits: Locked<[Duration]>) -> StreamTime {
        StreamTime(
            now: now,
            sleep: { duration in
                waits.mutate { $0.append(duration) }
                try await sleep(duration)
            }
        )
    }

    /// Notes each wait the stream asks for and never ends one, so whatever the stream does
    /// next can only come from skipping a wait.
    nonisolated static func held(recording waits: Locked<[Duration]>) -> StreamTime {
        StreamTime(
            now: { ContinuousClock.now },
            sleep: { duration in
                waits.mutate { $0.append(duration) }
                try await Task.sleep(for: .seconds(600))
            }
        )
    }
}
