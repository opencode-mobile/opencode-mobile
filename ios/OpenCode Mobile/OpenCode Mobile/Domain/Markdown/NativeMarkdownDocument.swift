import Foundation
import OpenCodeMarkdownCore

// Rendered Markdown document model: the data the shared KMP parser returns. The SwiftUI
// rendering lives in Components/Chat/OpenCodeRenderedMarkdown.swift.

enum OpenCodeRenderedMarkdownVariant: String, CaseIterable, Sendable {
    case assistantMessage
    case outgoingMessage
    case standalone
}

enum OpenCodeRenderedMarkdownDetector: Sendable {
    nonisolated static func shouldRender(_ text: String) -> Bool {
        MarkdownInputProbe.record(.detect, text)
        return OpenCodeMarkdownDetector.shared.shouldRender(text: text)
    }
}

/// Test seam: sees every text handed to the markdown detector and parser, so a test can check
/// that the hidden part of a cut message never reaches them (#1043). Nothing observes outside
/// tests.
nonisolated enum MarkdownInputProbe {
    enum Stage: Sendable {
        case detect
        case parse
    }

    typealias Observer = @Sendable (Stage, String) -> Void

    private static let lock = NSLock()
    nonisolated(unsafe) private static var observers: [UUID: Observer] = [:]

    static func observe(_ observer: @escaping Observer) -> UUID {
        let id = UUID()
        lock.lock()
        observers[id] = observer
        lock.unlock()
        return id
    }

    static func stopObserving(_ id: UUID) {
        lock.lock()
        observers[id] = nil
        lock.unlock()
    }

    static func record(_ stage: Stage, _ text: String) {
        lock.lock()
        let current = observers.isEmpty ? [] : Array(observers.values)
        lock.unlock()
        for observer in current {
            observer(stage, text)
        }
    }
}

nonisolated struct NativeMarkdownDocument: Decodable, Sendable {
    let renderTreeVersion: Int
    let sourceHash: Int
    let blocks: [NativeMarkdownBlock]
    let diagnostics: [NativeMarkdownDiagnostic]
    /// The text's own direction, "rtl" or "ltr", from its first letter outside code; nil when it
    /// has none (markdown-core `MarkdownDocument.direction`).
    let direction: String?
    /// The pull requests and issues linked in the text, once each, in reading order (markdown-core
    /// `MarkdownDocument.links`); Session Chat shows them as Link Cards.
    let links: [NativeLinkPreview]

    init(
        renderTreeVersion: Int = 1,
        sourceHash: Int,
        blocks: [NativeMarkdownBlock],
        diagnostics: [NativeMarkdownDiagnostic] = [],
        direction: String? = nil,
        links: [NativeLinkPreview] = []
    ) {
        self.renderTreeVersion = renderTreeVersion
        self.sourceHash = sourceHash
        self.blocks = blocks
        self.diagnostics = diagnostics
        self.direction = direction
        self.links = links
    }

    private enum CodingKeys: String, CodingKey {
        case renderTreeVersion
        case sourceHash
        case blocks
        case diagnostics
        case direction
        case links
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        renderTreeVersion = try container.decode(Int.self, forKey: .renderTreeVersion)
        sourceHash = try container.decode(Int.self, forKey: .sourceHash)
        blocks = try container.decode([NativeMarkdownBlock].self, forKey: .blocks)
        diagnostics = try container.decode([NativeMarkdownDiagnostic].self, forKey: .diagnostics)
        direction = try container.decodeIfPresent(String.self, forKey: .direction)
        links = try container.decodeIfPresent([NativeLinkPreview].self, forKey: .links) ?? []
    }

    var isLikelyExpandable: Bool { Self.visualLines(blocks) > 6 }

    private static func visualLines(_ blocks: [NativeMarkdownBlock]) -> Int {
        blocks.reduce(0) { total, block in
            switch block {
            case .codeBlock(_, let code, _):
                total + code.components(separatedBy: "\n").count + 1
            case .diffBlock(let lines):
                total + lines.count + 1
            case .table(_, let rows, _):
                total + rows.count + 2
            case .bulletList(let items), .orderedList(_, let items):
                total + items.reduce(0) { $0 + 1 + visualLines($1.blocks) }
            case .blockquote(let blocks):
                total + 1 + visualLines(blocks)
            case .heading:
                total + 2
            case .paragraph, .thematicBreak:
                total + 1
            }
        }
    }

    /// The same document with other blocks: everything read from the text itself stays.
    func replacingBlocks(
        _ blocks: [NativeMarkdownBlock],
        renderTreeVersion: Int? = nil,
        diagnostics: [NativeMarkdownDiagnostic]? = nil
    ) -> NativeMarkdownDocument {
        NativeMarkdownDocument(
            renderTreeVersion: renderTreeVersion ?? self.renderTreeVersion,
            sourceHash: sourceHash,
            blocks: blocks,
            diagnostics: diagnostics ?? self.diagnostics,
            direction: direction,
            links: links
        )
    }
}

/// What a Link Card points at (markdown-core `MarkdownLinkKind`).
nonisolated enum NativeLinkKind: String, Decodable, Sendable {
    case pullRequest = "PullRequest"
    case issue = "Issue"
    case repository = "Repository"
    case file = "File"
    case folder = "Folder"
    case release = "Release"
    case commit = "Commit"
    case discussion = "Discussion"
    case localServer = "LocalServer"
    case web = "Web"
}

/// One web link in a message, as a Link Card shows it (markdown-core `MarkdownLinkPreview`).
nonisolated struct NativeLinkPreview: Decodable, Hashable, Sendable, Identifiable {
    /// The destination as written, opened on tap.
    let url: String
    /// The link text when it names something; else a name made from the address.
    let title: String
    /// Where the link leads. It starts with the real host, or names a GitHub repository.
    let place: String
    /// The site's own name, such as `example.com` for `docs.example.com`: its badge letter and color.
    let site: String
    let kind: NativeLinkKind

    var id: String { url }
}

nonisolated enum NativeMarkdownBlock: Decodable, Sendable {
    case paragraph([NativeMarkdownInline])
    case heading(level: Int, inlines: [NativeMarkdownInline])
    case blockquote([NativeMarkdownBlock])
    case bulletList([NativeMarkdownListItem])
    case orderedList(start: Int, items: [NativeMarkdownListItem])
    case codeBlock(language: String?, code: String, spans: [NativeCodeSpan])
    case diffBlock([NativeDiffLine])
    case table(header: [[NativeMarkdownInline]], rows: [[[NativeMarkdownInline]]], alignments: [NativeMarkdownTableAlignment])
    case thematicBreak

    private enum CodingKeys: String, CodingKey {
        case type
        case inlines
        case level
        case items
        case start
        case language
        case code
        case lines
        case spans
        case header
        case rows
        case blocks
        case alignments
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        let type = try container.decode(String.self, forKey: .type)

        switch type {
        case "paragraph":
            self = .paragraph(try container.decode([NativeMarkdownInline].self, forKey: .inlines))
        case "heading":
            self = .heading(
                level: try container.decode(Int.self, forKey: .level),
                inlines: try container.decode([NativeMarkdownInline].self, forKey: .inlines)
            )
        case "blockquote":
            self = .blockquote(try container.decode([NativeMarkdownBlock].self, forKey: .blocks))
        case "bulletList":
            self = .bulletList(try container.decode([NativeMarkdownListItem].self, forKey: .items))
        case "orderedList":
            self = .orderedList(
                start: try container.decode(Int.self, forKey: .start),
                items: try container.decode([NativeMarkdownListItem].self, forKey: .items)
            )
        case "codeBlock":
            self = .codeBlock(
                language: try container.decodeIfPresent(String.self, forKey: .language),
                code: try container.decode(String.self, forKey: .code),
                spans: try container.decode([NativeCodeSpan].self, forKey: .spans)
            )
        case "diffBlock":
            self = .diffBlock(try container.decode([NativeDiffLine].self, forKey: .lines))
        case "table":
            let header = try container.decode(NativeMarkdownTableRow.self, forKey: .header)
            let rows = try container.decode([NativeMarkdownTableRow].self, forKey: .rows)
            self = .table(
                header: header.cells.map(\.inlines),
                rows: rows.map { row in row.cells.map(\.inlines) },
                alignments: try container.decodeIfPresent([NativeMarkdownTableAlignment].self, forKey: .alignments) ?? []
            )
        case "thematicBreak":
            self = .thematicBreak
        default:
            throw DecodingError.dataCorruptedError(
                forKey: .type,
                in: container,
                debugDescription: "Unsupported markdown block type: \(type)"
            )
        }
    }
}

nonisolated struct NativeMarkdownListItem: Decodable, Sendable {
    /// The item's first paragraph; empty when it starts with another kind of block.
    var inlines: [NativeMarkdownInline]
    /// What follows inside the item: nested lists, code, further paragraphs.
    var blocks: [NativeMarkdownBlock] = []
    /// Whether a task item (`- [x]`) is done; nil for an ordinary item.
    var checked: Bool? = nil
}

nonisolated enum NativeMarkdownTableAlignment: String, Decodable, Sendable {
    case start = "Start"
    case center = "Center"
    case end = "End"
}

/// One code block with what is needed to color it.
nonisolated struct NativeMarkdownCode: Sendable {
    let language: String?
    let code: String
    let spans: [NativeCodeSpan]
}

/// As markdown-core `codeBlocks` and `mapCodeBlocks`: code inside list items and quotes counts too.
nonisolated extension [NativeMarkdownBlock] {
    /// Every code block in reading order.
    var codeBlocks: [NativeMarkdownCode] {
        flatMap { block -> [NativeMarkdownCode] in
            switch block {
            case .codeBlock(let language, let code, let spans):
                [NativeMarkdownCode(language: language, code: code, spans: spans)]
            case .bulletList(let items), .orderedList(_, let items):
                items.flatMap(\.blocks.codeBlocks)
            case .blockquote(let blocks):
                blocks.codeBlocks
            default:
                []
            }
        }
    }

    /// The same blocks with new spans for each code block `spans` returns some for; it gets the
    /// block's place in `codeBlocks`.
    func mappingCodeSpans(_ spans: (Int, NativeMarkdownCode) -> [NativeCodeSpan]?) -> [NativeMarkdownBlock] {
        var index = 0
        return mappingCodeSpans(from: &index, spans)
    }

    private func mappingCodeSpans(
        from index: inout Int,
        _ spans: (Int, NativeMarkdownCode) -> [NativeCodeSpan]?
    ) -> [NativeMarkdownBlock] {
        var output: [NativeMarkdownBlock] = []
        output.reserveCapacity(count)
        for block in self {
            switch block {
            case .codeBlock(let language, let code, let old):
                let new = spans(index, NativeMarkdownCode(language: language, code: code, spans: old))
                index += 1
                output.append(.codeBlock(language: language, code: code, spans: new ?? old))
            case .bulletList(let items):
                output.append(.bulletList(Self.mappingItems(items, from: &index, spans)))
            case .orderedList(let start, let items):
                output.append(.orderedList(start: start, items: Self.mappingItems(items, from: &index, spans)))
            case .blockquote(let blocks):
                output.append(.blockquote(blocks.mappingCodeSpans(from: &index, spans)))
            default:
                output.append(block)
            }
        }
        return output
    }

    private static func mappingItems(
        _ items: [NativeMarkdownListItem],
        from index: inout Int,
        _ spans: (Int, NativeMarkdownCode) -> [NativeCodeSpan]?
    ) -> [NativeMarkdownListItem] {
        var output = items
        for item in output.indices {
            output[item].blocks = output[item].blocks.mappingCodeSpans(from: &index, spans)
        }
        return output
    }
}

struct NativeMarkdownTableRow: Decodable, Sendable {
    let cells: [NativeMarkdownTableCell]
}

struct NativeMarkdownTableCell: Decodable, Sendable {
    let inlines: [NativeMarkdownInline]
}

nonisolated enum NativeMarkdownInline: Decodable, Sendable {
    case text(String)
    case emphasis([NativeMarkdownInline])
    case strong([NativeMarkdownInline])
    case strikethrough([NativeMarkdownInline])
    case code(String)
    case link(destination: String, children: [NativeMarkdownInline])
    case imageAlt(String)
    case softBreak
    case hardBreak

    private enum CodingKeys: String, CodingKey {
        case type
        case text
        case children
        case code
        case destination
        case alt
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        let type = try container.decode(String.self, forKey: .type)

        switch type {
        case "text":
            self = .text(try container.decode(String.self, forKey: .text))
        case "emphasis":
            self = .emphasis(try container.decode([NativeMarkdownInline].self, forKey: .children))
        case "strong":
            self = .strong(try container.decode([NativeMarkdownInline].self, forKey: .children))
        case "strikethrough":
            self = .strikethrough(try container.decode([NativeMarkdownInline].self, forKey: .children))
        case "code":
            self = .code(try container.decode(String.self, forKey: .code))
        case "link":
            self = .link(
                destination: try container.decode(String.self, forKey: .destination),
                children: try container.decode([NativeMarkdownInline].self, forKey: .children)
            )
        case "imageAlt":
            self = .imageAlt(try container.decode(String.self, forKey: .alt))
        case "softBreak":
            self = .softBreak
        case "hardBreak":
            self = .hardBreak
        default:
            throw DecodingError.dataCorruptedError(
                forKey: .type,
                in: container,
                debugDescription: "Unsupported markdown inline type: \(type)"
            )
        }
    }
}

nonisolated struct NativeCodeSpan: Decodable, Hashable, Sendable {
    let start: Int
    let end: Int
    let role: NativeCodeTokenRole
}

nonisolated enum NativeCodeTokenRole: String, CaseIterable, Decodable, Hashable, Sendable {
    case plain = "Plain"
    case comment = "Comment"
    case keyword = "Keyword"
    case string = "String"
    case number = "Number"
    case type = "Type"
    case function = "Function"
    case property = "Property"
    case variable = "Variable"
    case constant = "Constant"
    case operatorToken = "Operator"
    case punctuation = "Punctuation"
    case tag = "Tag"
    case attribute = "Attribute"
    case inserted = "Inserted"
    case deleted = "Deleted"
    case warning = "Warning"
    case critical = "Critical"
}

nonisolated struct NativeDiffLine: Decodable, Sendable {
    let kind: NativeDiffLineKind
    let text: String
    let spans: [NativeCodeSpan]
}

nonisolated enum NativeDiffLineKind: String, Decodable, Sendable {
    case context = "Context"
    case added = "Added"
    case deleted = "Deleted"
    case header = "Header"
}

nonisolated struct NativeMarkdownDiagnostic: Decodable, Sendable {
    let kind: String
    let message: String
}
