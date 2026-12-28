import SwiftUI

/// Session search copy. Project names and the query stay arguments.
enum SessionSearchCopy {
    /// "Search sessions" for All projects, else "Search in" the project.
    static func placeholder(scopeId: String, scopeTitle: String) -> OpenCodeText {
        guard scopeId != HomeScope.allID else { return "session_search.title" }
        return OpenCodeText(LocalizedStringResource("session_search.placeholder", defaultValue: "Search in \(scopeTitle)"))
    }

    static func hint(_ scopeTitle: String) -> OpenCodeText {
        OpenCodeText(LocalizedStringResource("session_search.hint", defaultValue: "Matches session titles in \(scopeTitle)."))
    }

    static func resultsTitle(_ count: Int) -> OpenCodeText {
        OpenCodeText(LocalizedStringResource("session_search.results", defaultValue: "\(count) results"))
    }

    /// "Include archived · N"; plain "Include archived" while counting, on failure, or at 0.
    static func includeArchivedTitle(_ count: Int?) -> OpenCodeText {
        guard let count, count > 0 else { return "session_search.include_archived" }
        return OpenCodeText(LocalizedStringResource(
            "session_search.include_archived_count",
            defaultValue: "Include archived · \(count)"
        ))
    }

    static func noMatchTitle(_ query: String) -> OpenCodeText {
        OpenCodeText(LocalizedStringResource(
            "session_search.no_match_title",
            defaultValue: "No sessions match \u{201C}\(query)\u{201D}"
        ))
    }

    static func noMatchMessage(_ scopeTitle: String) -> OpenCodeText {
        OpenCodeText(LocalizedStringResource("session_search.no_match_message", defaultValue: "in \(scopeTitle)"))
    }
}

/// What session search shows under its field: the hint, the matches as Home's rows, or the empty
/// state. All sessions shows it while its field has a query (#1217, #1336).
struct SessionSearchResults: View {
    let model: SessionSearchModel
    let rowStyle: HomeSessionRowStyle
    /// Session open in the trailing pane on split layouts; nil on phones.
    let selectedSessionId: String?
    let onOpen: (SessionListSession) -> Void
    let onLongPress: (SessionListSession) -> Void

    @ViewBuilder
    var body: some View {
        switch model.content {
        case let .hint(scopeTitle):
            centeredNote(SessionSearchCopy.hint(scopeTitle))
        case .searching:
            centeredNote("session_search.searching")
        case let .results(results, archived):
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 0) {
                    OpenCodeSectionHeader(title: SessionSearchCopy.resultsTitle(results.count + archived.count))
                    ForEach(results) { result in
                        SessionListRow(
                            session: result.row,
                            rowStyle: rowStyle,
                            showStatusDot: true,
                            selected: selectedSessionId == result.row.id,
                            titleHighlight: result.matchRange,
                            action: { onOpen(result.row) },
                            onLongPress: { onLongPress(result.row) }
                        )
                        .accessibilityIdentifier("sessionSearchResult")
                    }
                    if !archived.isEmpty {
                        OpenCodeSectionHeader(title: "session_search.archived_section")
                        ForEach(archived) { result in
                            SessionListRow(
                                session: result.row,
                                rowStyle: rowStyle,
                                showsStatus: false,
                                selected: selectedSessionId == result.row.id,
                                titleHighlight: result.matchRange,
                                action: { onOpen(result.row) },
                                trailing: {
                                    OpenCodeTag("session_search.archived_tag", size: .small, tone: .neutral)
                                }
                            )
                            .accessibilityIdentifier("sessionSearchArchivedResult")
                        }
                    }
                }
                .padding(.bottom, 24)
                .openCodeTextScale(.homeList)
                .openCodeReadableColumn()
            }
            .scrollDismissesKeyboard(.immediately)
        case let .noMatch(query, scopeTitle, offerAllProjects, offerArchived):
            let includeArchived = offerArchived
                ? OpenCodeEmptyStateAction(title: "session_search.include_archived") { model.includeArchived() }
                : nil
            let searchAllProjects = offerAllProjects
                ? OpenCodeEmptyStateAction(title: "session_search.search_all_projects") { model.searchAllProjects() }
                : nil
            ScrollView {
                OpenCodeEmptyState(
                    title: SessionSearchCopy.noMatchTitle(query),
                    message: SessionSearchCopy.noMatchMessage(scopeTitle),
                    fillsAvailableSpace: false,
                    // "Include archived" leads; "Search all projects" is primary when alone.
                    primaryAction: includeArchived ?? searchAllProjects,
                    secondaryAction: includeArchived == nil ? nil : searchAllProjects
                )
                .padding(.top, 64)
                .openCodeReadableColumn()
                .accessibilityIdentifier("sessionSearchNoMatch")
            }
            .scrollDismissesKeyboard(.immediately)
        }
    }

    private func centeredNote(_ text: OpenCodeText) -> some View {
        VStack {
            Text(openCode: text)
                .font(OpenCodeTypography.bodySecondary)
                .foregroundStyle(OpenCodeColors.textWeak)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 24)
                .padding(.top, 64)
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity)
        .openCodeReadableColumn()
        .accessibilityIdentifier("sessionSearchNote")
    }
}
