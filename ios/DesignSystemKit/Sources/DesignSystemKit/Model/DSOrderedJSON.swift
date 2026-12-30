import Foundation

/// JSON with the keys of its objects in file order, which Foundation's decoders do not keep. Only the shape
/// matters here: numbers, texts and words are all `other`.
indirect enum DSOrderedJSON {
    case object([(key: String, value: DSOrderedJSON)])
    case array([DSOrderedJSON])
    case other

    /// Nil when the data is not JSON.
    static func parse(_ data: Data) -> DSOrderedJSON? {
        var parser = Parser(bytes: Array(data))
        return parser.value()
    }

    /// The keys of the object under `name`, or none.
    func keys(of name: String) -> [String] {
        guard case let .object(members) = self, case let .object(inner)? = members.first(where: { $0.key == name })?.value else { return [] }
        return inner.map(\.key)
    }

    private struct Parser {
        let bytes: [UInt8]
        var index = 0

        mutating func value() -> DSOrderedJSON? {
            switch next() {
            case UInt8(ascii: "{"):
                index += 1
                var members: [(key: String, value: DSOrderedJSON)] = []
                while let byte = next(), byte != UInt8(ascii: "}") {
                    guard let key = text(), next() == UInt8(ascii: ":") else { return nil }
                    index += 1
                    guard let member = value() else { return nil }
                    members.append((key, member))
                }
                index += 1
                return .object(members)
            case UInt8(ascii: "["):
                index += 1
                var items: [DSOrderedJSON] = []
                while let byte = next(), byte != UInt8(ascii: "]") {
                    guard let item = value() else { return nil }
                    items.append(item)
                }
                index += 1
                return .array(items)
            case UInt8(ascii: "\""): return text() == nil ? nil : .other
            case nil: return nil
            default:
                let start = index
                while index < bytes.count, !Array(",]} \n\r\t".utf8).contains(bytes[index]) { index += 1 }
                return index > start ? .other : nil
            }
        }

        /// Moves to the next byte that means something. A comma only separates.
        private mutating func next() -> UInt8? {
            while index < bytes.count, Array(", \n\r\t".utf8).contains(bytes[index]) { index += 1 }
            return index < bytes.count ? bytes[index] : nil
        }

        private mutating func text() -> String? {
            guard next() == UInt8(ascii: "\"") else { return nil }
            index += 1
            let start = index
            while index < bytes.count, bytes[index] != UInt8(ascii: "\"") { index += bytes[index] == UInt8(ascii: "\\") ? 2 : 1 }
            guard index < bytes.count else { return nil }
            defer { index += 1 }
            return String(bytes: bytes[start ..< index], encoding: .utf8)
        }
    }
}
