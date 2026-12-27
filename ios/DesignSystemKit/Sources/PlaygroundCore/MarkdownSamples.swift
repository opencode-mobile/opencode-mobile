import DesignSystemKit
import Foundation

/// The sample texts of the spec, each with the document the apps' parser makes of it.
public enum MarkdownSamples {
    /// A sample that cannot be drawn says why, in its own place.
    public struct Missing: Error, Equatable {
        public let reason: String
    }

    static let all = Result { try decode(DSLibrary.sample("markdown")) }

    public static func named(_ name: String) -> Result<DSMarkdownDocument, Missing> { named(name, in: all) }

    static func named(_ name: String, in samples: Result<[String: DSMarkdownDocument], any Error>) -> Result<DSMarkdownDocument, Missing> {
        switch samples {
        case let .success(all): all[name].map { .success($0) } ?? .failure(Missing(reason: "The spec has no sample \"\(name)\"."))
        case let .failure(error): .failure(Missing(reason: "The samples cannot be read: \(error.localizedDescription)"))
        }
    }

    /// The words of the link to `destination`.
    public static func label(of destination: String, in document: DSMarkdownDocument) -> String {
        func find(_ inlines: [DSMarkdownInline]) -> String? {
            inlines.lazy.compactMap { inline -> String? in
                switch inline {
                case let .link(address, children): address == destination ? inline.plain : find(children)
                case let .emphasis(children), let .strong(children): find(children)
                default: nil
                }
            }.first
        }
        return document.blocks.lazy.flatMap(\.texts).compactMap(find).first ?? destination
    }

    static func decode(_ data: Data) throws -> [String: DSMarkdownDocument] {
        try JSONDecoder().decode([String: Sample].self, from: data).mapValues(\.document.mapped)
    }

    private struct Sample: Decodable { let document: Document }

    private struct Document: Decodable {
        let blocks: [Block]
        let direction: String?

        var mapped: DSMarkdownDocument { DSMarkdownDocument(blocks.map(\.mapped), direction: direction.flatMap(DSMarkdownDocument.Direction.init(rawValue:))) }
    }

    private struct Words: Decodable { let inlines: [Inline] }
    private struct Row: Decodable { let cells: [Words] }

    /// One type for every kind, so what is not known still has its text.
    private struct Block: Decodable {
        struct Line: Decodable { let kind, text: String }

        let type: String
        let level, start: Int?
        let inlines: [Inline]?
        let items: [Words]?
        let code, text: String?
        let lines: [Line]?
        let header: Row?
        let rows: [Row]?

        var mapped: DSMarkdownBlock {
            let words = (inlines ?? []).map(\.mapped), items = (items ?? []).map { $0.inlines.map(\.mapped) }
            switch type {
            case "heading": return .heading(level: level ?? 1, words)
            case "bulletList": return .bulletList(items)
            case "orderedList": return .orderedList(start: start ?? 1, items)
            case "blockquote": return .blockquote(words)
            case "codeBlock": return .codeBlock(code ?? "")
            case "diffBlock": return .diffBlock((lines ?? []).map(Self.diff))
            case "table": return .table(header: Self.cells(header), rows: (rows ?? []).map(Self.cells))
            case "thematicBreak": return .thematicBreak
            default: return .paragraph(words.isEmpty ? [.text(text ?? code ?? "")] : words)
            }
        }

        private static func cells(_ row: Row?) -> [[DSMarkdownInline]] { (row?.cells ?? []).map { $0.inlines.map(\.mapped) } }

        private static func diff(_ line: Line) -> DSMarkdownBlock.DiffLine {
            switch line.kind {
            case "Header": .header(line.text)
            case "Added": .added(line.text)
            case "Deleted": .deleted(line.text)
            default: .context(line.text)
            }
        }
    }

    private struct Inline: Decodable {
        let type: String
        let text, code, destination, alt: String?
        let children: [Inline]?

        var mapped: DSMarkdownInline {
            let children = (children ?? []).map(\.mapped)
            return switch type {
            case "emphasis": .emphasis(children)
            case "strong": .strong(children)
            case "code": .code(code ?? "")
            case "link": .link(destination: destination ?? "", children)
            case "imageAlt": .imageAlt(alt ?? "")
            case "softBreak": .softBreak
            case "hardBreak": .hardBreak
            default: .text(text ?? code ?? alt ?? "")
            }
        }
    }
}

private extension DSMarkdownBlock {
    var texts: [[DSMarkdownInline]] {
        switch self {
        case let .heading(_, words), let .paragraph(words), let .blockquote(words): [words]
        case let .bulletList(items), let .orderedList(_, items): items
        case let .table(header, rows): header + rows.flatMap(\.self)
        case .codeBlock, .diffBlock, .thematicBreak: []
        }
    }
}
