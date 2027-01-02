import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

/// A cell is as tall as the row drawn in it. A row can change height after it was measured (a
/// table that learns its width), and SwiftUI does not always tell the cell. The row then ran on
/// under the rows below it for as long as it stayed on screen.
@Suite(.serialized)
@MainActor
struct MessageListTimelineHostRowContentTests {
    enum Reply: String, CaseIterable {
        case tables, thoughtAndTable, thoughtToolAndTables, codeAndDiff, quoteAndLists, links

        var blocks: [SessionChatTimelineBlock] {
            let table = """
            | Problem | Where | State |
            |---|---|---|
            | The button on a dark picture has black words in the light style | All three platforms | Not decided yet |
            | The refresh disc appears all at once where it should fade in | Android | Noted with a likely one-line fix |
            """
            let prose = "Plain words that wrap over a few lines, so that the reply is taller than one line of text is."
            let thought = SessionChatTimelineBlock.reasoning(blockID: "thought", text: "Thinking", isStreaming: false, durationMs: 6_700)
            let tool = SessionChatTimelineBlock.toolCard(
                blockID: "tool",
                card: SessionChatToolCardBlock(toolName: "shell", status: .completed, title: .verbatim("Shell"), subtitle: .verbatim("ls"))
            )
            return switch self {
            case .tables: [text("a", table), text("b", prose), text("c", table)]
            case .thoughtAndTable: [thought, text("a", table)]
            case .thoughtToolAndTables: [thought, text("a", table), tool, text("b", prose), text("c", table)]
            case .codeAndDiff:
                [thought, text("a", "```swift\nlet a = 1\nlet b = 2\n```"), text("b", "```diff\n+ added\n- removed\n```")]
            case .quoteAndLists:
                [thought, text("a", "> \(prose)\n\n- \(prose)\n  - \(prose)\n\n1. \(prose)\n\n> \(table.replacing("\n", with: "\n> "))")]
            case .links: [thought, text("a", "\(prose) https://example.com/library"), text("b", table)]
            }
        }

        private func text(_ id: String, _ markdown: String) -> SessionChatTimelineBlock {
            .text(blockID: id, text: markdown, renderedMarkdown: OpenCodeRenderedMarkdownParser.parse(markdown, variant: .assistantMessage))
        }
    }

    @Test(arguments: Reply.allCases)
    func aReplyIsAsTallAsItsContent(reply: Reply) async throws {
        let prompt = SessionChatTimelineBlock.text(blockID: "prompt", text: "Give me a link", renderedMarkdown: nil)
        let rows = [
            SessionChatRow(id: "reply", role: .assistant, text: "", metadataLabel: "", blocks: reply.blocks),
            SessionChatRow(id: "prompt", role: .user, text: "Give me a link", metadataLabel: "", blocks: [prompt]),
        ]
        let host = UIHostingController(rootView: timeline(rows).openCodeTheme())
        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: 390, height: 844))
        window.windowScene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
        window.rootViewController = host
        window.makeKeyAndVisible()
        defer {
            window.isHidden = true
            window.rootViewController = nil
        }

        for _ in 0..<12 {
            await withCheckedContinuation { done in RowContentFrame.next { done.resume() } }
        }

        let cells = Self.cells(in: host.view).filter { !$0.isHidden && $0.itemID != nil }
        #expect(Set(cells.compactMap(\.itemID)) == ["reply", "prompt"])
        for cell in cells {
            let content = cell.contentView.systemLayoutSizeFitting(
                CGSize(width: cell.bounds.width, height: 0),
                withHorizontalFittingPriority: .required,
                verticalFittingPriority: .fittingSizeLevel
            ).height
            #expect(abs(cell.bounds.height - content) <= 1, "\(cell.itemID ?? ""): cell \(cell.bounds.height), content \(content)")
        }
    }

    private func timeline(_ rows: [SessionChatRow]) -> SessionChatTimelineView {
        SessionChatTimelineView(props: SessionChatTimelineViewProps(
            timeline: .ready,
            messages: rows,
            timelineFrame: TimelineFrame(
                frameRevision: 1,
                rows: [],
                insertedRowIDs: Set(rows.map(\.id)),
                changedRowIDs: [],
                removedRowIDs: [],
                layoutChangedRowIDs: [],
                grewBottomRowIDs: [],
                decorateRowIDs: [],
                isRequired: true
            ),
            isRefreshing: false,
            errorMessage: nil,
            onRefresh: {},
            onMessageActionsTap: { _ in }
        ))
    }

    private static func cells(in view: UIView) -> [MessageListTimelineHostCell] {
        ((view as? MessageListTimelineHostCell).map { [$0] } ?? []) + view.subviews.flatMap(cells)
    }
}

/// Calls back on the next display frame.
@MainActor
private final class RowContentFrame: NSObject {
    private let done: () -> Void

    private init(_ done: @escaping () -> Void) {
        self.done = done
    }

    static func next(_ done: @escaping () -> Void) {
        CADisplayLink(target: RowContentFrame(done), selector: #selector(step(_:))).add(to: .main, forMode: .common)
    }

    @objc private func step(_ link: CADisplayLink) {
        link.invalidate()
        done()
    }
}
