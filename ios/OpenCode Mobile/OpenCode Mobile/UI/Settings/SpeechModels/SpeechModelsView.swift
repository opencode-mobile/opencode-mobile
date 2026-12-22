import SwiftUI

/// The sheet Speech models shows; one at a time.
enum SpeechModelsSheet: Equatable {
    case language
    case picker
    case search
    case tryOut
}

/// Settings › Speech models (#1347): "I speak", the one dictation card, the model picker and Storage.
struct SpeechModelsView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var model: SpeechModelsViewModel
    @State private var sheet: SpeechModelsSheet?
    @State private var tryOut: SpeechModelTryOut?
    @State private var showStorage = false
    /// `opening` was shown; coming back from Storage doesn't show it again.
    @State private var openedFirstSheet = false

    /// Set when shown as the trailing root of the tablet Settings split view.
    var detailControl: OpenCodeSplitPaneDetailControl?

    /// The sheet to open once the screen shows: the composer's Find more models opens search.
    private let opening: SpeechModelsSheet?

    /// `model` defaults to the app's speech models; the gallery passes one over a fake engine.
    init(
        model: SpeechModelsViewModel? = nil,
        detailControl: OpenCodeSplitPaneDetailControl? = nil,
        opening: SpeechModelsSheet? = nil
    ) {
        _model = State(initialValue: model ?? SpeechModelsViewModel())
        self.detailControl = detailControl
        self.opening = opening
    }

    var body: some View {
        let state = model.state
        VStack(spacing: 0) {
            OpenCodeTopBar(
                title: "speech_models.title",
                leading: OpenCodeSplitPane.detailLeading(detailControl, back: { dismiss() }),
                showDivider: true
            )
            ScrollView {
                VStack(alignment: .leading, spacing: 8) {
                    OpenCodeSectionHeader(title: "speech_models.section.dictation")
                    row(
                        title: "speech_models.spoken_language",
                        subtitle: state.spokenLanguage,
                        icon: .language,
                        id: "speechModelsLanguage"
                    ) { sheet = .language }
                    SpeechModelCardView(card: state.card, onAction: perform)
                        .padding(.horizontal, 16)
                    OpenCodeSectionHeader(title: "speech_models.section.models")
                    row(title: "speech_models.model", subtitle: state.modelSubtitle, icon: .list, id: "speechModelsPicker") {
                        sheet = .picker
                    }
                    if let summary = state.storageSummary {
                        row(title: "speech_models.storage", subtitle: summary, icon: .archive, id: "speechModelsStorage") {
                            showStorage = true
                        }
                    }
                }
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
            .openCodeFocusGroup(.vertical)
            .openCodeReadableColumn()
            .accessibilityIdentifier("speechModelsContent")
        }
        .overlay {
            OpenCodeSnackbarHost(
                message: model.snackbar.map { OpenCodeSnackbarMessage(text: $0) },
                onDismissed: { model.clearSnackbar() }
            )
        }
        .speechModelsSheets(model: model, sheet: $sheet, tryOut: $tryOut)
        .navigationDestination(isPresented: $showStorage) {
            SpeechModelsStorageView(model: model)
        }
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(OpenCodeColors.backgroundBase)
        .onChange(of: model.store.lastEvent) { _, event in
            // The card says Ready itself; Storage, over it, gets a snackbar.
            if let event, showStorage { model.showReady(event) }
        }
        .task {
            if !openedFirstSheet {
                openedFirstSheet = true
                sheet = opening
            }
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.settingsSpeechModels,
                presentation: detailControl == nil
                    ? ProductAnalytics.Presentation.route
                    : ProductAnalytics.Presentation.embedded
            )
        }
    }

    private func perform(_ action: SpeechModelCardAction) {
        switch action {
        case .download: model.download()
        case .cancel: model.cancelDownload()
        case .useMobileData: model.useMobileData()
        case .useBuiltIn: model.useBuiltIn()
        case .findMore: sheet = .search
        case .changeLanguage: sheet = .language
        case .tryIt:
            guard let tag = model.tryOutTag else { return }
            let session = SpeechModelTryOut(tag: tag)
            tryOut = session
            sheet = .tryOut
            Task { await session.start() }
        case .notNow, .openModels, .hide:
            // Only the composer's card offers these.
            break
        }
    }

    private func row(
        title: OpenCodeText,
        subtitle: String,
        icon: OpenCodeIcon,
        id: String,
        action: @escaping () -> Void
    ) -> some View {
        OpenCodeListItem(
            title: title,
            subtitle: .verbatim(subtitle),
            style: .card,
            startDecorator: .icon(icon, accessibilityLabel: title),
            accessory: .disclosure,
            action: action
        )
        .padding(.horizontal, 16)
        .accessibilityIdentifier(id)
    }
}

/// Storage: the models on this phone, each with Remove, which asks first.
struct SpeechModelsStorageView: View {
    @Environment(\.dismiss) private var dismiss
    let model: SpeechModelsViewModel
    @State private var removing: String?

    var body: some View {
        let state = model.state
        VStack(spacing: 0) {
            OpenCodeTopBar(
                title: "speech_models.storage",
                subtitle: state.storageSummary.map { .verbatim($0) },
                leading: OpenCodeSplitPane.detailLeading(nil, back: { dismiss() }),
                showDivider: true
            )
            if state.storageRows.isEmpty {
                OpenCodeEmptyState(
                    title: "speech_models.empty_title",
                    message: "speech_models.empty_text",
                    icon: .archive
                )
            } else {
                ScrollView {
                    VStack(spacing: 8) {
                        ForEach(state.storageRows) { row in
                            OpenCodeListItem(
                                title: .verbatim(row.title),
                                subtitle: .verbatim(row.subtitle),
                                style: .card
                            ) {
                                OpenCodeButton(
                                    variant: .iconCircle(.delete, accessibilityLabel: .verbatim(SpeechModelsText.removeNamed(row.title))),
                                    contrast: .low
                                ) { removing = row.id }
                            }
                            .padding(.horizontal, 16)
                            .accessibilityIdentifier("speechModelsStorageRow")
                        }
                    }
                    .padding(.vertical, 8)
                }
                .openCodeReadableColumn()
            }
        }
        .overlay {
            OpenCodeSnackbarHost(
                message: model.snackbar.map { OpenCodeSnackbarMessage(text: $0) },
                onDismissed: { model.clearSnackbar() }
            )
        }
        .openCodeDialog(
            isPresented: Binding(get: { removing != nil }, set: { if !$0 { removing = nil } }),
            title: .verbatim(removing.flatMap(model.removal)?.title ?? ""),
            subtitle: removing.flatMap(model.removal).map { .verbatim($0.message) },
            primaryOption: OpenCodeDialogOption(title: "common.remove", destructive: true) {
                guard let id = removing else { return }
                removing = nil
                Task { await model.remove(id) }
            },
            secondaryOption: OpenCodeDialogOption(title: "common.cancel") { removing = nil }
        )
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(OpenCodeColors.backgroundBase)
    }
}

private extension View {
    func speechModelsSheets(
        model: SpeechModelsViewModel,
        sheet: Binding<SpeechModelsSheet?>,
        tryOut: Binding<SpeechModelTryOut?>
    ) -> some View {
        modifier(SpeechModelsSheets(model: model, sheet: sheet, tryOut: tryOut))
    }
}

/// The language, model, search and try-out sheets, in one bottom sheet that changes its page.
private struct SpeechModelsSheets: ViewModifier {
    let model: SpeechModelsViewModel
    @Binding var sheet: SpeechModelsSheet?
    @Binding var tryOut: SpeechModelTryOut?
    @State private var query = ""

    func body(content: Content) -> some View {
        content
            .openCodeBottomSheet(
                isPresented: Binding(get: { sheet != nil }, set: { if !$0 { close() } }),
                title: title,
                height: sheet == .search ? .half : .fitContent,
                keyboard: sheet == .search ? .keep : .dismiss,
                pinnedTop: { pinnedTop },
                content: { page }
            )
            .onChange(of: tryOut?.ended) { _, ended in
                if ended == true { close() }
            }
    }

    private var title: OpenCodeText {
        switch sheet {
        case .language: "speech_models.spoken_language"
        case .picker: "speech_models.model"
        case .search: "speech_models.find_more"
        case .tryOut: "speech_models.try_it"
        case nil: "speech_models.title"
        }
    }

    @ViewBuilder
    private var pinnedTop: some View {
        if sheet == .search {
            OpenCodeTextInput(
                text: Binding(get: { query }, set: { query = $0; model.search($0) }),
                hint: "speech_models.search_hint",
                kind: .search
            )
            .openCodeBottomSheetContentInset()
            .padding(.bottom, 8)
            .accessibilityIdentifier("speechModelsSearchField")
            .onAppear {
                query = ""
                model.search("")
            }
        }
    }

    @ViewBuilder
    private var page: some View {
        let state = model.state
        switch sheet {
        case .language:
            ForEach(state.languages) { row in
                OpenCodeBottomSheetEntry(title: .verbatim(row.title), selected: row.selected) {
                    model.selectLanguage(row.id)
                    close()
                }
            }
        case .picker:
            note(state.pickerNote)
            ForEach(state.pickerRows) { row in
                entry(row) {
                    model.pick(row.id)
                    close()
                }
            }
            OpenCodeBottomSheetEntry(title: "speech_models.find_more", accessibilityIdentifier: "speechModelsFindMore") {
                sheet = .search
            }
        case .search:
            searchBody(state.search)
        case .tryOut:
            if let card = tryOut?.cardState {
                OpenCodeDictationCard(state: card, onAction: { tryOut?.perform($0) })
                    .openCodeTextScale(.sessionChat)
                    .openCodeBottomSheetContentInset()
                    .padding(.bottom, 12)
            }
        case nil:
            EmptyView()
        }
    }

    @ViewBuilder
    private func searchBody(_ search: SpeechModelsUiState.Search) -> some View {
        switch search {
        case .searching:
            note(String(localized: "speech_models.searching", defaultValue: "Searching…"))
        case let .noMatches(query):
            note(String(localized: LocalizedStringResource("speech_models.no_matches", defaultValue: "No compatible models for “\(query)”")))
        case .failed:
            OpenCodeInlineNotice(
                message: "speech_models.search_failed",
                tone: .error,
                variant: .banner,
                action: OpenCodeInlineNoticeAction(title: "dictation.action.try_again") { model.retrySearch() }
            )
            .openCodeBottomSheetContentInset()
        case let .results(sections):
            ForEach(sections) { section in
                OpenCodeSectionHeader(title: .verbatim(section.header))
                ForEach(section.rows) { row in
                    entry(row) {
                        model.choose(row.id)
                        close()
                    }
                }
            }
        }
        note(String(localized: "speech_models.compatible_only", defaultValue: "Only Hugging Face models that run on this phone are shown."))
    }

    private func entry(_ row: SpeechModelsUiState.Row, action: @escaping () -> Void) -> some View {
        OpenCodeBottomSheetEntry(
            title: .verbatim(row.title),
            subtitle: .verbatim(row.subtitle),
            enabled: row.enabled,
            selected: row.selected,
            tag: row.tag.map { .verbatim($0) },
            action: action
        )
    }

    private func note(_ text: String) -> some View {
        Text(verbatim: text)
            .font(OpenCodeTypography.caption)
            .foregroundStyle(OpenCodeColors.textWeak)
            .frame(maxWidth: .infinity, alignment: .leading)
            .openCodeBottomSheetContentInset()
            .padding(.vertical, 8)
    }

    private func close() {
        if sheet == .search { model.endSearch() }
        tryOut?.end()
        tryOut = nil
        sheet = nil
    }
}
