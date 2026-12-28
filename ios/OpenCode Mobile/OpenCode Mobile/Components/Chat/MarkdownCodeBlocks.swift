import OpenCodeMarkdownCore
import SwiftUI
import UIKit

private struct MarkdownCodeBlockTapActionKey: EnvironmentKey {
    static let defaultValue: ((String) -> Void)? = nil
}

extension EnvironmentValues {
    /// Set by a message that offers actions: tapping or long-pressing a code
    /// or diff block calls it with the block's text.
    var markdownCodeBlockTapAction: ((String) -> Void)? {
        get { self[MarkdownCodeBlockTapActionKey.self] }
        set { self[MarkdownCodeBlockTapActionKey.self] = newValue }
    }
}

/// Bounds of the code and diff blocks in a message that offers actions, so a
/// secondary click on the message can tell which block it landed on.
private struct MarkdownCodeBlockBoundsKey: PreferenceKey {
    static let defaultValue: [(code: String, bounds: Anchor<CGRect>)] = []

    static func reduce(
        value: inout [(code: String, bounds: Anchor<CGRect>)],
        nextValue: () -> [(code: String, bounds: Anchor<CGRect>)]
    ) {
        value.append(contentsOf: nextValue())
    }
}

extension View {
    /// A secondary click on a rendered message opens its actions with what the
    /// pointer is over: a code or diff block offers its own copy, like a tap on it.
    func openCodeMessageSecondaryClick(_ action: @escaping (OpenCodeMessageTapTarget) -> Void) -> some View {
        overlayPreferenceValue(MarkdownCodeBlockBoundsKey.self) { blocks in
            GeometryReader { proxy in
                let frames = blocks.map { (code: $0.code, frame: proxy[$0.bounds]) }
                Color.clear.openCodeSecondaryClick(at: { point in
                    let block = frames.last { $0.frame.contains(point) }
                    action(block.map { .codeBlock($0.code) } ?? .text)
                })
            }
        }
    }
}

struct MarkdownCodeBlockView: View {
    let language: String?
    let code: String
    let spans: [NativeCodeSpan]
    let style: MarkdownStyle

    var body: some View {
        MarkdownCodeFrame(label: MarkdownCodeLanguage.shared.displayName(language: language), code: code, style: style) { _ in
            DeferredHighlightedCodeText(
                code: code,
                spans: spans,
                forcePlain: OpenCodeRenderedMarkdown.forcePlainStreamingCode(isStreaming: style.isStreaming, codeLength: code.count)
            )
            // Both ways: with little height a text would otherwise cut its last lines.
            .fixedSize()
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
        }
    }
}

struct MarkdownDiffBlockView: View {
    let lines: [NativeDiffLine]
    let style: MarkdownStyle
    @Environment(\.openCodeTextScale) private var textScale

    var body: some View {
        MarkdownCodeFrame(
            label: MarkdownCodeLanguage.shared.displayName(language: "diff"),
            code: lines.map(\.text).joined(separator: "\n"),
            style: style
        ) { width in
            MarkdownDiffRowsLayout(minWidth: width) {
                ForEach(lines.indices, id: \.self) { index in
                    let line = lines[index]
                    Text(NativeMarkdownAttributedString.scaledCode(
                        NativeMarkdownAttributedString.code(line.text, spans: line.spans),
                        scale: textScale
                    ))
                    .openCodeFont(.code)
                    .fixedSize(horizontal: true, vertical: false)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 1)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(diffLineBackground(line.kind))
                }
            }
            .padding(.vertical, 8)
        }
    }

    private func diffLineBackground(_ kind: NativeDiffLineKind) -> Color {
        switch kind {
        case .added:
            OpenCodeColors.diffAdd.opacity(0.18)
        case .deleted:
            OpenCodeColors.diffDelete.opacity(0.16)
        case .header:
            OpenCodeColors.syntaxDiffUnknown.opacity(0.14)
        case .context:
            Color.clear
        }
    }
}

/// Lines of a diff, all as wide as the widest one and never narrower than the block.
private struct MarkdownDiffRowsLayout: Layout {
    let minWidth: CGFloat

    func sizeThatFits(proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let sizes = subviews.map { $0.sizeThatFits(.unspecified) }
        return CGSize(width: max(minWidth, sizes.map(\.width).max() ?? 0), height: sizes.reduce(0) { $0 + $1.height })
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var y = bounds.minY
        for subview in subviews {
            let height = subview.sizeThatFits(.unspecified).height
            subview.place(
                at: CGPoint(x: bounds.minX, y: y),
                anchor: .topLeading,
                proposal: ProposedViewSize(width: bounds.width, height: height)
            )
            y += height
        }
    }
}

/// The frame of a code block or diff: a header with `label` and a copy button over code that
/// scrolls sideways. With no label there is no header, and the button sits beside the first line.
/// `content` gets the width the code shows in.
struct MarkdownCodeFrame<Content: View>: View {
    let label: String?
    let code: String
    let style: MarkdownStyle
    @ViewBuilder let content: (CGFloat) -> Content

    static var cornerRadius: CGFloat { 8 }
    private static var headerHeight: CGFloat { 32 }

    @State private var width: CGFloat = 0
    @State private var hasMore = false
    @Environment(\.openCodeTextScale) private var textScale

    var body: some View {
        let surface = OpenCodeColors.codeBackground(or: style.codeSurface)
        let shape = RoundedRectangle(cornerRadius: Self.cornerRadius)
        Group {
            if let label {
                VStack(alignment: .leading, spacing: 0) {
                    HStack(spacing: 0) {
                        Text(verbatim: label)
                            .font(.system(size: 12 * textScale, weight: .medium))
                            .foregroundStyle(OpenCodeColors.codeChrome)
                            .lineLimit(1)
                            .frame(maxWidth: .infinity, alignment: .leading)
                        copyButton
                    }
                    .padding(.leading, 12)
                    .padding(.trailing, 2)
                    .frame(minHeight: Self.headerHeight)
                    Rectangle()
                        .fill(OpenCodeColors.markdownCodeBorder)
                        .frame(height: 1)
                    scroller(surface)
                }
            } else {
                HStack(alignment: .top, spacing: 0) {
                    scroller(surface)
                    copyButton
                        .padding(.top, 4)
                        .padding(.trailing, 2)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(surface)
        .clipShape(shape)
        .overlay { shape.strokeBorder(OpenCodeColors.markdownCodeBorder, lineWidth: 1) }
        .modifier(MarkdownCodeBlockTapTarget(code: code))
        // Code reads left to right regardless of the app's layout direction.
        .environment(\.layoutDirection, .leftToRight)
    }

    private var copyButton: some View {
        MarkdownCopyCodeButton(code: code, color: OpenCodeColors.codeChrome, height: Self.headerHeight)
    }

    /// Scrolls the code sideways, with a fade at the right edge while there is more to see.
    private func scroller(_ surface: Color) -> some View {
        ScrollView(.horizontal, showsIndicators: true) {
            content(width)
                .onGeometryChange(for: Bool.self) { proxy in
                    guard let visible = proxy.bounds(of: .scrollView(axis: .horizontal)) else { return false }
                    return visible.maxX < proxy.size.width - 1
                } action: { hasMore = $0 }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        .overlay(alignment: .trailing) {
            if hasMore {
                LinearGradient(colors: [surface.opacity(0), surface], startPoint: .leading, endPoint: .trailing)
                    .frame(width: 36)
                    .allowsHitTesting(false)
            }
        }
    }
}

private struct MarkdownCopyCodeButton: View {
    let code: String
    let color: Color
    let height: CGFloat

    @State private var copies = 0
    @State private var showsCopied = false

    var body: some View {
        Button {
            UIPasteboard.general.string = code
            copies += 1
        } label: {
            OpenCodeIconImage(icon: showsCopied ? .check : .contentCopy, size: 16)
                .foregroundStyle(color)
                .frame(width: 36, height: height)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text("session_chat_sheet.message_actions.copy_code_block"))
        .task(id: copies) {
            guard copies > 0 else { return }
            showsCopied = true
            // Cancelled by another copy, which then keeps the mark up, or by leaving the screen.
            guard (try? await Task.sleep(for: .seconds(1.5))) != nil else { return }
            showsCopied = false
        }
    }
}

/// Makes a code or diff block its own tap target when the message offers
/// actions: a tap or long-press flashes the block and passes its text on.
/// Inner gestures win over the bubble's long-press, and the horizontal
/// scroll still cancels a tap that turns into a swipe.
private struct MarkdownCodeBlockTapTarget: ViewModifier {
    let code: String

    @Environment(\.markdownCodeBlockTapAction) private var tapAction
    @State private var isHighlighted = false

    func body(content: Content) -> some View {
        if let tapAction {
            content
                .overlay {
                    RoundedRectangle(cornerRadius: MarkdownCodeFrame<EmptyView>.cornerRadius)
                        .fill(OpenCodeColors.textStrong.opacity(isHighlighted ? 0.08 : 0))
                        .allowsHitTesting(false)
                }
                .contentShape(RoundedRectangle(cornerRadius: MarkdownCodeFrame<EmptyView>.cornerRadius))
                .anchorPreference(key: MarkdownCodeBlockBoundsKey.self, value: .bounds) { [(code, $0)] }
                .onTapGesture { open(tapAction) }
                .onLongPressGesture { open(tapAction) }
                .accessibilityAction(named: "Code block actions") { open(tapAction) }
        } else {
            content
        }
    }

    private func open(_ tapAction: (String) -> Void) {
        isHighlighted = true
        // Fade on the next turn so the highlighted frame is committed first.
        DispatchQueue.main.async {
            withAnimation(.easeOut(duration: 0.3)) { isHighlighted = false }
        }
        tapAction(code)
    }
}

/// Applies prepared spans on first paint. Large streaming fences stay plain
/// via `forcePlain`. When colored, do not stack `.foregroundStyle` on the
/// attributed Text — SwiftUI double-paints and glyphs look corrupted.
private struct DeferredHighlightedCodeText: View {
    let code: String
    let spans: [NativeCodeSpan]
    let forcePlain: Bool
    @Environment(\.openCodeTextScale) private var textScale

    var body: some View {
        if forcePlain {
            Text(code)
                .openCodeFont(.code)
                .foregroundStyle(OpenCodeColors.codeText)
        } else {
            Text(NativeMarkdownAttributedString.scaledCode(
                NativeMarkdownAttributedString.code(code, spans: spans),
                scale: textScale
            ))
            .openCodeFont(.code)
        }
    }
}

extension OpenCodeRenderedMarkdown {
    /// Format-always / color-later: never strip prepared spans while streaming.
    static func forcePlainStreamingCode(isStreaming _: Bool, codeLength _: Int) -> Bool {
        false
    }
}
