import Foundation
import Testing
@testable import OpenCode_Mobile

/// #1374: a directory is logged as a token that still tells which lines are about the same one.
struct DiagnosticLogPathTests {
    @Test func theSameDirectoryKeepsItsToken() {
        let token = DiagnosticLogPath.token("/Users/example/project")

        #expect(token.wholeMatch(of: #/dir-[0-9a-f]{8}/#) != nil)
        #expect(DiagnosticLogPath.token(" /Users/example/project/ ") == token)
        #expect(DiagnosticLogPath.token("/Users/example/other") != token)
    }

    @Test func noDirectoryIsADash() {
        #expect(DiagnosticLogPath.token(nil) == "-")
        #expect(DiagnosticLogPath.token(" ") == "-")
    }

    @Test func tokensMatchAcrossRestartsButNotAcrossInstalls() throws {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("diagnostic-log-salt-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: directory) }
        let file = directory.appendingPathComponent(DiagnosticLogPathTokens.fileName)
        let first = DiagnosticLogPathTokens(saltURL: file).token("/repo")

        #expect(DiagnosticLogPathTokens(saltURL: file).token("/repo") == first)
        #expect(DiagnosticLogPathTokens(saltURL: directory.appendingPathComponent("other")).token("/repo") != first)
        #expect(DiagnosticLogPathTokens(saltURL: nil).token("/repo") != first)
    }

    @Test func keysBuiltFromADirectoryCarryItsToken() {
        let token = DiagnosticLogPath.token("/Users/example/project")
        let target = SseSubscribeTargets.Target(path: "event", directory: "/Users/example/project")
        let project = HomeProject(
            key: "path:/Users/example/project",
            projectID: nil,
            displayName: "project",
            memberPaths: ["/Users/example/project"],
            isRepository: false,
            worktrees: []
        )

        #expect(target.logKey == "event:\(token)")
        #expect(SseSubscribeTargets.logKey(target.key) == "event:\(token)")
        #expect(SseSubscribeTargets.logKey("api/event") == "api/event")
        #expect(project.logKey == "path:\(token)")
        // The export's address masking leaves the tokens readable.
        #expect(FeedbackLogRedactor().redact("target=\(target.logKey) end") == "target=event:\(token) end")
    }
}
