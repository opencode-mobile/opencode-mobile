import Foundation

/// Folds speed variants, marks the models listed by default, and puts the catalog in picker
/// order. Desktop reference: `shown_models` and `order.rs` in the desktop app's pickers.
public enum ModelCatalogShaping {
    /// Providers listed first, in this order; the rest follow A–Z by name.
    public static let popularProviders = [
        "opencode-go", "opencode", "google-ai-plan", "openai", "anthropic",
        "claude-agent", "github-copilot", "google", "openrouter", "vercel",
    ]

    /// Six months, as the desktop app counts them.
    static let recentWindowMs: Double = 6 * 30.436875 * 24 * 3600 * 1000

    public static func shape(_ options: [ModelSelectionOption], now: Date = Date()) -> [ModelSelectionOption] {
        let present = Set(options.map(\.id))
        var shaped = options.map { option -> ModelSelectionOption in
            var option = option
            // A speed whose base model is missing stays a model of its own.
            if let speed = option.speed,
               speed.baseModelID == option.modelID
                || !present.contains("\(option.providerID):\(speed.baseModelID)")
            {
                option.speed = nil
            }
            return option
        }
        let shown = shownByDefault(shaped, nowMs: now.timeIntervalSince1970 * 1000)
        for index in shaped.indices {
            shaped[index].hiddenByDefault = !shown.contains(shaped[index].id)
        }
        return shaped.sorted(by: pickerOrder)
    }

    /// Each provider's newest model per (family, free, speed tier) released in the last six
    /// months, OpenCode's free models, and models with no release date.
    static func shownByDefault(_ options: [ModelSelectionOption], nowMs: Double) -> Set<String> {
        struct Bucket: Hashable {
            let provider: String
            let family: String
            let free: Bool
            let tier: String
        }
        var shown = Set<String>()
        var newest: [Bucket: (released: Int64, id: String)] = [:]
        for option in options where option.speed == nil {
            guard let released = option.releasedAtEpochMs else {
                shown.insert(option.id)
                continue
            }
            if option.isFree { shown.insert(option.id) }
            guard abs(nowMs - Double(released)) < recentWindowMs else { continue }
            let bucket = Bucket(
                provider: option.providerID,
                family: option.family ?? "",
                free: option.isFree,
                tier: speedTier(ofModelID: option.modelID)
            )
            // A tie keeps the first listed.
            if newest[bucket].map({ released > $0.released }) ?? true {
                newest[bucket] = (released, option.id)
            }
        }
        shown.formUnion(newest.values.map(\.id))
        return shown
    }

    static func pickerOrder(_ left: ModelSelectionOption, _ right: ModelSelectionOption) -> Bool {
        if left.providerID != right.providerID {
            let leftRank = popularProviders.firstIndex(of: left.providerID) ?? popularProviders.count
            let rightRank = popularProviders.firstIndex(of: right.providerID) ?? popularProviders.count
            if leftRank != rightRank { return leftRank < rightRank }
            let byName = left.providerLabel.localizedCaseInsensitiveCompare(right.providerLabel)
            if byName != .orderedSame { return byName == .orderedAscending }
            return left.providerID < right.providerID
        }
        return newestFirst(left, right)
    }

    /// Newest release first (no date sorts last), then by the versions the names spell out.
    static func newestFirst(_ left: ModelSelectionOption, _ right: ModelSelectionOption) -> Bool {
        let leftReleased = left.releasedAtEpochMs ?? 0
        let rightReleased = right.releasedAtEpochMs ?? 0
        if leftReleased != rightReleased { return leftReleased > rightReleased }
        let byName = nameVersionOrder(left.modelLabel, right.modelLabel)
        if byName != .orderedSame { return byName == .orderedAscending }
        return left.modelID < right.modelID
    }

    /// Families by name, each family's newest version first: "Opus 5.5" before "Opus 5" and
    /// "Opus 4.8". Versions are runs of digits and dots.
    static func nameVersionOrder(_ left: String, _ right: String) -> ComparisonResult {
        let leftTokens = tokens(left)
        let rightTokens = tokens(right)
        for (lhs, rhs) in zip(leftTokens, rightTokens) {
            switch (lhs, rhs) {
            case let (.text(a), .text(b)):
                if a != b { return a < b ? .orderedAscending : .orderedDescending }
            case let (.number(a), .number(b)):
                if a != b { return a.lexicographicallyPrecedes(b) ? .orderedDescending : .orderedAscending }
            case (.number, .text):
                return .orderedAscending
            case (.text, .number):
                return .orderedDescending
            }
        }
        if leftTokens.count != rightTokens.count {
            return leftTokens.count < rightTokens.count ? .orderedAscending : .orderedDescending
        }
        return left.localizedCaseInsensitiveCompare(right)
    }

    private enum Token: Equatable {
        case text(String)
        case number([Int])
    }

    private static func tokens(_ value: String) -> [Token] {
        var result: [Token] = []
        var index = value.startIndex
        while index < value.endIndex {
            if value[index].isASCIIDigit {
                var run = ""
                while index < value.endIndex, value[index].isASCIIDigit || value[index] == "." {
                    run.append(value[index])
                    index = value.index(after: index)
                }
                result.append(.number(run.split(separator: ".").compactMap { Int($0) }))
            } else {
                var run = ""
                while index < value.endIndex, !value[index].isASCIIDigit {
                    run += value[index].lowercased()
                    index = value.index(after: index)
                }
                result.append(.text(run))
            }
        }
        return result
    }

    private static let speedSuffixes: [(String, String)] = [
        ("-ultra-fast", "ultrafast"), (":ultra-fast", "ultrafast"), ("-ultrafast", "ultrafast"), (":ultrafast", "ultrafast"),
        ("-ultra-speed", "ultraspeed"), (":ultra-speed", "ultraspeed"), ("-ultraspeed", "ultraspeed"), (":ultraspeed", "ultraspeed"),
        ("-high-speed", "highspeed"), (":high-speed", "highspeed"), ("-highspeed", "highspeed"), (":highspeed", "highspeed"),
        ("-fast", "fast"), (":fast", "fast"), ("-priority", "priority"), (":priority", "priority"),
        ("-flex", "flex"), (":flex", "flex"), ("-standby", "standby"), (":standby", "standby"),
    ]

    /// The speed tier a model id spells after dropping `-latest` and dated snapshot suffixes,
    /// or "" for standard speed, so a standalone "-fast" model never hides its standard one.
    public static func speedTier(ofModelID id: String) -> String {
        var stem = String(id.split(separator: "/").last ?? Substring(id)).lowercased()
        while let stripped = strippingSnapshot(stem) {
            stem = stripped
        }
        for (suffix, tier) in speedSuffixes where stem.hasSuffix(suffix) && stem.count > suffix.count {
            return tier
        }
        return ""
    }

    private static func strippingSnapshot(_ value: String) -> String? {
        if value.hasSuffix("-latest"), value.count > 7 { return String(value.dropLast(7)) }
        let patterns = [#"-\d{4}-\d{2}-\d{2}$"#, #"-\d{8}$"#, #"-\d{2}-\d{2}$"#, #"-\d{4}$"#]
        for pattern in patterns {
            if let range = value.range(of: pattern, options: .regularExpression), range.lowerBound > value.startIndex {
                return String(value[..<range.lowerBound])
            }
        }
        return nil
    }
}

private extension Character {
    var isASCIIDigit: Bool { isASCII && isNumber }
}
