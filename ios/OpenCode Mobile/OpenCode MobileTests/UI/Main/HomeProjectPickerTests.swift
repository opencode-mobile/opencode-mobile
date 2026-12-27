import Testing
@testable import OpenCode_Mobile

struct HomeProjectPickerRowTests {
    @Test func marksTheSelectedProjectOnly() {
        let rows = rows(selectedId: "prj")
        #expect(rows.map(\.id) == [SessionListFilterTab.allId, "prj", "path:/notes"])
        #expect(rows.filter(\.isSelected).map(\.id) == ["prj"])
        #expect(rows.allSatisfy { worktreeFilter($0) == nil })
    }

    @Test func marksAllWhenNothingIsFiltered() {
        #expect(rows(selectedId: SessionListFilterTab.allId).filter(\.isSelected).map(\.id) == [SessionListFilterTab.allId])
    }

    @Test func aWorktreeFilterMarksItsProjectAndNamesTheWorktree() {
        let rows = rows(selectedId: HomeScope.worktreeID(projectKey: "prj", directory: "/src/wt-2"))
        #expect(rows.map(\.id) == [SessionListFilterTab.allId, "prj", "path:/notes"])
        #expect(rows.filter(\.isSelected).map(\.id) == ["prj"])
        #expect(worktreeFilter(rows[1]) == "wt-2")
        #expect(worktreeFilter(rows[2]) == nil)
    }

    @Test func editingShowsTheNoteAndMarksNothing() {
        let rows = rows(
            selectedId: HomeScope.worktreeID(projectKey: "prj", directory: "/src/wt-2"),
            isEditing: true
        )
        #expect(rows.map(\.id) == [HomeProjectPickerRow.noteID, SessionListFilterTab.allId, "prj", "path:/notes"])
        #expect(!rows.contains(where: \.isSelected))
        #expect(worktreeFilter(rows[2]) == nil)
        #expect(HomeProjectCopy.reorderNote == "Tap a project to change its icon. Drag to reorder. Worktrees stay with their project.")
    }

    @Test func reorderKeepsProjectsOnly() {
        // Drag the last project above the first.
        #expect(
            HomeProjectPickerRow.reorderedProjectKeys(rows(selectedId: "prj", isEditing: true), from: 3, to: 2)
                == ["path:/notes", "prj"]
        )
    }

    private func rows(selectedId: String, isEditing: Bool = false) -> [HomeProjectPickerRow] {
        let projects = [project, other]
        let tabs = SessionListHomeChrome.filterTabs(projects: projects)
        return HomeProjectPickerRow.rows(
            tabs: tabs,
            selectedId: selectedId,
            selectedScopeTab: SessionListHomeChrome.selectedScopeTab(selectedId: selectedId, tabs: tabs, projects: projects),
            isEditing: isEditing
        )
    }

    private func worktreeFilter(_ row: HomeProjectPickerRow) -> String? {
        if case let .project(_, _, worktreeFilter) = row { return worktreeFilter }
        return nil
    }
}

private let project = HomeProjectGrouping.group(
    addedPaths: ["/src/repo"],
    resolutions: ["/src/repo": HomeProjectResolution(id: "prj", canonical: "/src/repo", name: "repo", isRepository: true)],
    inventories: ["/src/repo": ["/src/repo", "/src/wt-1", "/src/wt-2"]]
)[0]

private let other = HomeProject(
    key: "path:/notes",
    projectID: nil,
    displayName: "notes",
    memberPaths: ["/notes"],
    isRepository: false,
    worktrees: [HomeWorktree(directory: "/notes", branch: nil, isMain: true)]
)
