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

    private let code: String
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
    public init(_ code: String, kind: Kind = .inline, tones: [LineTone?] = [], copyLabel: String, copiedLabel: String, isCopied: Bool = false) {
        self.code = code
        self.kind = kind
        self.tones = tones
        self.copyLabel = copyLabel
        self.copiedLabel = copiedLabel
        _isCopied = State(initialValue: isCopied)
    }

    public var body: some View {
        let style = theme.component("codeSnippet")
        let box = DSBox(theme.grounds.fill(style.fill("fill"), stroke: style.stroke("stroke")), radius: style.radius("radius"))
        Group {
            switch kind {
            case .inline: inline(box)
            case .block: block(box)
            }
        }
        .animation(theme.motion.animation(.quick), value: isCopied)
        .task(id: copies) {
            guard copies > 0 else { return }
            do { try await Task.sleep(for: .seconds(theme.motion.seconds(.slow) * 6)) } catch { return } // Copied again, or gone.
            isCopied = false
        }
    }

    private func inline(_ box: DSBox) -> some View {
        Button(action: copy) {
            HStack(spacing: theme.space.xs) {
                Text(code)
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

    private func block(_ box: DSBox) -> some View {
        HStack(alignment: .top, spacing: 0) {
            // A long line scrolls inside the block and never widens the page.
            ScrollView(.horizontal, showsIndicators: false) {
                Group { if tones.isEmpty { line(code) } else { lines } }.padding(.vertical, theme.space.md)
            }
            .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { room = $0 }
            .environment(\.layoutDirection, .leftToRight)
            .clipShape(dsShape(box.radius))
            copyButton(box)
        }
        .dsBox(box)
        .accessibilityElement(children: .contain)
    }

    private func line(_ text: String) -> some View {
        Text(text).dsTextStyle(theme.type.code).fixedSize().padding(.horizontal, theme.space.lg)
    }

    private var lines: some View {
        let texts = code.split(separator: "\n", omittingEmptySubsequences: false)
        return VStack(alignment: .leading, spacing: 0) {
            ForEach(texts.indices, id: \.self) { index in
                let tone = tones.indices.contains(index) ? tones[index] : nil
                // Without words a line would have no height.
                line(texts[index].isEmpty ? " " : String(texts[index]))
                    .frame(minWidth: room, maxWidth: .infinity, alignment: .leading)
                    .modifier(DSToneLine(tone: tone))
            }
        }
        // As wide as the longest one, which the others fill.
        .fixedSize()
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
