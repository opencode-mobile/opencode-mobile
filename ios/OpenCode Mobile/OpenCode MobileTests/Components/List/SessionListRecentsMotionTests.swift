import Testing
@testable import OpenCode_Mobile

struct SessionListRecentsMotionTests {
    private let recents = SessionListMode.recents(removals: [:], clockEpochMs: 1_700_000_000_000)

    @Test func recentsAnimatesARowThatLeaves() {
        let animation = SessionListRecentsMotion.animation(mode: recents, from: recent(["a", "b", "c"]), to: recent(["a", "c"]))
        #expect(animation != nil)
    }

    @Test func recentsAnimatesARowThatComesBack() {
        let animation = SessionListRecentsMotion.animation(mode: recents, from: recent(["a", "c"]), to: recent(["a", "b", "c"]))
        #expect(animation != nil)
    }

    @Test func recentsAnimatesAMove() {
        let animation = SessionListRecentsMotion.animation(mode: recents, from: recent(["a", "b"]), to: recent(["b", "a"]))
        #expect(animation != nil)
    }

    @Test func sameRowsDoNotAnimate() {
        let animation = SessionListRecentsMotion.animation(mode: recents, from: recent(["a", "b"]), to: recent(["a", "b"]))
        #expect(animation == nil)
    }

    @Test func firstRowsDoNotAnimate() {
        let animation = SessionListRecentsMotion.animation(mode: recents, from: [], to: recent(["a", "b"]))
        #expect(animation == nil)
    }

    @Test func otherStylesDoNotAnimate() {
        let allSessions = SessionListMode.allSessions(removals: [:], clockEpochMs: 1_700_000_000_000)
        #expect(SessionListRecentsMotion.animation(mode: .timeLadder, from: recent(["a", "b"]), to: recent(["a"])) == nil)
        #expect(SessionListRecentsMotion.animation(mode: allSessions, from: recent(["a", "b"]), to: recent(["a"])) == nil)
    }

    private func recent(_ ids: [String]) -> [HomeSessionLadderSection<SessionListSession>] {
        [HomeSessionLadderSection(id: "recent", kind: .recent, title: "Recent", items: ids.map(session))]
    }

    private func session(_ id: String) -> SessionListSession {
        SessionListSession(
            id: id,
            title: id,
            worktree: "/a",
            letter: "A",
            letterAccent: .violet,
            subtitle: "/a",
            status: .idle,
            caption: "",
            updatedAtEpochMs: 1_700_000_000_000
        )
    }
}
