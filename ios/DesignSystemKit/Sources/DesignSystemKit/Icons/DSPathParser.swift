import SwiftUI

/// SVG path data to a SwiftUI path: M, L, H, V, C, S, Q, T, A and Z, absolute and relative.
struct DSPathParser {
    struct Failure: Error { let data: String }

    static func path(_ data: String) throws -> Path {
        var parser = DSPathParser(data: data)
        return try parser.parse()
    }

    private let data: String
    private let characters: [Character]
    private var index = 0
    private var path = Path()
    private var current = CGPoint.zero
    private var start = CGPoint.zero
    /// The last control point, for the smooth commands S and T.
    private var control: CGPoint?

    private init(data: String) {
        self.data = data
        characters = Array(data)
    }

    private mutating func parse() throws -> Path {
        var command: Character?
        var previous: Character = " "
        while skipSeparators() {
            if characters[index].isLetter {
                command = characters[index]
                index += 1
            }
            guard let active = command else { throw Failure(data: data) }
            try run(active, after: previous)
            previous = Character(active.uppercased())
            // Coordinates that follow a move without a new letter are lines; none can follow a close.
            switch active {
            case "M": command = "L"
            case "m": command = "l"
            case "Z", "z": command = nil
            default: break
            }
        }
        return path
    }

    private mutating func run(_ command: Character, after previous: Character) throws {
        let origin = command.isLowercase ? current : .zero
        var nextControl: CGPoint?
        switch command.uppercased() {
        case "M":
            current = try point(from: origin)
            start = current
            path.move(to: current)
        case "L":
            try line(to: point(from: origin))
        case "H":
            try line(to: CGPoint(x: origin.x + number(), y: current.y))
        case "V":
            try line(to: CGPoint(x: current.x, y: origin.y + number()))
        case "C", "S":
            let first = try command.uppercased() == "C" ? point(from: origin) : reflected(if: "CS".contains(previous))
            let second = try point(from: origin)
            current = try point(from: origin)
            path.addCurve(to: current, control1: first, control2: second)
            nextControl = second
        case "Q", "T":
            let middle = try command.uppercased() == "Q" ? point(from: origin) : reflected(if: "QT".contains(previous))
            current = try point(from: origin)
            path.addQuadCurve(to: current, control: middle)
            nextControl = middle
        case "A":
            let radii = try CGSize(width: number(), height: number())
            let rotation = try number() * .pi / 180
            let large = try flag()
            let sweep = try flag()
            try arc(to: point(from: origin), radii: radii, rotation: rotation, large: large, sweep: sweep)
        case "Z":
            path.closeSubpath()
            current = start
        default:
            throw Failure(data: data)
        }
        control = nextControl
    }

    private mutating func line(to point: CGPoint) {
        path.addLine(to: point)
        current = point
    }

    private func reflected(if continues: Bool) -> CGPoint {
        guard continues, let control else { return current }
        return CGPoint(x: 2 * current.x - control.x, y: 2 * current.y - control.y)
    }

    /// An elliptical arc as cubic curves (SVG 1.1, appendix F.6).
    private mutating func arc(to end: CGPoint, radii: CGSize, rotation: CGFloat, large: Bool, sweep: Bool) {
        let from = current
        guard from != end else { return }
        var rx = abs(radii.width), ry = abs(radii.height)
        guard rx > 0, ry > 0 else { return line(to: end) }

        let cosR = cos(rotation), sinR = sin(rotation)
        let dx = (from.x - end.x) / 2, dy = (from.y - end.y) / 2
        let x1 = cosR * dx + sinR * dy, y1 = cosR * dy - sinR * dx
        let excess = x1 * x1 / (rx * rx) + y1 * y1 / (ry * ry)
        if excess > 1 {
            rx *= excess.squareRoot()
            ry *= excess.squareRoot()
        }
        let denominator = rx * rx * y1 * y1 + ry * ry * x1 * x1
        let factor = max(0, (rx * rx * ry * ry - denominator) / denominator).squareRoot() * (large == sweep ? -1 : 1)
        let cx = factor * rx * y1 / ry, cy = -factor * ry * x1 / rx
        let center = CGPoint(x: cosR * cx - sinR * cy + (from.x + end.x) / 2, y: sinR * cx + cosR * cy + (from.y + end.y) / 2)

        let startAngle = atan2((y1 - cy) / ry, (x1 - cx) / rx)
        var delta = atan2((-y1 - cy) / ry, (-x1 - cx) / rx) - startAngle
        if sweep, delta < 0 { delta += 2 * .pi }
        if !sweep, delta > 0 { delta -= 2 * .pi }

        let transform = CGAffineTransform(a: rx * cosR, b: rx * sinR, c: -ry * sinR, d: ry * cosR, tx: center.x, ty: center.y)
        let count = max(1, Int((abs(delta) / (.pi / 2)).rounded(.up)))
        let step = delta / CGFloat(count)
        let handle = 4 / 3 * tan(step / 4)
        for segment in 0 ..< count {
            let a = startAngle + CGFloat(segment) * step, b = a + step
            path.addCurve(
                to: segment == count - 1 ? end : CGPoint(x: cos(b), y: sin(b)).applying(transform),
                control1: CGPoint(x: cos(a) - handle * sin(a), y: sin(a) + handle * cos(a)).applying(transform),
                control2: CGPoint(x: cos(b) + handle * sin(b), y: sin(b) - handle * cos(b)).applying(transform)
            )
        }
        current = end
    }

    private mutating func point(from origin: CGPoint) throws -> CGPoint {
        let x = try number(), y = try number()
        return CGPoint(x: origin.x + x, y: origin.y + y)
    }

    /// Moves past spaces and commas. False at the end of the data.
    private mutating func skipSeparators() -> Bool {
        while index < characters.count, characters[index].isWhitespace || characters[index] == "," { index += 1 }
        return index < characters.count
    }

    /// Arc flags are one digit and may touch the next number.
    private mutating func flag() throws -> Bool {
        guard skipSeparators(), "01".contains(characters[index]) else { throw Failure(data: data) }
        defer { index += 1 }
        return characters[index] == "1"
    }

    private mutating func number() throws -> CGFloat {
        guard skipSeparators() else { throw Failure(data: data) }
        var text = ""
        var hasPoint = false
        while index < characters.count {
            let character = characters[index]
            let startsNumber = text.isEmpty || text.last == "e"
            switch character {
            case "0" ... "9": break
            case "-", "+": if !startsNumber { return try value(text) }
            case ".":
                if hasPoint { return try value(text) }
                hasPoint = true
            case "e", "E": hasPoint = true
            default: return try value(text)
            }
            text.append(character == "E" ? "e" : character)
            index += 1
        }
        return try value(text)
    }

    private func value(_ text: String) throws -> CGFloat {
        guard let value = Double(text) else { throw Failure(data: data) }
        return value
    }
}
