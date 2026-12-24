import Foundation

/// Picks one address out of a profile's saved list without spraying the password.
///
/// 1. Every candidate gets one health request **without credentials**.
/// 2. One candidate is chosen among those that answered (Tailscale first, never an
///    `http` address when the current base URL is `https`).
/// 3. Only the chosen host receives the password. A `401` there is an authentication
///    failure, not a reachable server; no other host is tried afterwards.
///
/// Both server protocols keep their health endpoints behind Basic auth, so a live
/// opencode answers the unauthenticated request with `401`. That makes the host a
/// *candidate*; it never makes it *reachable*.
public enum ServerAddressProbe {
    /// HTTP reason phrase for the 401 this probe reports when a password is needed but none
    /// was given. Wire-level detail like a server's own message, never shown in the UI:
    /// `ServerProbeError.probeUserMessage` and `errorDescription` ignore it.
    static let unauthorizedReasonPhrase = "Unauthorized"

    /// How a candidate answered the unauthenticated health request.
    public enum Answer: Equatable, Sendable {
        /// Health answered without credentials (server running without a password).
        case open(ServerProtocol)
        /// The host demanded credentials.
        case challenged
        /// Transport failure, non-auth HTTP error, or an unhealthy server.
        case silent

        public var answered: Bool { self != .silent }
    }

    public struct Resolution: Sendable {
        /// Unauthenticated answer per normalized candidate, in candidate order.
        public let answers: [(url: String, answer: Answer)]
        /// The single host that received credentials. `nil` when nothing answered.
        public let chosen: String?
        /// Authenticated outcome for `chosen`. With nothing chosen it is `nil`, except for a
        /// single silent candidate, whose failure is kept for the error message.
        public let outcome: Result<ServerProtocol, Error>?

        public var answered: [String] {
            answers.compactMap { $0.answer.answered ? $0.url : nil }
        }

        /// Normalized candidates that did not answer at all.
        public var unreachable: Set<String> {
            Set(answers.compactMap { $0.answer.answered ? nil : ConnectionProfileIdentity.normalizeBaseURL($0.url) })
        }

        public var reachableProtocol: ServerProtocol? {
            if case let .success(detected)? = outcome { return detected }
            return nil
        }

        public var failure: ServerProbeError? {
            guard case let .failure(error)? = outcome else { return nil }
            return (error as? ServerProbeError) ?? .transport("Unable to reach the server")
        }

        public var nothingAnswered: Bool { chosen == nil }

        public init(
            answers: [(url: String, answer: Answer)],
            chosen: String?,
            outcome: Result<ServerProtocol, Error>?
        ) {
            self.answers = answers
            self.chosen = chosen
            self.outcome = outcome
        }
    }

    /// The saved address a profile should use now, with the protocol detected there: the winner
    /// of `resolve` when it accepted the credentials and differs from the stored `baseURL`.
    /// Nil keeps the stored address: no saved list, nothing answered, or a rejected password.
    public static func betterAddress(
        for profile: ConnectionProfile,
        probing: any ConnectionProbing
    ) async -> (baseURL: String, serverProtocol: ServerProtocol)? {
        let urls = ConnectionProfileIdentity.normalizedAddressList(profile.serverURLs)
        guard !urls.isEmpty else { return nil }
        // Credentials go to one host only, and only a host that accepted them wins.
        let resolution = await resolve(
            urls: urls,
            username: profile.username,
            password: profile.password,
            currentBaseURL: profile.baseURL,
            probing: probing
        )
        guard let winner = resolution.chosen, let detected = resolution.reachableProtocol,
              ConnectionProfileIdentity.normalizeBaseURL(winner)
              != ConnectionProfileIdentity.normalizeBaseURL(profile.baseURL)
        else { return nil }
        return (winner, detected)
    }

    /// Full resolution: unauthenticated sweep, one choice, credentials to that host only.
    /// `chosenHostProbing` checks the one chosen host, which the sweep's short limit need not bound.
    public static func resolve(
        urls: [String],
        username: String,
        password: String,
        currentBaseURL: String?,
        probing: any ConnectionProbing,
        chosenHostProbing: (any ConnectionProbing)? = nil
    ) async -> Resolution {
        let unique = ConnectionProfileIdentity.normalizedAddressList(urls)
        if unique.count == 1, let only = unique.first {
            // One candidate is the chosen host by definition: a single request, with credentials.
            // The sweep exists to pick among several hosts, not to add a round trip here.
            guard PairingQRPayload.chooseAnsweredURL(
                candidates: unique,
                answered: unique,
                currentBaseURL: currentBaseURL
            ) != nil else {
                return Resolution(answers: [], chosen: nil, outcome: nil)
            }
            let outcome = await probeAuthenticated(
                url: only,
                username: username,
                password: password,
                probing: chosenHostProbing ?? probing
            )
            let answer = answer(from: outcome)
            // A host that never answered is not chosen, exactly as in the multi-candidate sweep;
            // its failure still travels so the caller can show why.
            return Resolution(
                answers: [(url: only, answer: answer)],
                chosen: answer.answered ? only : nil,
                outcome: outcome
            )
        }
        let answers = await probeUnauthenticated(urls: urls, username: username, probing: probing)
        let answered = answers.compactMap { $0.answer.answered ? $0.url : nil }
        guard let chosen = PairingQRPayload.chooseAnsweredURL(
            candidates: answers.map(\.url),
            answered: answered,
            currentBaseURL: currentBaseURL
        ) else {
            return Resolution(answers: answers, chosen: nil, outcome: nil)
        }
        let unauthenticated = answers.first { $0.url == chosen }?.answer ?? .silent
        if password.isEmpty {
            // Nothing more to send: the unauthenticated request already was the real one.
            switch unauthenticated {
            case let .open(detected):
                return Resolution(answers: answers, chosen: chosen, outcome: .success(detected))
            case .challenged, .silent:
                return Resolution(
                    answers: answers,
                    chosen: chosen,
                    outcome: .failure(ServerProbeError.http(statusCode: 401, message: unauthorizedReasonPhrase))
                )
            }
        }
        let outcome = await probeAuthenticated(
            url: chosen,
            username: username,
            password: password,
            probing: chosenHostProbing ?? probing
        )
        return Resolution(answers: answers, chosen: chosen, outcome: outcome)
    }

    /// Health request to every candidate with no `Authorization` header.
    public static func probeUnauthenticated(
        urls: [String],
        username: String,
        probing: any ConnectionProbing
    ) async -> [(url: String, answer: Answer)] {
        let unique = ConnectionProfileIdentity.normalizedAddressList(urls)
        let collected: [(String, Answer)] = await withTaskGroup(of: (String, Answer).self) { group in
            for url in unique {
                group.addTask {
                    guard let connection = ServerConnection(
                        profile: ConnectionProfile(baseURL: url, username: username, password: "")
                    ) else { return (url, .silent) }
                    do {
                        return (url, .open(try await probing.probe(connection: connection)))
                    } catch let error as ServerProbeError where error.probeStatus == .authFailed {
                        return (url, .challenged)
                    } catch {
                        return (url, .silent)
                    }
                }
            }
            var collected: [(String, Answer)] = []
            for await outcome in group {
                collected.append(outcome)
            }
            return collected
        }
        // Candidate order matters for the tie-break in `chooseAnsweredURL`.
        return unique.compactMap { url in
            collected.first { $0.0 == url }.map { (url: url, answer: $0.1) }
        }
    }

    private static func answer(from outcome: Result<ServerProtocol, Error>) -> Answer {
        switch outcome {
        case let .success(detected):
            return .open(detected)
        case let .failure(error as ServerProbeError) where error.probeStatus == .authFailed:
            return .challenged
        case .failure:
            return .silent
        }
    }

    /// Authenticated health request to exactly one host.
    public static func probeAuthenticated(
        url: String,
        username: String,
        password: String,
        probing: any ConnectionProbing
    ) async -> Result<ServerProtocol, Error> {
        guard let connection = ServerConnection(
            profile: ConnectionProfile(baseURL: url, username: username, password: password)
        ) else {
            return .failure(ServerProbeError.transport("Invalid server address"))
        }
        do {
            return .success(try await probing.probe(connection: connection))
        } catch {
            return .failure(error)
        }
    }
}
