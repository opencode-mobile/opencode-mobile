import Foundation

/// One row of the project picker.
enum HomeProjectPickerRow: Identifiable, Hashable {
    /// "Drag to reorder…" while editing.
    case note
    case all(SessionListFilterTab, selected: Bool = false)
    /// `worktreeFilter` names the one worktree Home is narrowed to (Worktrees, Show sessions). The
    /// row shows it in place of the path, and a tap widens the filter to the whole project.
    case project(SessionListFilterTab, selected: Bool = false, worktreeFilter: String? = nil)

    static let noteID = "note"

    var id: String { tab?.id ?? Self.noteID }

    var isProject: Bool {
        if case .project = self { return true }
        return false
    }

    var tab: SessionListFilterTab? {
        switch self {
        case let .all(tab, _), let .project(tab, _, _): tab
        case .note: nil
        }
    }

    var isSelected: Bool {
        switch self {
        case let .all(_, selected), let .project(_, selected, _): selected
        case .note: false
        }
    }

    /// Picker rows: All and the projects, the current filter selected. A worktree filter
    /// (`selectedScopeTab`) selects its project. Editing adds the note and marks no row, since a
    /// tap there edits an icon instead of filtering.
    static func rows(
        tabs: [SessionListFilterTab],
        selectedId: String,
        selectedScopeTab: SessionListFilterTab? = nil,
        isEditing: Bool = false
    ) -> [HomeProjectPickerRow] {
        let rows = tabs.map { tab -> HomeProjectPickerRow in
            if tab.isAll { return .all(tab, selected: !isEditing && tab.id == selectedId) }
            let worktree = selectedScopeTab?.parentId == tab.id ? selectedScopeTab : nil
            return .project(
                tab,
                selected: !isEditing && (tab.id == selectedId || worktree != nil),
                worktreeFilter: isEditing ? nil : worktree?.subtitle
            )
        }
        return isEditing ? [.note] + rows : rows
    }

    /// Project keys in their new order after moving row `from` to `to`.
    static func reorderedProjectKeys(_ rows: [HomeProjectPickerRow], from: Int, to: Int) -> [String] {
        OpenCodeReorderableListMath.move(rows, from: from, to: to)
            .filter(\.isProject)
            .map(\.id)
    }
}
