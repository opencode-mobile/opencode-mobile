import DesignSystemKit
import SwiftUI

enum OpenCodeCodeSnippetSurface {
    /// Raised fill for a snippet sitting on the page background.
    case raised
    /// Base fill for a snippet sitting on a raised card.
    case base
    /// Code surface of a syntax preset, given by its resolved syntax tokens: the editor
    /// background when the preset has one, else the base fill.
    case syntaxPreset([String: String])
}

/// Monospace command or code block. Syntax colors stay in an attributed string.
struct OpenCodeCodeSnippet: View {
    private let runs: [DSCodeSnippet.Run]
    var surface: OpenCodeCodeSnippetSurface

    init(_ code: String, surface: OpenCodeCodeSnippetSurface = .raised) {
        precondition(!code.isEmpty)
        runs = [DSCodeSnippet.Run(code)]
        self.surface = surface
    }

    init(_ code: AttributedString, surface: OpenCodeCodeSnippetSurface = .base) {
        precondition(!String(code.characters).isEmpty)
        runs = code.runs.map { DSCodeSnippet.Run(String(code[$0.range].characters), color: $0.foregroundColor) }
        self.surface = surface
    }

    var body: some View {
        DSCodeSnippet(runs: runs, codeColors: ownGround.map { DSCodeSnippet.CodeColors(ground: $0) }, copy: .none, lines: .wrap, look: look)
            .openCodeLibraryFixedText()
    }

    private var look: DSCodeSnippetLook? {
        if case .raised = surface { nil } else { .own("opencode.quiet") }
    }

    private var ownGround: Color? {
        guard case let .syntaxPreset(tokens) = surface else { return nil }
        return OpenCodeCodeColors.backgroundHex(in: tokens).map(Color.init(hex:))
    }
}

#Preview("Code Snippet") {
    VStack(alignment: .leading, spacing: 12) {
        OpenCodeCodeSnippet("opencode serve")
        OpenCodeCodeSnippet("opencode2 pair", surface: .base)
    }
    .padding()
    .openCodeTheme()
}
