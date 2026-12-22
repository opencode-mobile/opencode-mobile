import Foundation

/// Which model dictation uses, as pure rules. `chosen` is the model on the Speech models card; `picked` says a
/// person asked for it; `active` is the installed model dictation uses now. Only the chosen model can be
/// unfinished, so nothing downloads out of sight. Phases come from the engine and are passed in.
struct SpeechModelChoice: Equatable {
    /// Downloads in picker order (catalogue, then found ones), then built-in dictation where the phone has it.
    var models: [SpeechModel]
    /// The "I speak" language code.
    var spoken: String
    var chosen: String?
    var picked = false
    var active: String?

    func model(_ id: String?) -> SpeechModel? {
        guard let id else { return nil }
        return models.first { $0.id == id }
    }

    /// Downloaded models on the phone, built-in dictation left out.
    func onPhone(_ phase: (String) -> SpeechModelPhase) -> [SpeechModel] {
        models.filter { !$0.isBuiltIn && phase($0.id).isInstalled }
    }

    func fits(_ id: String?) -> Bool {
        model(id)?.knows(spoken) ?? false
    }

    func usable(_ id: String?, _ phase: (String) -> SpeechModelPhase) -> Bool {
        guard let id, fits(id) else { return false }
        return Self.installed(id, model(id), phase)
    }

    /// English: the catalogue's first model. One of the 25 European languages: Parakeet Ultra. Anything else has
    /// no model on iPhone.
    var suggested: SpeechModel? {
        if spoken == "en" { return models.first { !$0.isBuiltIn } }
        if SpeechModelLanguages.europeanCodes.contains(spoken) { return model(SpeechModelCatalog.parakeetUltra.id) }
        return nil
    }

    /// Without a choice: the suggestion when it is ready, then the model in use, then one already on the phone
    /// that knows the language, then the suggestion. Nil is the gap: no model for this language.
    func automatic(_ phase: (String) -> SpeechModelPhase) -> String? {
        let best = suggested
        if let best, usable(best.id, phase) { return best.id }
        if usable(active, phase) { return active }
        let here = onPhone(phase).first { fits($0.id) }
        return (here ?? best)?.id
    }

    /// Makes `id` the chosen model. Returns the model it replaced when that one was unfinished, so the caller
    /// stops its download; a found model that never finished leaves the list.
    @discardableResult
    mutating func setChosen(_ id: String?, _ phase: (String) -> SpeechModelPhase) -> SpeechModel? {
        let old = chosen
        chosen = id
        guard old != id, let dropped = model(old), !Self.installed(dropped.id, dropped, phase) else { return nil }
        if dropped.isFound { models.removeAll { $0.id == dropped.id } }
        return dropped
    }

    /// Follows the phases and the language: an unsuitable or unasked-for unfinished choice falls back to the
    /// automatic one, and dictation uses the chosen model once it's usable. Returns a model it dropped.
    @discardableResult
    mutating func settle(_ phase: (String) -> SpeechModelPhase) -> SpeechModel? {
        var dropped: SpeechModel?
        if !fits(chosen) || (!picked && !Self.installed(chosen ?? "", model(chosen), phase)) {
            picked = false
            dropped = setChosen(automatic(phase), phase)
        }
        if usable(chosen, phase) { active = chosen }
        if !usable(active, phase) { active = onPhone(phase).first { fits($0.id) }?.id }
        return dropped
    }

    /// A person picked `id` in the picker or search.
    @discardableResult
    mutating func pick(_ id: String, _ phase: (String) -> SpeechModelPhase) -> SpeechModel? {
        picked = true
        let dropped = setChosen(id, phase)
        return settle(phase) ?? dropped
    }

    /// The "I speak" language changed. Nothing is deleted.
    @discardableResult
    mutating func setSpoken(_ code: String, _ phase: (String) -> SpeechModelPhase) -> SpeechModel? {
        guard code != spoken else { return nil }
        spoken = code
        return settle(phase)
    }

    /// What dictation switches to when `id` is removed: another model on the phone that knows the language.
    func successor(removing id: String, _ phase: (String) -> SpeechModelPhase) -> SpeechModel? {
        onPhone(phase).first { $0.id != id && fits($0.id) }
    }

    /// `id` was removed from the phone (its phase is already `.none`). A found model leaves the list.
    mutating func removed(_ id: String, next: SpeechModel?, _ phase: (String) -> SpeechModelPhase) {
        if id == chosen { picked = false }
        if id == active { active = next?.id }
        if model(id)?.isFound == true { models.removeAll { $0.id == id } }
        settle(phase)
    }

    /// Adds a model found by search before built-in dictation, unless it's already listed.
    mutating func add(_ found: SpeechModel) {
        guard model(found.id) == nil else { return }
        let index = models.firstIndex { $0.isBuiltIn } ?? models.endIndex
        models.insert(found, at: index)
    }

    /// Built-in dictation is always ready; downloads are when installed.
    private static func installed(_ id: String, _ model: SpeechModel?, _ phase: (String) -> SpeechModelPhase) -> Bool {
        guard let model else { return false }
        return model.isBuiltIn || phase(id).isInstalled
    }
}
