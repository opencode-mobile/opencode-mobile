import SwiftUI
#if canImport(UIKit)
    import UIKit
#else
    import AppKit
#endif

/// A short piece of code or a command. Inline code copies when pressed; a block has a copy button.
/// Both show the copied state for a moment.
public struct DSCodeSnippet: View {
    public enum Kind: String, CaseIterable, Sendable { case inline, block }
    /// What a line of a block says about itself, as in a diff.
    public enum LineTone: String, CaseIterable, Sendable { case success, danger, muted }

    /// `none` is only the code, which VoiceOver reads as text.
    public enum Copy: String, CaseIterable, Sendable { case button, none }
    /// `wrap` goes on to the next line where a line is too long, inside a word when it has to.
    public enum Lines: String, CaseIterable, Sendable { case scroll, wrap }

    /// A piece of code in a colour of its own, or in that of the rest.
    public struct Run: Equatable, Sendable {
        public let text: String
        public let color: Color?

        public init(_ text: String, color: Color? = nil) {
            self.text = text
            self.color = color
        }
    }

    /// The ground and the words of a syntax theme somebody chose. They are the caller's, and no part of the style.
    public struct CodeColors: Equatable, Sendable {
        public let ground: Color?
        public let text: Color?

        public init(ground: Color? = nil, text: Color? = nil) {
            self.ground = ground
            self.text = text
        }
    }

    private let code: String
    private let runs: [Run]?
    private let codeColors: CodeColors?
    private let copyKind: Copy
    private let wrapping: Lines
    private let look: DSCodeSnippetLook?
    private let kind: Kind
    private let tones: [LineTone?]
    private let copyLabel: String
    private let copiedLabel: String
    @State private var isCopied: Bool
    @State private var copies = 0
    /// The width of the block, which a line with a tone fills.
    @State private var room: CGFloat = 0
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsFillsCell) private var isInGrid

    /// `tones` belong to the lines of a block by their place. The words of the code should say the same, such as with a
    /// plus or a minus: a tone is only drawn. `copyLabel` names the copy action for VoiceOver. `copiedLabel` is spoken, and shown in a block, once
    /// it is done. `isCopied` starts in the copied state, which then stays until the first press. For previews.
    public init(
        _ code: String, kind: Kind = .inline, tones: [LineTone?] = [], codeColors: CodeColors? = nil, lines: Lines = .scroll, look: DSCodeSnippetLook? = nil,
        copyLabel: String, copiedLabel: String, isCopied: Bool = false
    ) {
        self.init(code, nil, codeColors, kind, tones, .button, lines, look, copyLabel, copiedLabel, isCopied)
    }

    /// Code in pieces with colours of their own.
    public init(
        runs: [Run], kind: Kind = .inline, codeColors: CodeColors? = nil, lines: Lines = .scroll, look: DSCodeSnippetLook? = nil, copyLabel: String, copiedLabel: String
    ) {
        self.init(runs.map(\.text).joined(), runs, codeColors, kind, [], .button, lines, look, copyLabel, copiedLabel, false)
    }

    /// A block, with a copy button only where `copy` says so. For code that is only read.
    public init(_ code: String, tones: [LineTone?] = [], codeColors: CodeColors? = nil, copy: Copy, lines: Lines = .scroll, look: DSCodeSnippetLook? = nil) {
        self.init(code, nil, codeColors, .block, tones, copy, lines, look, "", "", false)
    }

    /// The same with pieces in colours of their own.
    public init(runs: [Run], codeColors: CodeColors? = nil, copy: Copy, lines: Lines = .scroll, look: DSCodeSnippetLook? = nil) {
        self.init(runs.map(\.text).joined(), runs, codeColors, .block, [], copy, lines, look, "", "", false)
    }

    private init(
        _ code: String, _ runs: [Run]?, _ codeColors: CodeColors?, _ kind: Kind, _ tones: [LineTone?], _ copyKind: Copy, _ wrapping: Lines,
        _ look: DSCodeSnippetLook?, _ copyLabel: String, _ copiedLabel: String, _ isCopied: Bool
    ) {
        self.code = code
        self.runs = runs
        self.codeColors = codeColors
        self.copyKind = copyKind
        self.wrapping = wrapping
        self.look = look
        self.kind = kind
        self.tones = tones
        self.copyLabel = copyLabel
        self.copiedLabel = copiedLabel
        _isCopied = State(initialValue: isCopied)
    }

    public var body: some View {
        let style = theme.component("codeSnippet", look: look)
        let box = box(style)
        Group {
            switch kind {
            case .inline: inline(box)
            case .block: block(box, padX: style.between("padX") ?? theme.space.lg, padY: style.between("padY") ?? theme.space.md)
            }
        }
        .animation(theme.motion.animation(.quick), value: isCopied)
        .task(id: copies) {
            guard copies > 0 else { return }
            do { try await Task.sleep(for: .seconds(theme.motion.seconds(.slow) * 6)) } catch { return } // Copied again, or gone.
            isCopied = false
        }
    }

    private func box(_ style: DSComponentStyle) -> DSBox {
        var fill = theme.grounds.fill(style.fill("fill"), stroke: style.stroke("stroke"))
        if let ground = codeColors?.ground { fill.background = ground }
        if let text = codeColors?.text { fill.content = text }
        return DSBox(fill, radius: style.radius("radius")).filledExactly
    }

    /// The pieces in their colours, or the code as it is.
    private var words: Text {
        guard let runs else { return Text(code) }
        return Text(runs.reduce(into: AttributedString()) { words, run in
            var piece = AttributedString(run.text)
            piece.foregroundColor = run.color
            words.append(piece)
        })
    }

    private func inline(_ box: DSBox) -> some View {
        Button(action: copy) {
            HStack(spacing: theme.space.xs) {
                words
                    .dsTextStyle(theme.type.code)
                    .multilineTextAlignment(.leading)
                    .environment(\.layoutDirection, .leftToRight)
                    .dsNamesLeast(isInGrid) { DSLongestWord(code, theme.type.code) }
                if isCopied { DSIcon(.check, size: .small) }
            }
            .padding(.horizontal, theme.space.sm)
            .padding(.vertical, theme.space.xxs)
        }
        .buttonStyle(.dsPressable(box))
        .accessibilityLabel(code)
        .accessibilityValue(isCopied ? copiedLabel : "")
        .accessibilityHint(copyLabel)
    }

    @ViewBuilder private func block(_ box: DSBox, padX: CGFloat, padY: CGFloat) -> some View {
        switch copyKind {
        case .none:
            page(box, padX, padY).dsBox(box)
        case .button:
            HStack(alignment: .top, spacing: 0) {
                page(box, padX, padY)
                copyButton(box)
            }
            .dsBox(box)
            .accessibilityElement(children: .contain)
        }
    }

    @ViewBuilder private func page(_ box: DSBox, _ padX: CGFloat, _ padY: CGFloat) -> some View {
        switch wrapping {
        case .scroll:
            // A long line scrolls inside the block and never widens the page.
            ScrollView(.horizontal, showsIndicators: false) { code(padX).padding(.vertical, padY) }
                .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
                .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { room = $0 }
                .environment(\.layoutDirection, .leftToRight)
                .clipShape(dsShape(box.radius))
        case .wrap:
            code(padX)
                .frame(maxWidth: .infinity, alignment: .leading)
                .environment(\.layoutDirection, .leftToRight)
                .padding(.vertical, padY)
        }
    }

    @ViewBuilder private func code(_ padX: CGFloat) -> some View { if tones.isEmpty { line(words, padX) } else { lines(padX) } }

    private func line(_ text: Text, _ padX: CGFloat) -> some View {
        text.dsTextStyle(theme.type.code).multilineTextAlignment(.leading).fixedSize(horizontal: wrapping == .scroll, vertical: true).padding(.horizontal, padX)
    }

    private func lines(_ padX: CGFloat) -> some View {
        let texts = code.split(separator: "\n", omittingEmptySubsequences: false)
        return VStack(alignment: .leading, spacing: 0) {
            ForEach(texts.indices, id: \.self) { index in
                let tone = tones.indices.contains(index) ? tones[index] : nil
                // Without words a line would have no height.
                line(Text(texts[index].isEmpty ? " " : String(texts[index])), padX)
                    .frame(minWidth: room, maxWidth: .infinity, alignment: .leading)
                    .modifier(DSToneLine(tone: tone))
            }
        }
        // As wide as the longest one, which the others fill.
        .fixedSize(horizontal: wrapping == .scroll, vertical: true)
        .accessibilityElement(children: .combine)
    }

    private func copyButton(_ box: DSBox) -> some View {
        let fill = DSFillStyle(background: nil, content: box.fill.content, border: nil, borderWidth: 0)
        return Button(action: copy) {
            HStack(spacing: theme.space.xs) {
                DSIcon(isCopied ? .check : .copy, size: .small)
                if isCopied { Text(copiedLabel).dsTextStyle(theme.type.labelSmall).fixedSize() }
            }
            .padding(.horizontal, theme.space.md)
            .frame(minWidth: theme.size.touch, minHeight: theme.size.touch)
        }
        .buttonStyle(.dsPressable(DSBox(fill, radius: box.radius)))
        .accessibilityLabel(isCopied ? copiedLabel : copyLabel)
    }

    private func copy() {
        #if canImport(UIKit)
            UIPasteboard.general.string = code
        #else
            NSPasteboard.general.clearContents()
            NSPasteboard.general.setString(code, forType: .string)
        #endif
        isCopied = true
        copies += 1
        AccessibilityNotification.Announcement(copiedLabel).post()
    }
}

private struct DSToneLine: ViewModifier {
    let tone: DSCodeSnippet.LineTone?
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        switch tone {
        case nil: content
        case .muted: content.opacity(0.7)
        case .success: content.foregroundStyle(theme.colors.success).background(theme.colors.successSoft)
        case .danger: content.foregroundStyle(theme.colors.dangerText).background(theme.colors.dangerSoft)
        }
    }
}
