import Foundation
import Observation

/// Settings › Speech models as the screen draws it.
struct SpeechModelsUiState: Equatable {
    /// The one card that downloads, shows progress and offers Try it.
    struct Card: Equatable {
        enum Body: Equatable {
            /// No model knows the language: built-in dictation (where the phone has it) and search.
            case gap(offersBuiltIn: Bool)
            case download(button: String)
            case progress(percent: Int, accessibilityLabel: String)
            case waitingForWiFi(percent: Int)
            case settingUp
            case failed(message: String)
            case ready
        }

        let title: String
        let subtitle: String
        let body: Body
    }

    struct Row: Equatable, Identifiable {
        let id: String
        let title: String
        let subtitle: String
        var tag: String?
        var selected = false
        var enabled = true
    }

    struct SearchSection: Equatable, Identifiable {
        let id: String
        let header: String
        let rows: [Row]
    }

    enum Search: Equatable {
        case searching
        case results([SearchSection])
        case noMatches(query: String)
        case failed
    }

    var spokenLanguage: String
    var card: Card
    /// The Model row's subtitle: the chosen model, or Find more models in the gap.
    var modelSubtitle: String
    /// Nil hides the Storage row: nothing is on the phone.
    var storageSummary: String?
    /// "For English", or the gap line.
    var pickerNote: String
    var pickerRows: [Row]
    var storageRows: [Row]
    var languages: [Row]
    var search: Search
}

/// The Speech models screen and its sheets. Reads and changes the app's `SpeechModelsStore`, so a download keeps
/// going when the screen closes; search runs here, debounced, and a newer search cancels an older one.
@MainActor
@Observable
final class SpeechModelsViewModel {
    @ObservationIgnored let store: SpeechModelsStore
    @ObservationIgnored private let searcher: any SpeechModelSearching
    @ObservationIgnored private let pause: @Sendable (Duration) async throws -> Void
    @ObservationIgnored private var searchTask: Task<Void, Never>?

    private(set) var searchQuery = ""
    private var searchResults: [SpeechModel] = []
    private var searchPhase = SearchPhase.searching
    /// Shown once, then cleared by the view: "Removed X", "X is ready".
    private(set) var snackbar: String?

    private enum SearchPhase: Equatable {
        case searching
        case done
        case failed
    }

    init(
        store: SpeechModelsStore = .shared,
        searcher: any SpeechModelSearching = HuggingFaceSpeechModelSearch(),
        pause: @escaping @Sendable (Duration) async throws -> Void = { try await Task.sleep(for: $0) }
    ) {
        self.store = store
        self.searcher = searcher
        self.pause = pause
    }

    var state: SpeechModelsUiState {
        _ = store.revision
        return SpeechModelsUiState(
            spokenLanguage: SpeechModelsText.language(store.choice.spoken),
            card: Self.card(store),
            modelSubtitle: store.chosenModel.map(SpeechModelsText.title)
                ?? String(localized: "speech_models.find_more", defaultValue: "Find more models"),
            storageSummary: Self.storageSummary(store.onPhone),
            pickerNote: Self.pickerNote(store),
            pickerRows: Self.pickerRows(store),
            storageRows: store.onPhone.map { model in
                var parts = [SpeechModelsText.size(model.bytes)]
                if store.choice.active == model.id { parts.append(String(localized: "speech_models.in_use", defaultValue: "In use")) }
                return SpeechModelsUiState.Row(id: model.id, title: SpeechModelsText.title(model), subtitle: SpeechModelsText.joined(parts))
            },
            languages: Self.languageCodes(spoken: store.choice.spoken).map { code in
                SpeechModelsUiState.Row(id: code, title: SpeechModelsText.language(code), subtitle: "", selected: code == store.choice.spoken)
            },
            search: searchState
        )
    }

    // MARK: - Actions

    func selectLanguage(_ code: String) { store.setSpoken(code) }
    func pick(_ id: String) { store.pick(id) }
    func useBuiltIn() { store.pick(SpeechModel.builtInID) }
    func download() { store.download() }
    func cancelDownload() { store.cancel() }
    func useMobileData() { store.useMobileData() }

    /// The remove dialog for `id`: what it frees and what dictation does after.
    func removal(_ id: String) -> (title: String, message: String)? {
        guard let model = store.choice.model(id) else { return nil }
        let next = store.successor(removing: id)
        return (
            SpeechModelsText.removeTitle(SpeechModelsText.title(model)),
            SpeechModelsText.removeMessage(
                bytes: model.bytes,
                inUse: store.choice.active == id,
                next: next.map(SpeechModelsText.title)
            )
        )
    }

    func remove(_ id: String) async {
        guard let model = store.choice.model(id) else { return }
        await store.remove(id)
        snackbar = SpeechModelsText.removed(SpeechModelsText.title(model))
    }

    func showReady(_ event: SpeechModelEvent) {
        guard event.kind == .ready else { return }
        snackbar = SpeechModelsText.modelReady(event.modelName)
    }

    func clearSnackbar() { snackbar = nil }

    /// "Trying Parakeet V2 · English" while the chosen model is ready to try; nil otherwise.
    var tryOutTag: String? {
        guard let model = store.chosenModel, store.phase(model.id).isInstalled else { return nil }
        return SpeechModelsText.trying(SpeechModelsText.name(model), language: store.choice.spoken)
    }

    /// The search sheet opened, or its text changed. An empty query lists the trusted publisher's models at once;
    /// typing waits a moment so each key doesn't start a search.
    func search(_ query: String) {
        searchQuery = query
        searchTask?.cancel()
        searchPhase = .searching
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        searchTask = Task { [weak self, searcher, pause] in
            if !trimmed.isEmpty {
                do { try await pause(.milliseconds(400)) } catch { return }
            }
            do {
                let found = try await searcher.search(trimmed)
                guard !Task.isCancelled else { return }
                self?.searchResults = found
                self?.searchPhase = .done
            } catch {
                guard !Task.isCancelled, !(error is CancellationError) else { return }
                self?.searchPhase = .failed
            }
        }
    }

    func retrySearch() { search(searchQuery) }

    func endSearch() {
        searchTask?.cancel()
        searchTask = nil
    }

    /// Picking a result selects it; the card then offers its download. Rows for another language are disabled.
    func choose(_ id: String) {
        guard let model = searchResults.first(where: { $0.id == id }), model.knows(store.choice.spoken) else { return }
        if store.choice.model(id) != nil {
            store.pick(id)
        } else {
            store.choose(found: model)
        }
    }

    // MARK: - Mapping

    private var searchState: SpeechModelsUiState.Search {
        switch searchPhase {
        case .searching: return .searching
        case .failed: return .failed
        case .done:
            let spoken = store.choice.spoken
            let listed = Set(store.choice.models.map(\.id))
            let groups = SpeechModelSearchFilter.groups(searchResults, query: searchQuery, spoken: spoken, listed: listed)
            guard !groups.isEmpty else {
                return .noMatches(query: searchQuery.trimmingCharacters(in: .whitespacesAndNewlines))
            }
            return .results(groups.map { group in
                SpeechModelsUiState.SearchSection(
                    id: String(describing: group.header),
                    header: Self.header(group.header),
                    rows: group.models.map { Self.searchRow($0, store: store) }
                )
            })
        }
    }

    private static func header(_ header: SpeechModelSearchFilter.Group.Header) -> String {
        switch header {
        case let .publisher(name): name
        case let .forLanguage(code): SpeechModelsText.forLanguage(code)
        case .otherPublishers: String(localized: "speech_models.other_publishers", defaultValue: "Other publishers")
        }
    }

    static func searchRow(_ model: SpeechModel, store: SpeechModelsStore) -> SpeechModelsUiState.Row {
        let spoken = store.choice.spoken
        let knows = model.knows(spoken)
        var parts = [SpeechModelsText.size(model.bytes), SpeechModelsText.coverage(model.languages)]
        if !knows { parts.append(SpeechModelsText.noSupport(spoken)) }
        let tag: String? = if model.isUntested {
            String(localized: "speech_models.not_tested", defaultValue: "Not tested")
        } else if store.phase(model.id).isInstalled {
            String(localized: "speech_models.on_phone", defaultValue: "On this phone")
        } else if store.choice.model(model.id) != nil {
            String(localized: "speech_models.in_picker", defaultValue: "In picker")
        } else {
            nil
        }
        return SpeechModelsUiState.Row(
            id: model.id,
            title: SpeechModelsText.title(model),
            subtitle: SpeechModelsText.joined(parts),
            tag: tag,
            selected: model.id == store.choice.chosen,
            enabled: knows
        )
    }

    static func card(_ store: SpeechModelsStore) -> SpeechModelsUiState.Card {
        let spoken = store.choice.spoken
        let title = SpeechModelsText.dictationIn(spoken)
        guard let model = store.chosenModel else {
            return .init(title: title, subtitle: SpeechModelsText.noModel(spoken), body: .gap(offersBuiltIn: store.hasBuiltIn))
        }
        let name = SpeechModelsText.title(model)
        let size = SpeechModelsText.size(model.bytes)
        let until = store.activeModel.flatMap { active in
            active.id == model.id ? nil : SpeechModelsText.usingUntilReady(name, SpeechModelsText.title(active))
        }
        switch store.phase(model.id) {
        case .installed:
            let subtitle = model.isBuiltIn
                ? SpeechModelsText.joined(name, SpeechModelsText.note(.noDownloadLessAccurate))
                : SpeechModelsText.joined([name, size, String(localized: "speech_models.ready", defaultValue: "Ready")])
            return .init(title: title, subtitle: subtitle, body: .ready)
        case .none:
            let subtitle = until ?? SpeechModelsText.joined(name, String(localized: "speech_models.works_offline", defaultValue: "Works offline"))
            return .init(title: title, subtitle: subtitle, body: .download(button: SpeechModelsText.downloadButton(model.bytes)))
        case let .downloading(fraction, _, _):
            let percent = Int((fraction * 100).rounded(.down))
            return .init(
                title: title,
                subtitle: until ?? SpeechModelsText.joined(name, size),
                body: .progress(percent: percent, accessibilityLabel: SpeechModelsText.downloading(name))
            )
        case let .waitingForWiFi(fraction, _, _):
            return .init(
                title: title,
                subtitle: until ?? SpeechModelsText.joined(name, size),
                body: .waitingForWiFi(percent: Int((fraction * 100).rounded(.down)))
            )
        case .settingUp:
            return .init(title: title, subtitle: until ?? SpeechModelsText.joined(name, size), body: .settingUp)
        case let .failed(reason):
            return .init(title: title, subtitle: until ?? SpeechModelsText.joined(name, size), body: .failed(message: SpeechModelsText.failure(reason)))
        }
    }

    private static func storageSummary(_ models: [SpeechModel]) -> String? {
        guard !models.isEmpty else { return nil }
        let total = models.reduce(Int64(0)) { $0 + $1.bytes }
        return SpeechModelsText.joined(SpeechModelsText.modelCount(models.count), SpeechModelsText.size(total))
    }

    private static func pickerNote(_ store: SpeechModelsStore) -> String {
        let spoken = store.choice.spoken
        let fits = store.choice.models.contains { $0.knows(spoken) && !$0.isBuiltIn }
        return fits ? SpeechModelsText.forLanguage(spoken) : SpeechModelsText.noModel(spoken)
    }

    /// Models that know the language, with size, note or coverage, Not tested and On this phone.
    static func pickerRows(_ store: SpeechModelsStore) -> [SpeechModelsUiState.Row] {
        let suggested = store.suggestedModel?.id
        return store.choice.models.filter { $0.knows(store.choice.spoken) }.map { model in
            let subtitle: String
            if model.isBuiltIn {
                subtitle = SpeechModelsText.note(.noDownloadLessAccurate)
            } else {
                var parts = [SpeechModelsText.size(model.bytes), model.note.map(SpeechModelsText.note) ?? SpeechModelsText.coverage(model.languages)]
                if model.isUntested { parts.append(String(localized: "speech_models.not_tested", defaultValue: "Not tested")) }
                if store.phase(model.id).isInstalled { parts.append(String(localized: "speech_models.on_phone", defaultValue: "On this phone")) }
                subtitle = SpeechModelsText.joined(parts)
            }
            return SpeechModelsUiState.Row(
                id: model.id,
                title: SpeechModelsText.title(model),
                subtitle: subtitle,
                tag: model.id == suggested ? String(localized: "speech_models.suggested", defaultValue: "Suggested") : nil,
                selected: model.id == store.choice.chosen
            )
        }
    }

    /// The languages "I speak" offers: the 25 European ones, other widely spoken ones, and the current choice.
    static func languageCodes(spoken: String) -> [String] {
        var codes = SpeechModelLanguages.europeanCodes.union(["ja", "zh", "ko", "ar", "hi", "tr", "id", "vi", "th", "he", "fa"])
        codes.insert(spoken)
        return codes.sorted { SpeechModelsText.language($0).localizedStandardCompare(SpeechModelsText.language($1)) == .orderedAscending }
    }
}
