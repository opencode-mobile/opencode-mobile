import Foundation

/// v2 features that depend on the server release, read from its API contract.
public nonisolated struct V2ServerFeatures: Equatable, Sendable {
    public var sessionArchive = false
    public var sessionTurnDiff = false
    public var sessionGenerate = false
    /// `GET /api/shell`: agent-run shells can be listed, followed and stopped (#907).
    public var agentShells = false
    /// `PATCH /api/experimental/config` takes `agents.<id>.model`: an agent's default model can
    /// be set from the app.
    public var agentModelConfig = false
    /// `POST /api/experimental/fs/write` matches the shape the upload sends (#644). The flag only
    /// turns on together with `uploadDirectory`, the server's `paths.tmp` from `/api/info`.
    public var streamedUploadRoute = false
    /// `paths.tmp` from `/api/info`; uploads go under `<tmp>/uploads/<uuid>/`.
    public var uploadDirectory: String?
    /// The route is declared but `/api/info` could not be read, so `uploadDirectory` is unknown
    /// rather than absent. Such a result is not cached.
    public var uploadDirectoryUnread = false

    public var streamedUpload: Bool { streamedUploadRoute && uploadDirectory?.isEmpty == false }

    public init(
        sessionArchive: Bool = false,
        sessionTurnDiff: Bool = false,
        sessionGenerate: Bool = false,
        agentShells: Bool = false,
        agentModelConfig: Bool = false,
        streamedUploadRoute: Bool = false,
        uploadDirectory: String? = nil,
        uploadDirectoryUnread: Bool = false
    ) {
        self.sessionArchive = sessionArchive
        self.sessionTurnDiff = sessionTurnDiff
        self.sessionGenerate = sessionGenerate
        self.agentShells = agentShells
        self.agentModelConfig = agentModelConfig
        self.streamedUploadRoute = streamedUploadRoute
        self.uploadDirectory = uploadDirectory
        self.uploadDirectoryUnread = uploadDirectoryUnread
    }
}

/// Reads release-dependent v2 support from the server's OpenAPI document (`/openapi.json`).
///
/// opencode 2.1.0 added `archived` to the `PATCH /api/session/{sessionID}` body and the
/// per-turn `GET /api/session/{sessionID}/diff` route. Older 2.x servers answer that PATCH
/// with 204 and ignore the field, `time.archived` predates 2.1, and `/api/info` reports
/// `local` or `0.0.0-<channel>-<n>` for source and preview builds, so the contract is the
/// reliable signal. `POST /api/session/{sessionID}/generate` (`/btw`) shipped in 2.0.x, so
/// earlier 2.x servers lack it too.
public nonisolated enum V2ServerContract {
    public static let openAPIPath = "openapi.json"

    private static let sessionPath = "/api/session/{sessionID}"
    private static let sessionDiffPath = "/api/session/{sessionID}/diff"
    private static let sessionGeneratePath = "/api/session/{sessionID}/generate"
    private static let fsWritePath = "/api/experimental/fs/write"
    private static let shellListPath = "/api/shell"
    private static let configPatchPath = "/api/experimental/config"

    public static func features(data: Data) throws -> V2ServerFeatures {
        guard let document = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return V2ServerFeatures()
        }
        return features(document)
    }

    public static func features(_ document: [String: Any]) -> V2ServerFeatures {
        V2ServerFeatures(
            sessionArchive: declaresSessionArchive(document),
            sessionTurnDiff: declaresSessionTurnDiff(document),
            sessionGenerate: declaresSessionGenerate(document),
            agentShells: declaresShellList(document),
            agentModelConfig: declaresAgentModelConfig(document),
            streamedUploadRoute: declaresStreamedUpload(document)
        )
    }

    public static func declaresSessionArchive(_ document: [String: Any]) -> Bool {
        let body = object(document["paths"])
            .flatMap { object($0[sessionPath]) }
            .flatMap { object($0["patch"]) }
            .flatMap { object($0["requestBody"]) }
            .flatMap { object($0["content"]) }
            .flatMap { object($0["application/json"]) }
            .flatMap { object($0["schema"]) }
        guard let body, let schema = resolve(body, in: document) else { return false }
        return object(schema["properties"])?["archived"] != nil
    }

    public static func declaresSessionTurnDiff(_ document: [String: Any]) -> Bool {
        object(document["paths"])
            .flatMap { object($0[sessionDiffPath]) }
            .flatMap { object($0["get"]) } != nil
    }

    public static func declaresSessionGenerate(_ document: [String: Any]) -> Bool {
        object(document["paths"])
            .flatMap { object($0[sessionGeneratePath]) }
            .flatMap { object($0["post"]) } != nil
    }

    public static func declaresShellList(_ document: [String: Any]) -> Bool {
        object(document["paths"])
            .flatMap { object($0[shellListPath]) }
            .flatMap { object($0["get"]) } != nil
    }

    /// The config patch body has `agents` whose entries take `model`.
    public static func declaresAgentModelConfig(_ document: [String: Any]) -> Bool {
        let body = object(document["paths"])
            .flatMap { object($0[configPatchPath]) }
            .flatMap { object($0["patch"]) }
            .flatMap { object($0["requestBody"]) }
            .flatMap { resolve($0, in: document) }
            .flatMap { object($0["content"]) }
            .flatMap { object($0["application/json"]) }
            .flatMap { object($0["schema"]) }
            .flatMap { resolve($0, in: document) }
        guard let body, let agents = property("agents", of: body, in: document) else { return false }
        // `agents` is a record: its entries are `additionalProperties`.
        let entry = object(agents["additionalProperties"]).flatMap { resolve($0, in: document) } ?? agents
        return property("model", of: entry, in: document) != nil
    }

    /// The upload route still has the shape we send: a required `path` query parameter, an
    /// `application/octet-stream` body, and a 200 response whose `data.path` resolves.
    public static func declaresStreamedUpload(_ document: [String: Any]) -> Bool {
        guard let post = object(document["paths"]).flatMap({ object($0[fsWritePath]) }).flatMap({ object($0["post"]) })
        else { return false }
        let parameters = (post["parameters"] as? [Any] ?? []).compactMap { entry -> [String: Any]? in
            guard let parameter = object(entry) else { return nil }
            if parameter["$ref"] != nil { return resolve(parameter, in: document) }
            return parameter
        }
        let requiresPath = parameters.contains {
            ($0["name"] as? String) == "path" && ($0["in"] as? String) == "query" && ($0["required"] as? Bool) == true
        }
        guard requiresPath else { return false }
        let hasOctetBody = object(post["requestBody"])
            .flatMap { resolve($0, in: document) }
            .flatMap { object($0["content"]) }
            .flatMap { object($0["application/octet-stream"]) } != nil
        guard hasOctetBody else { return false }
        let responseSchema = object(post["responses"])
            .flatMap { object($0["200"]) }
            .flatMap { resolve($0, in: document) }
            .flatMap { object($0["content"]) }
            .flatMap { object($0["application/json"]) }
            .flatMap { object($0["schema"]) }
            .flatMap { resolve($0, in: document) }
        guard let responseSchema, let data = property("data", of: responseSchema, in: document) else { return false }
        return property("path", of: data, in: document) != nil
    }

    private static func property(_ name: String, of schema: [String: Any], in document: [String: Any]) -> [String: Any]? {
        if let properties = object(schema["properties"]), let value = object(properties[name]) {
            return resolve(value, in: document)
        }
        // `allOf` / `anyOf` wrappers around the object schema.
        for key in ["allOf", "anyOf", "oneOf"] {
            for entry in schema[key] as? [Any] ?? [] {
                if let entry = object(entry).flatMap({ resolve($0, in: document) }),
                   let found = property(name, of: entry, in: document)
                {
                    return found
                }
            }
        }
        return nil
    }

    /// Follows a local `#/components/...` reference; other schemas are returned as is.
    private static func resolve(_ schema: [String: Any], in document: [String: Any]) -> [String: Any]? {
        guard let ref = schema["$ref"] as? String else { return schema }
        guard ref.hasPrefix("#/") else { return nil }
        var node: [String: Any]? = document
        for key in ref.dropFirst(2).split(separator: "/") {
            node = node.flatMap { object($0[String(key)]) }
        }
        return node
    }

    private static func object(_ value: Any?) -> [String: Any]? {
        value as? [String: Any]
    }
}
