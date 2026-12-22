import Foundation

/// Hugging Face's public API, without an account: model search, a repo's files at a revision, and file downloads.
/// Nothing but the search text and repo ids is ever sent.
public enum HuggingFaceAPI {
    public static let host = URL(string: "https://huggingface.co")!

    /// `GET /api/models?search=…&filter=…&sort=downloads&direction=-1&limit=…`, optionally one publisher's models.
    public static func searchURL(query: String?, author: String? = nil, filter: String, limit: Int = 20) -> URL {
        var components = URLComponents(url: host.appending(path: "api/models"), resolvingAgainstBaseURL: false)!
        var items: [URLQueryItem] = []
        if let query, !query.isEmpty { items.append(URLQueryItem(name: "search", value: query)) }
        if let author { items.append(URLQueryItem(name: "author", value: author)) }
        items += [
            URLQueryItem(name: "filter", value: filter),
            URLQueryItem(name: "sort", value: "downloads"),
            URLQueryItem(name: "direction", value: "-1"),
            URLQueryItem(name: "limit", value: String(limit)),
        ]
        components.queryItems = items
        return components.url!
    }

    /// `GET /api/models/<repo>?blobs=true`, or the same at a pinned revision.
    public static func modelURL(repo: String, revision: String? = nil) -> URL {
        var url = host.appending(path: "api/models").appending(path: repo)
        if let revision { url = url.appending(path: "revision").appending(path: revision) }
        return url.appending(queryItems: [URLQueryItem(name: "blobs", value: "true")])
    }

    /// The file's bytes at a pinned revision.
    public static func fileURL(repo: String, revision: String, path: String) -> URL {
        host.appending(path: repo).appending(path: "resolve").appending(path: revision).appending(path: path)
    }
}

/// A repo as `GET /api/models/<repo>?blobs=true` describes it.
public struct HuggingFaceModelInfo: Equatable, Sendable {
    public let repo: String
    /// The commit the file list is for.
    public let revision: String
    /// Gated repos need an account and are never offered.
    public let gated: Bool
    public let tags: [String]
    public let files: [SpeechModelFile]

    public init(repo: String, revision: String, gated: Bool, tags: [String], files: [SpeechModelFile]) {
        self.repo = repo
        self.revision = revision
        self.gated = gated
        self.tags = tags
        self.files = files
    }

    public struct Malformed: Error, Equatable {}

    public static func parse(_ data: Data) throws -> HuggingFaceModelInfo {
        guard let object = try JSONSerialization.jsonObject(with: data) as? [String: Any],
              let repo = object["id"] as? String,
              let revision = object["sha"] as? String
        else { throw Malformed() }
        // `gated` is false, or the kind of gate ("auto", "manual").
        let gated: Bool = switch object["gated"] {
        case let flag as Bool: flag
        case is String: true
        default: false
        }
        let siblings = object["siblings"] as? [[String: Any]] ?? []
        let files = siblings.compactMap { sibling -> SpeechModelFile? in
            guard let path = sibling["rfilename"] as? String else { return nil }
            let lfs = sibling["lfs"] as? [String: Any]
            let size = (sibling["size"] as? NSNumber)?.int64Value ?? (lfs?["size"] as? NSNumber)?.int64Value
            guard let size else { return nil }
            return SpeechModelFile(
                path: path,
                size: size,
                sha256: lfs?["sha256"] as? String,
                // An LFS file's blob id is its pointer's, not its content's: never a check for the file.
                gitBlobID: lfs == nil ? sibling["blobId"] as? String : nil
            )
        }
        return HuggingFaceModelInfo(
            repo: repo,
            revision: revision,
            gated: gated,
            tags: object["tags"] as? [String] ?? [],
            files: files
        )
    }

    /// One entry of a search result: its repo id and tags.
    public struct Listing: Equatable, Sendable {
        public let repo: String
        public let tags: [String]

        public init(repo: String, tags: [String]) {
            self.repo = repo
            self.tags = tags
        }
    }

    public static func parseSearch(_ data: Data) throws -> [Listing] {
        guard let list = try JSONSerialization.jsonObject(with: data) as? [[String: Any]] else { throw Malformed() }
        return list.compactMap { entry in
            guard let repo = entry["id"] as? String else { return nil }
            return Listing(repo: repo, tags: entry["tags"] as? [String] ?? [])
        }
    }

    /// The model this repo holds when its files fit a layout FluidAudio reads, pinned to this revision with every
    /// file's size and hash; nil otherwise. A file that can't be checked (`SpeechModelFile.isVerifiable`) makes it
    /// unusable.
    public func speechModel(id: String? = nil) -> SpeechModelSpec? {
        guard !gated, let contract = SpeechModelContract.detect(paths: files.map(\.path)) else { return nil }
        let needed = Set(contract.requiredFiles(of: files.map(\.path)))
        let required = files.filter { needed.contains($0.path) }
        guard required.allSatisfy(\.isVerifiable) else { return nil }
        return SpeechModelSpec(
            id: id ?? repo,
            repo: repo,
            revision: revision,
            contract: contract,
            files: required,
            bytes: required.reduce(0) { $0 + $1.size }
        )
    }
}
