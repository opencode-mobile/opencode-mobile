import SwiftUI

extension LayoutDirection {
    /// The direction of the first letter. Nil without a letter, as in a number or an emoji.
    init?(firstLetterOf words: String) {
        let letters: Set<Unicode.GeneralCategory> = [.uppercaseLetter, .lowercaseLetter, .titlecaseLetter, .modifierLetter, .otherLetter]
        guard let first = words.unicodeScalars.first(where: { letters.contains($0.properties.generalCategory) }) else { return nil }
        // Hebrew, Arabic, Syriac, Thaana, N'Ko and what follows them, then the forms of Hebrew and Arabic letters.
        self = switch first.value {
        case 0x0590 ... 0x08FF, 0xFB1D ... 0xFDFF, 0xFE70 ... 0xFEFF, 0x10800 ... 0x10FFF, 0x1E800 ... 0x1EFFF: .rightToLeft
        default: .leftToRight
        }
    }

    /// SwiftUI takes the direction of every line from that line's own letters. An invisible mark in front gives a line this one.
    var mark: String { self == .rightToLeft ? "\u{200F}" : "\u{200E}" }

    /// `words` with a mark before each line that would read the other way.
    func leading(_ words: String) -> String {
        let lines = words.split(omittingEmptySubsequences: false, whereSeparator: \.isNewline)
        guard lines.contains(where: { turns(String($0)) }) else { return words }
        return lines.map { turns(String($0)) ? mark + $0 : String($0) }.joined(separator: "\n")
    }

    func turns(_ line: String) -> Bool { !line.isEmpty && (LayoutDirection(firstLetterOf: line) ?? .leftToRight) != self }
}

extension DSMarkdownDocument {
    /// The one it was given, or that of its first letter outside of code.
    var ownDirection: LayoutDirection? {
        if let direction { return direction == .rtl ? .rightToLeft : .leftToRight }
        for block in blocks {
            let lines: [[DSMarkdownInline]] = switch block {
            case let .heading(_, words), let .paragraph(words), let .blockquote(words): [words]
            case let .bulletList(items), let .orderedList(_, items): items
            case let .table(header, rows): header + rows.joined()
            case .codeBlock, .diffBlock, .thematicBreak: []
            }
            if let found = LayoutDirection(firstLetterOf: lines.map(\.withoutCode).joined(separator: " ")) { return found }
        }
        return nil
    }
}

private extension [DSMarkdownInline] {
    var withoutCode: String {
        map {
            switch $0 {
            case .code: " "
            case let .emphasis(children), let .strong(children): children.withoutCode
            case let .link(_, children) where !children.isEmpty: children.withoutCode
            default: $0.plain
            }
        }.joined()
    }
}

extension EnvironmentValues {
    /// The direction of a document that has one of its own, for every line in it.
    @Entry var dsDocumentDirection: LayoutDirection?
}

extension View {
    /// What is typed in a field starts at the app's side, whatever its language. Left alone, the system puts Latin text at the left of a
    /// field in an Arabic app, where the placeholder was at the right. Before iOS 26 SwiftUI has no way to say this, and it stays there.
    @ViewBuilder func dsStartsWithTheApp(_ alignment: TextAlignment = .leading) -> some View {
        if #available(iOS 26, macOS 26, *) {
            multilineTextAlignment(alignment).multilineTextAlignment(strategy: .layoutBased)
        } else {
            multilineTextAlignment(alignment)
        }
    }
}
