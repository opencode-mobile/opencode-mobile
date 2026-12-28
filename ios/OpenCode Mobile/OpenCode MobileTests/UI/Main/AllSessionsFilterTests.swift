import Testing
@testable import OpenCode_Mobile

struct AllSessionsFilterTests {
    @Test func initialID_keepsAllAndProjects() {
        #expect(AllSessionsFilter.initialID(homeScopeId: HomeScope.allID, projects: [repo, playground], worktreesEnabled: true) == HomeScope.allID)
        #expect(AllSessionsFilter.initialID(homeScopeId: "path:/play", projects: [repo, playground], worktreesEnabled: true) == "path:/play")
    }

    @Test func initialID_worktreeScopeStartsOnItsProject() {
        let worktree = HomeScope.worktreeID(projectKey: "prj", directory: "/src/repo-wt")
        #expect(AllSessionsFilter.initialID(homeScopeId: worktree, projects: [repo, playground], worktreesEnabled: true) == "prj")
    }

    @Test func initialID_unknownScopeIsAll() {
        #expect(AllSessionsFilter.initialID(homeScopeId: "path:/gone", projects: [repo, playground], worktreesEnabled: true) == HomeScope.allID)
    }

    @Test func resolvedID_fallsBackToAllThenLoneProject() {
        let tabs = SessionListHomeChrome.filterTabs(projects: [repo, playground])
        #expect(AllSessionsFilter.resolvedID("path:/play", tabs: tabs) == "path:/play")
        #expect(AllSessionsFilter.resolvedID("path:/gone", tabs: tabs) == HomeScope.allID)

        let lone = SessionListHomeChrome.filterTabs(projects: [playground])
        #expect(AllSessionsFilter.resolvedID(HomeScope.allID, tabs: lone) == "path:/play")
    }

    @Test func showsChips_onlyWithAChoice() {
        #expect(!AllSessionsFilter.showsChips(tabs: SessionListHomeChrome.filterTabs(projects: [])))
        #expect(!AllSessionsFilter.showsChips(tabs: SessionListHomeChrome.filterTabs(projects: [playground])))
        #expect(AllSessionsFilter.showsChips(tabs: SessionListHomeChrome.filterTabs(projects: [repo, playground])))
    }

    @Test func searchPlaceholder_namesOnlyAPickedProject() {
        #expect(SessionSearchCopy.placeholder(scopeId: HomeScope.allID, scopeTitle: "All projects") == "session_search.title")
        #expect(SessionSearchCopy.placeholder(scopeId: "path:/play", scopeTitle: "play") != "session_search.title")
    }

    @Test func allSessionsModeHasNoDock() {
        #expect(SessionListMode.timeLadder.showsDock)
        #expect(SessionListMode.recents(removals: [:], clockEpochMs: 0).showsDock)
        #expect(!SessionListMode.allSessions(removals: [:], clockEpochMs: 0).showsDock)
    }

    private var repo: HomeProject {
        let resolution = HomeProjectResolution(id: "prj", canonical: "/src/repo", isRepository: true)
        return HomeProjectGrouping.group(
            addedPaths: ["/src/repo", "/src/repo-wt"],
            resolutions: ["/src/repo": resolution, "/src/repo-wt": resolution],
            branches: ["/src/repo": "main", "/src/repo-wt": "feature/x"]
        )[0]
    }

    private var playground: HomeProject {
        HomeProject(
            key: "path:/play",
            projectID: nil,
            displayName: "playground",
            memberPaths: ["/play"],
            isRepository: false,
            worktrees: [HomeWorktree(directory: "/play", branch: nil, isMain: true)]
        )
    }
}
