import SwiftUI

/// The All sessions filter of the Recents Home style (#1217): All or one project, picked with
/// chips. It starts on Home's dock filter and never writes back to it, since Home's filter also
/// scopes New session.
enum AllSessionsFilter {
    /// Home's scope as an All sessions filter: All, or the project (a worktree scope maps to its
    /// project). A scope that no longer resolves is All.
    static func initialID(homeScopeId: String, projects: [HomeProject], worktreesEnabled: Bool) -> String {
        HomeScope.resolve(id: homeScopeId, projects: projects, worktreesEnabled: worktreesEnabled)?.projectKey
            ?? HomeScope.allID
    }

    /// The filter as one of `tabs`: itself, else All, else the first tab (a lone project has no All).
    static func resolvedID(_ id: String, tabs: [SessionListFilterTab]) -> String {
        if tabs.contains(where: { $0.id == id }) { return id }
        return tabs.first { $0.isAll }?.id ?? tabs.first?.id ?? HomeScope.allID
    }

    /// Chips show only when there is something to choose: All and two or more projects.
    static func showsChips(tabs: [SessionListFilterTab]) -> Bool {
        tabs.count > 1
    }
}

enum AllSessionsCopy {
    static let title: OpenCodeText = "recents.all_sessions_title"
}

/// All sessions, pushed from "Show all sessions" on the Recents Home style (#1217): a back
/// button, an always-visible search field, project filter chips, then the time-ladder list. While
/// the field has a query, search results take the list's place, scoped to the selected chip.
struct AllSessionsScreen<ListContent: View>: View {
    let search: SessionSearchModel
    /// All, then one tab per project (``SessionListHomeChrome/filterTabs(projects:loads:worktreesEnabled:)``).
    let filterTabs: [SessionListFilterTab]
    let selectedFilterId: String
    let rowStyle: HomeSessionRowStyle
    let selectedSessionId: String?
    let snackbar: OpenCodeSnackbarMessage?
    let onSelectFilter: (String) -> Void
    let onOpen: (SessionListSession) -> Void
    let onLongPress: (SessionListSession) -> Void
    let onSnackbarDismissed: () -> Void
    let onSnackbarAction: (OpenCodeSnackbarMessage) -> Void
    let onBack: () -> Void
    @ViewBuilder let list: () -> ListContent

    @State private var fieldFocused = false

    var body: some View {
        VStack(spacing: 0) {
            OpenCodeTopBar(
                title: AllSessionsCopy.title,
                leading: .back(action: back)
            )
            searchField
            if AllSessionsFilter.showsChips(tabs: filterTabs) {
                chips
            }
            Group {
                if SessionTitleSearch.normalizedQuery(search.query).isEmpty {
                    list()
                } else {
                    SessionSearchResults(
                        model: search,
                        rowStyle: rowStyle,
                        selectedSessionId: selectedSessionId,
                        onOpen: { row in
                            fieldFocused = false
                            onOpen(row)
                        },
                        onLongPress: onLongPress
                    )
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .background(OpenCodeColors.backgroundBase)
        .toolbar(.hidden, for: .navigationBar)
        .accessibilityIdentifier("allSessions")
        .overlay(alignment: .bottom) {
            OpenCodeSnackbarHost(
                message: snackbar,
                onDismissed: onSnackbarDismissed,
                onAction: onSnackbarAction
            )
        }
        // "Search all projects" on a no-match widens search; the chips follow.
        .onChange(of: search.scope) { _, scope in
            if scope != selectedFilterId, filterTabs.contains(where: { $0.id == scope }) {
                onSelectFilter(scope)
            }
        }
        // Esc clears the query first, then goes back.
        .openCodeScreenEscape {
            if search.query.isEmpty {
                back()
            } else {
                search.clearQuery()
            }
        }
    }

    private var searchField: some View {
        OpenCodeTextInput(
            text: Binding(get: { search.query }, set: { search.updateQuery($0) }),
            hint: SessionSearchView.placeholder(search.scopeTitle),
            kind: .search,
            isFocused: $fieldFocused,
            onSubmit: { fieldFocused = false },
            busy: search.busy
        )
        .accessibilityIdentifier("allSessionsSearchField")
        .padding(.horizontal, 16)
        .padding(.top, 4)
        .padding(.bottom, 10)
    }

    private var chips: some View {
        OpenCodeChipRows(selectedID: selectedFilterId) {
            ForEach(filterTabs) { tab in
                OpenCodeMenuChip(
                    variant: .choice,
                    title: .verbatim(tab.isAll ? tab.title : tab.dockTitle),
                    leading: leading(tab),
                    selected: tab.id == selectedFilterId,
                    action: { onSelectFilter(tab.id) }
                )
                .id(tab.id)
                .accessibilityIdentifier("allSessionsFilter:\(tab.id)")
            }
        }
        .padding(.bottom, 10)
    }

    private func leading(_ tab: SessionListFilterTab) -> OpenCodeMenuChipLeading {
        if let letter = tab.letter, let accent = tab.accent {
            return .letter(letter, accent)
        }
        return .icon(.widgets)
    }

    private func back() {
        fieldFocused = false
        onBack()
    }
}
