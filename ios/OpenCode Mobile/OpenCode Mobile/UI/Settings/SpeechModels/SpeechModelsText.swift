import Foundation
import UIKit
import VoiceEngineKit

/// Speech models copy with arguments. Language names come from the locale, model names are verbatim.
enum SpeechModelsText {
    /// "English", capitalised for the start of a line.
    static func language(_ code: String, locale: Locale = .current) -> String {
        startOfLine(languageInSentence(code, locale: locale), locale: locale)
    }

    /// The language's name as the locale writes it inside a sentence: "anglais" in French, "English" in English.
    static func languageInSentence(_ code: String, locale: Locale = .current) -> String {
        locale.localizedString(forLanguageCode: code) ?? code
    }

    /// Capitalises the first letter, for a line whose translation may begin with a language name.
    static func startOfLine(_ text: String, locale: Locale = .current) -> String {
        text.prefix(1).uppercased(with: locale) + text.dropFirst()
    }

    /// "465 MB" below a gigabyte, "1.2 GB" from it; decimal units, as downloads are sized.
    static func size(_ bytes: Int64, locale: Locale = .current) -> String {
        let megabytes = Double(bytes) / 1_000_000
        let measurement = megabytes >= 1_000
            ? Measurement(value: megabytes / 1_000, unit: UnitInformationStorage.gigabytes)
            : Measurement(value: megabytes.rounded(), unit: UnitInformationStorage.megabytes)
        let digits = megabytes >= 1_000 ? 1 : 0
        return measurement.formatted(.measurement(
            width: .abbreviated,
            usage: .asProvided,
            numberFormatStyle: .number.precision(.fractionLength(digits)).locale(locale)
        ).locale(locale))
    }

    static func joined(_ first: String, _ second: String) -> String {
        String(localized: LocalizedStringResource("speech_models.joined", defaultValue: "\(first) · \(second)"))
    }

    static func joined(_ parts: [String]) -> String {
        guard var line = parts.first else { return "" }
        for part in parts.dropFirst() { line = joined(line, part) }
        return line
    }

    static func name(_ model: SpeechModel) -> String {
        model.isBuiltIn ? String(localized: "speech_models.built_in", defaultValue: "Built-in dictation") : model.name
    }

    /// The model's name with its publisher when that publisher isn't tested with the app.
    static func title(_ model: SpeechModel) -> String {
        guard model.isUntested, let publisher = model.publisher else { return name(model) }
        return joined(model.name, publisher)
    }

    static func note(_ note: SpeechModelNote) -> String {
        switch note {
        case .fastest: String(localized: "speech_models.note.fastest", defaultValue: "Fastest")
        case .moreAccurateSlower: String(localized: "speech_models.note.more_accurate_slower", defaultValue: "More accurate, slower")
        case .weakerOutsideMajor: String(localized: "speech_models.note.weaker_outside_major", defaultValue: "Weaker outside major languages")
        case .accurateButSlow: String(localized: "speech_models.note.accurate_but_slow", defaultValue: "Accurate but slow on a phone")
        case .firstSetupTakesMinutes: String(localized: "speech_models.note.first_setup", defaultValue: "First setup takes a few minutes")
        case .noDownloadLessAccurate: String(localized: "speech_models.note.built_in", defaultValue: "No download, less accurate")
        }
    }

    /// One language by name, two or three as a list, more as a count.
    static func coverage(_ languages: SpeechModelLanguages, locale: Locale = .current) -> String {
        switch languages {
        case .european:
            return String(localized: "speech_models.languages_european", defaultValue: "25 European languages")
        case .many:
            return String(localized: "speech_models.languages_many", defaultValue: "About 100 languages")
        case let .only(codes) where codes.count <= 3:
            let names = codes.map { language($0, locale: locale) }
            return names.count == 1 ? names[0] : ListFormatter.localizedString(byJoining: names)
        case let .only(codes):
            let count = codes.count
            return String(localized: LocalizedStringResource("speech_models.languages_count", defaultValue: "\(count) languages"))
        }
    }

    static func dictationIn(_ code: String) -> String {
        let name = languageInSentence(code)
        return startOfLine(String(localized: LocalizedStringResource("speech_models.dictation_in", defaultValue: "\(name) dictation")))
    }

    /// "No Chinese model for iPhone yet".
    static func noModel(_ code: String, device: String = UIDevice.current.model) -> String {
        let name = languageInSentence(code)
        return startOfLine(String(localized: LocalizedStringResource("speech_models.no_model", defaultValue: "No \(name) model for \(device) yet")))
    }

    static func forLanguage(_ code: String) -> String {
        let name = languageInSentence(code)
        return startOfLine(String(localized: LocalizedStringResource("speech_models.for_language", defaultValue: "For \(name)")))
    }

    static func noSupport(_ code: String) -> String {
        let name = languageInSentence(code)
        return startOfLine(String(localized: LocalizedStringResource("speech_models.no_support", defaultValue: "No support for \(name)")))
    }

    static func usingUntilReady(_ chosen: String, _ active: String) -> String {
        String(localized: LocalizedStringResource("speech_models.using_until_ready", defaultValue: "\(chosen) · using \(active) until ready"))
    }

    static func downloadButton(_ bytes: Int64) -> String {
        let size = size(bytes)
        return String(localized: LocalizedStringResource("speech_models.download_size", defaultValue: "Download · \(size)"))
    }

    static func modelCount(_ count: Int) -> String {
        String(localized: LocalizedStringResource("speech_models.model_count", defaultValue: "\(count) models"))
    }

    static func modelReady(_ name: String) -> String {
        String(localized: LocalizedStringResource("speech_models.model_ready", defaultValue: "\(name) is ready"))
    }

    static func downloadFailed(_ name: String) -> String {
        String(localized: LocalizedStringResource("speech_models.download_failed_named", defaultValue: "Couldn’t download \(name)"))
    }

    static func downloading(_ name: String) -> String {
        String(localized: LocalizedStringResource("speech_models.downloading_named", defaultValue: "Downloading \(name)"))
    }

    static func trying(_ name: String, language code: String) -> String {
        let languageName = language(code)
        return String(localized: LocalizedStringResource("speech_models.trying", defaultValue: "Trying \(name) · \(languageName)"))
    }

    static func removeTitle(_ name: String) -> String {
        String(localized: LocalizedStringResource("speech_models.remove_title", defaultValue: "Remove \(name)?"))
    }

    static func removeNamed(_ name: String) -> String {
        String(localized: LocalizedStringResource("speech_models.remove_named", defaultValue: "Remove \(name)"))
    }

    static func removed(_ name: String) -> String {
        String(localized: LocalizedStringResource("speech_models.removed", defaultValue: "Removed \(name)"))
    }

    /// "Frees 465 MB." and what dictation does after, when the model is in use.
    static func removeMessage(bytes: Int64, inUse: Bool, next: String?) -> String {
        let size = size(bytes)
        let frees = String(localized: LocalizedStringResource("speech_models.frees", defaultValue: "Frees \(size)."))
        guard inUse else { return frees }
        let after = next.map { name in
            String(localized: LocalizedStringResource("speech_models.switches_to", defaultValue: "Dictation switches to \(name)."))
        } ?? String(localized: "speech_models.stops", defaultValue: "Dictation stops until you download a model.")
        return frees + " " + after
    }

    static func failure(_ failure: SpeechModelFailure) -> String {
        switch failure {
        case .network: String(localized: "speech_models.download_failed", defaultValue: "Couldn’t download. Check the connection.")
        case .storageFull: String(localized: "speech_models.failed_storage", defaultValue: "Not enough free storage on this phone.")
        case .verification: String(localized: "speech_models.failed_damaged", defaultValue: "The download was damaged. Try again.")
        case .notFound: String(localized: "speech_models.failed_missing", defaultValue: "This model is no longer available.")
        case .setup: String(localized: "speech_models.failed_setup", defaultValue: "Couldn’t set up this model.")
        }
    }

    /// The Settings row: "English · Parakeet V2", or the language alone before a model is chosen.
    @MainActor
    static func rowSummary(_ store: SpeechModelsStore) -> String {
        let spoken = language(store.choice.spoken)
        guard let model = store.chosenModel else { return spoken }
        return joined(spoken, title(model))
    }

    static func progressLabel(percent: Int) -> String {
        String(localized: LocalizedStringResource("dictation.speech_model_progress", defaultValue: "Speech model \(percent)%"))
    }
}
