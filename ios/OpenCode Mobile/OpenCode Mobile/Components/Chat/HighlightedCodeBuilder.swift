import Foundation
import SwiftUI

nonisolated extension NativeCodeTokenRole {
    /// Paint order of overlapping spans: a higher priority paints later and wins.
    var stylePriority: Int {
        switch self {
        case .punctuation:
            0
        case .operatorToken:
            1
        case .plain:
            2
        case .variable:
            3
        case .property, .attribute:
            4
        case .function:
            5
        case .number:
            6
        case .constant:
            7
        case .string:
            8
        case .comment:
            9
        case .keyword:
            10
        case .type:
            11
        case .tag:
            12
        case .inserted:
            14
        case .deleted:
            15
        case .warning:
            16
        case .critical:
            17
        }
    }
}

nonisolated extension Array where Element == NativeCodeSpan {
    /// Spans in the order they are painted: by priority, then wider first, then by position.
    func sortedForPainting() -> [NativeCodeSpan] {
        sorted {
            let leftPriority = $0.role.stylePriority
            let rightPriority = $1.role.stylePriority
            if leftPriority != rightPriority { return leftPriority < rightPriority }
            let leftWidth = $0.end - $0.start
            let rightWidth = $1.end - $1.start
            if leftWidth != rightWidth { return leftWidth > rightWidth }
            if $0.start != $1.start { return $0.start < $1.start }
            return $0.end < $1.end
        }
    }
}

/// Code text flattened to one painted role per UTF-16 unit, so two versions of a code block
/// can be compared without building attributed text.
nonisolated struct HighlightedCodeLayout: Equatable, Sendable {
    /// `roles` value of a unit no span paints.
    static let unpainted: Int8 = -1
    static let roleTable = NativeCodeTokenRole.allCases
    private static let roleIndex: [NativeCodeTokenRole: Int8] = Dictionary(
        uniqueKeysWithValues: roleTable.enumerated().map { ($0.element, Int8($0.offset)) }
    )

    let units: [UInt16]
    /// Index into `roleTable` per unit, or `unpainted`.
    let roles: [Int8]

    /// Span offsets are UTF-16 (the shared highlighter reports Kotlin string offsets). A span
    /// with an edge inside a character (a surrogate pair, CR LF, a combining sequence) paints
    /// nothing.
    init(code: String, spans: [NativeCodeSpan]) {
        let units = Array(code.utf16)
        var roles = [Int8](repeating: Self.unpainted, count: units.count)
        if !spans.isEmpty, !units.isEmpty {
            let isCharacterStart = Self.characterStarts(units)
            for span in spans.sortedForPainting() {
                let start = max(0, min(span.start, units.count))
                let end = max(start, min(span.end, units.count))
                guard start < end,
                      isCharacterStart[start],
                      isCharacterStart[end],
                      let role = Self.roleIndex[span.role]
                else { continue }
                for index in start..<end {
                    roles[index] = role
                }
            }
        }
        self.units = units
        self.roles = roles
    }

    /// Units at the start that `other` shares with the same roles, cut back to a line start.
    /// A line start is always a character boundary in both texts, so the attributed text
    /// built for those units is the same in both.
    func reusablePrefix(of other: HighlightedCodeLayout) -> Int {
        let limit = min(units.count, other.units.count)
        var shared = 0
        while shared < limit, units[shared] == other.units[shared], roles[shared] == other.roles[shared] {
            shared += 1
        }
        while shared > 0, units[shared - 1] != Self.lineFeed {
            shared -= 1
        }
        return shared
    }

    private static let lineFeed: UInt16 = 0x0A
    private static let carriageReturn: UInt16 = 0x0D

    /// True at each unit offset where a character starts, and at the end: `units.count + 1`
    /// entries. A character never continues past a line feed, so each line is checked alone:
    /// an ASCII line only joins CR LF, and any other line is split by the standard library.
    private static func characterStarts(_ units: [UInt16]) -> [Bool] {
        var isStart = [Bool](repeating: true, count: units.count + 1)
        var lineStart = 0
        while lineStart < units.count {
            var lineEnd = lineStart
            var isASCII = true
            while lineEnd < units.count {
                let unit = units[lineEnd]
                lineEnd += 1
                if unit >= 0x80 { isASCII = false }
                if unit == lineFeed { break }
            }
            if isASCII {
                if lineEnd - lineStart >= 2, units[lineEnd - 1] == lineFeed, units[lineEnd - 2] == carriageReturn {
                    isStart[lineEnd - 1] = false
                }
            } else {
                for index in (lineStart + 1)..<lineEnd {
                    isStart[index] = false
                }
                var offset = lineStart
                for character in String(decoding: units[lineStart..<lineEnd], as: UTF16.self) {
                    offset += character.utf16.count
                    isStart[min(offset, lineEnd)] = true
                }
            }
            lineStart = lineEnd
        }
        return isStart
    }
}

/// Highlighted code as attributed text. A streaming code block grows by a few lines per
/// frame; `build(_:reusing:)` keeps the attributed text of the unchanged lines and only makes
/// runs for the rest. Comparing text and roles still scans the unchanged prefix.
nonisolated enum HighlightedCodeBuilder {
    struct Built: Sendable {
        let layout: HighlightedCodeLayout
        let text: AttributedString
    }

    struct Style {
        let font: Font
        let plain: Color
        let color: (NativeCodeTokenRole) -> Color
    }

    /// How many leading units of `previous` a build of `layout` would keep; 0 means a full build.
    static func reusableUnits(_ layout: HighlightedCodeLayout, from previous: Built?) -> Int {
        previous.map { layout.reusablePrefix(of: $0.layout) } ?? 0
    }

    static func build(
        _ layout: HighlightedCodeLayout,
        reusing previous: Built? = nil,
        style: Style
    ) -> Built {
        let units = layout.units
        let roles = layout.roles
        var output = AttributedString()
        var start = 0
        if let previous {
            let kept = layout.reusablePrefix(of: previous.layout)
            if kept > 0 {
                output = previous.text
                if kept < previous.layout.units.count {
                    let cut = output.index(
                        output.startIndex,
                        offsetByUnicodeScalars: scalarCount(units[..<kept])
                    )
                    output.removeSubrange(cut..<output.endIndex)
                }
                start = kept
            }
        }

        guard start < units.count else { return Built(layout: layout, text: output) }
        // One attributed string for everything new, painted in a single forward walk.
        var tail = AttributedString(String(decoding: units[start...], as: UTF16.self))
        tail.font = style.font
        tail.foregroundColor = style.plain
        var colors = [Color?](repeating: nil, count: HighlightedCodeLayout.roleTable.count)
        var cursor = tail.startIndex
        var index = start
        while index < units.count {
            let role = roles[index]
            var end = index + 1
            while end < units.count, roles[end] == role {
                end += 1
            }
            let runEnd = tail.index(cursor, offsetByUnicodeScalars: scalarCount(units[index..<end]))
            if role != HighlightedCodeLayout.unpainted {
                let slot = Int(role)
                let color = colors[slot] ?? style.color(HighlightedCodeLayout.roleTable[slot])
                colors[slot] = color
                tail[cursor..<runEnd].foregroundColor = color
            }
            cursor = runEnd
            index = end
        }
        output.append(tail)
        return Built(layout: layout, text: output)
    }

    private static func scalarCount(_ units: ArraySlice<UInt16>) -> Int {
        var count = 0
        for unit in units where !UTF16.isTrailSurrogate(unit) {
            count += 1
        }
        return count
    }
}

/// Bounded most-recently-used store of built code text. A new version of a block replaces the
/// version it was built from, so a streaming block holds one entry however long it streams.
nonisolated final class HighlightedCodeCache<Key: Hashable & Sendable>: @unchecked Sendable {
    /// Shorter code is built whole: single lines (diffs, file views) share indentation, not history.
    static var minimumReusableUnits: Int { 256 }

    private struct Entry {
        let scope: UInt64
        let built: HighlightedCodeBuilder.Built
        var lastUsed: UInt64
    }

    private let lock = NSLock()
    private let maxEntries: Int
    private let maxUnits: Int
    private var entries: [Key: Entry] = [:]
    private var storedUnits = 0
    private var clock: UInt64 = 0

    init(maxEntries: Int = 512, maxUnits: Int = 600_000) {
        self.maxEntries = max(1, maxEntries)
        self.maxUnits = max(1, maxUnits)
    }

    var count: Int {
        lock.lock()
        defer { lock.unlock() }
        return entries.count
    }

    func text(for key: Key) -> AttributedString? {
        lock.lock()
        defer { lock.unlock() }
        guard let entry = entries[key] else { return nil }
        clock += 1
        entries[key]?.lastUsed = clock
        return entry.built.text
    }

    /// The most recent build in `scope` (one palette) that `layout` continues by at least a line.
    func predecessor(of layout: HighlightedCodeLayout, scope: UInt64) -> (key: Key, built: HighlightedCodeBuilder.Built)? {
        guard layout.units.count >= Self.minimumReusableUnits else { return nil }
        lock.lock()
        defer { lock.unlock() }
        var best: (key: Key, entry: Entry)?
        for (key, entry) in entries where entry.scope == scope {
            let previous = entry.built.layout
            guard previous.units.count >= Self.minimumReusableUnits,
                  previous.units.first == layout.units.first,
                  entry.lastUsed > best?.entry.lastUsed ?? 0
            else { continue }
            // Reuse must cover most of the smaller text, or two unrelated blocks that only
            // open alike would replace each other.
            let shared = layout.reusablePrefix(of: previous)
            if shared * 2 >= min(previous.units.count, layout.units.count) {
                best = (key, entry)
            }
        }
        return best.map { ($0.key, $0.entry.built) }
    }

    func store(_ built: HighlightedCodeBuilder.Built, for key: Key, scope: UInt64, replacing replaced: Key? = nil) {
        guard built.layout.units.count <= maxUnits else { return }
        lock.lock()
        defer { lock.unlock() }
        if let replaced { remove(replaced) }
        remove(key)
        clock += 1
        entries[key] = Entry(scope: scope, built: built, lastUsed: clock)
        storedUnits += built.layout.units.count
        while entries.count > maxEntries || storedUnits > maxUnits {
            guard let oldest = entries.min(by: { $0.value.lastUsed < $1.value.lastUsed })?.key else { break }
            remove(oldest)
        }
    }

    func removeAll() {
        lock.lock()
        defer { lock.unlock() }
        entries.removeAll()
        storedUnits = 0
    }

    private func remove(_ key: Key) {
        guard let removed = entries.removeValue(forKey: key) else { return }
        storedUnits -= removed.built.layout.units.count
    }
}
