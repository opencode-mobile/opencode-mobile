import SwiftUI

/// How one part of a component moves: "How something moves" in the spec.
struct DSMove: Decodable, Sendable, Equatable {
    enum Curve: String, Decodable { case out, inOut, standard, accelerate }

    enum Kind: Equatable {
        case time(seconds: Double, Curve)
        /// `swing` is how long one swing takes without damping.
        case spring(swing: Double, damping: Double)
    }

    let kind: Kind
    /// How long it waits, from the start of the movement before it. Nil starts it when that one has ended.
    let after: Double?

    private enum CodingKeys: String, CodingKey { case ms, curve, spring, damping, after }

    init(from decoder: any Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        after = try container.decodeIfPresent(Double.self, forKey: .after).map { $0 / 1000 }
        if let swing = try container.decodeIfPresent(Double.self, forKey: .spring) {
            kind = try .spring(swing: swing / 1000, damping: container.decode(Double.self, forKey: .damping))
        } else {
            kind = try .time(seconds: container.decode(Double.self, forKey: .ms) / 1000, container.decodeIfPresent(Curve.self, forKey: .curve) ?? .standard)
        }
    }

    /// Nil is at once.
    var animation: Animation? {
        switch kind {
        case .time(seconds: 0, _): nil
        case let .time(seconds, .out): .easeOut(duration: seconds)
        case let .time(seconds, .inOut): .easeInOut(duration: seconds)
        case let .time(seconds, .standard): .timingCurve(0.4, 0, 0.2, 1, duration: seconds)
        case let .time(seconds, .accelerate): .timingCurve(0.4, 0, 1, 1, duration: seconds)
        case let .spring(swing, damping): .spring(response: swing, dampingFraction: damping)
        }
    }
}
