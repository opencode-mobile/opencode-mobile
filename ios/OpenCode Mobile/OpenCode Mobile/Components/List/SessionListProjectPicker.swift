import SwiftUI

/// List rows carry a 16pt inset of their own; this brings their content to the sheet's 20pt edge,
/// in line with the title and the header buttons.
private let projectPickerRowInset: CGFloat = 4
private let projectPickerCheckSize: CGFloat = 18

/// Filter by project: All and the projects, a check on the current filter.
struct SessionListProjectPickerRows: View {
    let rows: [HomeProjectPickerRow]
    let isEditing: Bool
    let onSelect: (String) -> Void
    let onRemoveProject: ((String) -> Void)?
    /// Opens a project's icon editor: a tap on the project in Edit, or the Edit icon swipe action.
    let onEditProjectIcon: ((String) -> Void)?
    /// Receives the project tab ids in their new order after a drag in Edit. Only project rows
    /// move. `nil` leaves the rows fixed.
    let onReorderProjects: (([String]) -> Void)?

    @State private var homeDisplayPreferences = HomeDisplayPreferences.shared

    init(
        rows: [HomeProjectPickerRow],
        isEditing: Bool = false,
        onSelect: @escaping (String) -> Void,
        onRemoveProject: ((String) -> Void)? = nil,
        onEditProjectIcon: ((String) -> Void)? = nil,
        onReorderProjects: (([String]) -> Void)? = nil
    ) {
        self.rows = rows
        self.isEditing = isEditing
        self.onSelect = onSelect
        self.onRemoveProject = onRemoveProject
        self.onEditProjectIcon = onEditProjectIcon
        self.onReorderProjects = onReorderProjects
    }

    /// Plain tabs (All and projects) with `selectedId` checked.
    init(
        tabs: [SessionListFilterTab],
        selectedId: String,
        onSelect: @escaping (String) -> Void,
        onRemoveProject: ((String) -> Void)? = nil
    ) {
        self.init(
            rows: HomeProjectPickerRow.rows(tabs: tabs, selectedId: selectedId),
            onSelect: onSelect,
            onRemoveProject: onRemoveProject
        )
    }

    var body: some View {
        OpenCodeReorderableList(
            items: rows,
            canMove: \.isProject,
            // Rows only move in Edit.
            onMove: isEditing ? onReorderProjects.map { reorder in
                { from, to in
                    reorder(HomeProjectPickerRow.reorderedProjectKeys(rows, from: from, to: to))
                }
            } : nil,
            activation: .handle,
            onSelect: select,
            onContextAction: onRemoveProject.map { remove in { remove($0.id) } },
            supportsContextAction: \.isProject,
            contextActionLabel: String(localized: "common.remove", defaultValue: "Remove"),
            secondaryContextAction: onEditProjectIcon.map { edit in
                OpenCodeReorderableListSecondaryAction(
                    label: String(localized: "item_icon.edit", defaultValue: "Edit icon"),
                    action: { edit($0.id) }
                )
            }
        ) { row in
            rowContent(row)
        } trailing: { row in
            trailingContent(row)
        }
        .padding(.horizontal, projectPickerRowInset)
    }

    private func select(_ row: HomeProjectPickerRow) {
        switch row {
        case let .all(tab, _):
            guard !isEditing else { return }
            onSelect(tab.id)
        case let .project(tab, _, _):
            guard !isEditing else {
                onEditProjectIcon?(tab.id)
                return
            }
            onSelect(tab.id)
        case .note:
            break
        }
    }

    @ViewBuilder
    private func rowContent(_ row: HomeProjectPickerRow) -> some View {
        switch row {
        case .note:
            Text(HomeProjectCopy.reorderNote)
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, 16)
                .padding(.vertical, 8)
                .accessibilityIdentifier("projectPickerReorderNote")
        case let .all(tab, selected):
            OpenCodeListItem(
                title: .localized(tab.pickerTitle),
                subtitle: .localized(tab.pickerSubtitle),
                startDecorator: .iconCircle(.widgets, accessibilityLabel: nil)
            )
            .accessibilityAddTraits(selected ? .isSelected : [])
        case let .project(tab, selected, worktreeFilter):
            OpenCodeListItem(
                title: .verbatim(tab.pickerTitle),
                subtitle: .verbatim(worktreeFilter ?? compactHomePath(
                    tab.pickerSubtitle,
                    hideUserDirectoryPrefix: homeDisplayPreferences.hideUserDirectoryPrefix
                )),
                subtitleTruncation: .middle,
                startDecorator: letterDecorator(tab)
            )
            .accessibilityAddTraits(selected ? .isSelected : [])
            .accessibilityIdentifier("projectPickerProject")
        }
    }

    @ViewBuilder
    private func trailingContent(_ row: HomeProjectPickerRow) -> some View {
        if let tab = row.tab {
            HStack(spacing: 12) {
                SessionListScopeLoadIndicator(load: tab.load)
                if row.isSelected {
                    // The row carries the selected state; the check stays silent.
                    OpenCodeIconImage(icon: .check, size: projectPickerCheckSize)
                        .foregroundStyle(OpenCodeColors.textInteractiveBase)
                        .accessibilityHidden(true)
                }
            }
            .padding(.trailing, 16)
        }
    }

    private func letterDecorator(_ tab: SessionListFilterTab) -> StartDecorator {
        if let letter = tab.letter, let accent = tab.accent {
            // In Edit a tap on the project opens its icon editor; the pencil says so.
            return .letter(letter, accent, editable: isEditing && onEditProjectIcon != nil)
        }
        return .iconCircle(.widgets, accessibilityLabel: nil)
    }
}
