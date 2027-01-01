import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

/// #1431: a long permission request scrolls inside its card instead of pushing it off screen.
@MainActor
struct OpenCodeComposerPermissionTests {
    private static let script = (1 ... 60).map { "echo line \($0)" }.joined(separator: "\n")

    private func composer(
        patterns: [String] = [],
        files: [String] = [],
        always: [String] = ["node *"]
    ) -> some View {
        OpenCodeSessionComposer(
            state: .permission(.init(
                requestID: "request",
                sessionID: "session",
                permission: "bash",
                patterns: patterns,
                files: files.map { .init(path: $0, additions: 1, deletions: 1) },
                alwaysPatterns: always,
                attribution: .init(sessionID: "child", letter: "G", summary: "general · subagent wants to run")
            )),
            onAction: { _ in }
        )
        .ignoresSafeArea()
    }

    private func height(_ view: some View, offered: CGFloat) -> CGFloat {
        UIHostingController(rootView: view).sizeThatFits(in: CGSize(width: 390, height: offered)).height
    }

    @Test(arguments: [320, 500, 800] as [CGFloat]) func longCommand_fitsTheScreen(offered: CGFloat) {
        #expect(height(composer(patterns: [Self.script]), offered: offered) <= offered + 0.5)
    }

    @Test func manyFiles_fitTheScreen() {
        #expect(height(composer(files: (1 ... 60).map { "src/file-\($0).ts" }), offered: 800) <= 800.5)
    }

    @Test func longAlwaysPatterns_fitTheScreen() {
        #expect(height(composer(patterns: ["ls"], always: (1 ... 200).map { "command-\($0) *" }), offered: 800) <= 800.5)
    }

    @Test func shortCommand_keepsItsNaturalHeight() {
        let short = composer(patterns: ["git status"])
        #expect(abs(height(short, offered: 800) - height(short, offered: 2000)) < 1)
    }
}
