import Foundation
import VoiceEngineKit

/// The languages a speech model knows.
enum SpeechModelLanguages: Equatable, Hashable, Codable {
    /// A list of language codes ("en").
    case only([String])
    /// The 25 European languages of Parakeet's v3 family.
    case european
    /// About 100 languages, or whatever the system recogniser offers.
    case many

    static let europeanCodes: Set<String> = [
        "bg", "hr", "cs", "da", "nl", "en", "et", "fi", "fr", "de", "el", "hu", "it",
        "lv", "lt", "mt", "pl", "pt", "ro", "ru", "sk", "sl", "es", "sv", "uk",
    ]

    func knows(_ code: String) -> Bool {
        switch self {
        case let .only(codes): codes.contains(code)
        case .european: Self.europeanCodes.contains(code)
        case .many: true
        }
    }

    /// Language codes in a Hugging Face repo's tags ("en", "de"). The 25 European ones read as `.european`.
    static func fromTags(_ tags: [String]) -> SpeechModelLanguages? {
        let codes = tags.filter { $0.count == 2 && $0 == $0.lowercased() && $0.allSatisfy(\.isLetter) && Locale.LanguageCode($0).isISOLanguage }
        guard !codes.isEmpty else { return nil }
        if Set(codes) == europeanCodes { return .european }
        var seen = Set<String>()
        return .only(codes.filter { seen.insert($0).inserted })
    }
}

/// A short note in a model's picker row.
enum SpeechModelNote: String, Equatable, Codable {
    case fastest
    case moreAccurateSlower
    case weakerOutsideMajor
    case accurateButSlow
    case firstSetupTakesMinutes
    case noDownloadLessAccurate
}

/// One model the picker can offer: a download, or the phone's own recogniser.
struct SpeechModel: Identifiable, Equatable, Codable {
    let id: String
    /// The product name ("Parakeet V2"), or the repo's for a found model. Built-in dictation has its own copy.
    let name: String
    let bytes: Int64
    let languages: SpeechModelLanguages
    let note: SpeechModelNote?
    /// What the engine downloads and loads; nil for built-in dictation.
    let spec: SpeechModelSpec?
    /// The publisher, for a model found by search.
    let publisher: String?
    /// Found by search from a publisher whose models aren't tested with the app.
    let isUntested: Bool

    var isBuiltIn: Bool { spec == nil }
    /// Added from search rather than shipped in the catalogue.
    var isFound: Bool { publisher != nil }
    /// The first setup compiles for minutes (Redux).
    var hasSlowSetup: Bool { spec?.slowFirstLoad ?? false }

    func knows(_ code: String) -> Bool { languages.knows(code) }

    init(
        id: String,
        name: String,
        bytes: Int64,
        languages: SpeechModelLanguages,
        note: SpeechModelNote? = nil,
        spec: SpeechModelSpec?,
        publisher: String? = nil,
        isUntested: Bool = false
    ) {
        self.id = id
        self.name = name
        self.bytes = bytes
        self.languages = languages
        self.note = note
        self.spec = spec
        self.publisher = publisher
        self.isUntested = isUntested
    }

    static let builtInID = "system"
}

/// The iPhone catalogue, in picker order; the first is the English default.
enum SpeechModelCatalog {
    static let parakeetV2 = SpeechModel(
        id: SpeechModelSpec.parakeetV2.id,
        name: "Parakeet V2",
        bytes: SpeechModelSpec.parakeetV2.bytes,
        languages: .only(["en"]),
        spec: .parakeetV2
    )
    static let parakeetUltra = SpeechModel(
        id: SpeechModelSpec.parakeetUltra.id,
        name: "Parakeet Ultra",
        bytes: SpeechModelSpec.parakeetUltra.bytes,
        languages: .european,
        spec: .parakeetUltra
    )
    static let parakeetRedux = SpeechModel(
        id: SpeechModelSpec.parakeetRedux.id,
        name: "Parakeet Redux",
        bytes: SpeechModelSpec.parakeetRedux.bytes,
        languages: .european,
        note: .firstSetupTakesMinutes,
        spec: .parakeetRedux
    )
    /// The phone's own recogniser: nothing to download or remove, never chosen automatically.
    static let builtIn = SpeechModel(
        id: SpeechModel.builtInID,
        name: "",
        bytes: 0,
        languages: .many,
        note: .noDownloadLessAccurate,
        spec: nil
    )

    static let downloads = [parakeetV2, parakeetUltra, parakeetRedux]
    /// The publisher whose models are tested with the app.
    static let trustedPublisher = "FluidInference"

    /// The catalogue entry for a repo, so a search result that is one keeps its id and rules.
    static func entry(repo: String) -> SpeechModel? {
        downloads.first { $0.spec?.repo.caseInsensitiveCompare(repo) == .orderedSame }
    }
}

/// Where a model stands on this phone, in product terms.
enum SpeechModelPhase: Equatable {
    case none
    /// `fraction` is 0 until the size is known.
    case downloading(fraction: Double, done: Int64, total: Int64)
    /// Held back on a network that charges for data.
    case waitingForWiFi(fraction: Double, done: Int64, total: Int64)
    /// Downloaded; compiling for the Neural Engine.
    case settingUp
    case installed
    case failed(SpeechModelFailure)

    var isInstalled: Bool { self == .installed }

    /// Downloading, waiting for Wi-Fi or setting up: the one model that may be unfinished.
    var isUnderWay: Bool {
        switch self {
        case .downloading, .waitingForWiFi, .settingUp: true
        case .none, .installed, .failed: false
        }
    }

    var percent: Int {
        switch self {
        case let .downloading(fraction, _, _), let .waitingForWiFi(fraction, _, _): Int((fraction * 100).rounded(.down))
        case .settingUp, .installed: 100
        case .none, .failed: 0
        }
    }
}
