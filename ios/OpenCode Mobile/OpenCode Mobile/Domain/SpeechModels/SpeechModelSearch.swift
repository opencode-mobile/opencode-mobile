import Foundation
import VoiceEngineKit

/// Finds speech models on Hugging Face that run on this phone. Only the search text and repo ids are sent.
protocol SpeechModelSearching: Sendable {
    /// Compatible models matching `query`, most downloaded first. An empty query lists the trusted publisher's.
    func search(_ query: String) async throws -> [SpeechModel]
}

/// Hugging Face's public API: one search, then each candidate's files at its current revision.
struct HuggingFaceSpeechModelSearch: SpeechModelSearching {
    let session: URLSession

    init(session: URLSession = .shared) {
        self.session = session
    }

    struct Failed: Error, Equatable {}

    func search(_ query: String) async throws -> [SpeechModel] {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        let url = HuggingFaceAPI.searchURL(
            query: trimmed.isEmpty ? nil : trimmed,
            author: trimmed.isEmpty ? SpeechModelCatalog.trustedPublisher : nil,
            filter: "coreml"
        )
        let listings = try HuggingFaceModelInfo.parseSearch(try await get(url))
        let infos = try await withThrowingTaskGroup(of: (Int, HuggingFaceModelInfo?).self) { group in
            for (index, listing) in listings.enumerated() {
                group.addTask {
                    // One repo that can't be read is left out, not the whole search.
                    let info = try? HuggingFaceModelInfo.parse(try await get(HuggingFaceAPI.modelURL(repo: listing.repo)))
                    try Task.checkCancellation()
                    return (index, info)
                }
            }
            var found = [(Int, HuggingFaceModelInfo)]()
            for try await (index, info) in group {
                if let info { found.append((index, info)) }
            }
            return found.sorted { $0.0 < $1.0 }.map(\.1)
        }
        return infos.compactMap(SpeechModelSearchFilter.model)
    }

    private func get(_ url: URL) async throws -> Data {
        var request = URLRequest(url: url)
        request.timeoutInterval = 20
        let (data, response) = try await session.data(for: request)
        guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw Failed() }
        return data
    }
}

/// Which Hugging Face repos the iPhone can run, and how the search sheet groups them. Pure, for tests.
enum SpeechModelSearchFilter {
    /// The largest download offered.
    static let maximumBytes: Int64 = 1_000_000_000

    /// The model a repo holds, or nil when it can't run here: gated, no layout FluidAudio reads, a file without a
    /// hash, over 1 GB, or an English-only layout tagged with other languages. A catalogue repo keeps its entry.
    static func model(from info: HuggingFaceModelInfo) -> SpeechModel? {
        if let entry = SpeechModelCatalog.entry(repo: info.repo) {
            return info.gated ? nil : entry
        }
        guard let spec = info.speechModel(), spec.bytes > 0, spec.bytes <= maximumBytes else { return nil }
        let tagged = SpeechModelLanguages.fromTags(info.tags)
        let languages: SpeechModelLanguages
        switch spec.contract {
        case .v2, .fused:
            // These vocabularies are English: a repo that says otherwise isn't one we can trust to work.
            guard tagged == nil || tagged == .only(["en"]) else { return nil }
            languages = .only(["en"])
        case .japanese:
            languages = .only(["ja"])
        case .v3, .redux:
            languages = tagged ?? .european
        }
        let publisher = info.repo.split(separator: "/").first.map(String.init) ?? info.repo
        return SpeechModel(
            id: info.repo,
            name: displayName(repo: info.repo),
            bytes: spec.bytes,
            languages: languages,
            spec: spec,
            publisher: publisher,
            isUntested: publisher.caseInsensitiveCompare(SpeechModelCatalog.trustedPublisher) != .orderedSame
        )
    }

    /// "FluidInference/parakeet-tdt-0.6b-v3-coreml" reads "Parakeet TDT 0.6B v3".
    static func displayName(repo: String) -> String {
        var name = String(repo.split(separator: "/").last ?? Substring(repo))
        for suffix in ["-coreml", "_coreml", "-CoreML", "-mlmodelc"] where name.lowercased().hasSuffix(suffix.lowercased()) {
            name = String(name.dropLast(suffix.count))
        }
        let words = name.split(whereSeparator: { $0 == "-" || $0 == "_" }).map { word -> String in
            let lower = word.lowercased()
            if ["tdt", "ctc", "eou", "en", "ja", "int8", "ane"].contains(lower) { return lower.uppercased() }
            if let last = lower.last, "bmk".contains(last), lower.dropLast().allSatisfy({ $0.isNumber || $0 == "." }), lower.count > 1 {
                return lower.dropLast() + String(last).uppercased()
            }
            if lower.first == "v", lower.dropFirst().allSatisfy(\.isNumber) { return lower }
            return lower.prefix(1).uppercased() + lower.dropFirst()
        }
        return words.joined(separator: " ")
    }

    /// One header and its rows in the search sheet.
    struct Group: Equatable {
        enum Header: Equatable {
            /// The trusted publisher's name.
            case publisher(String)
            /// "For <language>": before typing, the trusted models that know the spoken language.
            case forLanguage(String)
            case otherPublishers
        }

        let header: Header
        let models: [SpeechModel]
    }

    /// Before typing: the trusted publisher's models that know `spoken` and aren't in the picker yet, else all of
    /// theirs. After: the trusted publisher first, then everyone else.
    static func groups(_ results: [SpeechModel], query: String, spoken: String, listed: Set<String>) -> [Group] {
        let trusted = results.filter { !$0.isUntested }
        if query.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            let local = trusted.filter { $0.knows(spoken) && !listed.contains($0.id) }
            if !local.isEmpty { return [Group(header: .forLanguage(spoken), models: local)] }
            return trusted.isEmpty ? [] : [Group(header: .publisher(SpeechModelCatalog.trustedPublisher), models: trusted)]
        }
        return [
            Group(header: .publisher(SpeechModelCatalog.trustedPublisher), models: trusted),
            Group(header: .otherPublishers, models: results.filter(\.isUntested)),
        ].filter { !$0.models.isEmpty }
    }
}
