import Foundation
import Observation

/// A server's or project's badge: what it draws and its colour.
nonisolated struct BadgeIdentity: Equatable, Hashable, Sendable {
    var glyph: BadgeGlyph
    var accent: LetterAccent
}

/// Which badge scope an item belongs to (#1218): saved servers form one; each server's projects
/// form another.
enum BadgeScope: Equatable, Hashable, Sendable {
    case servers
    case projects(profileID: String)
}

/// The one source of server and project badges. Every screen that draws one reads it here, so a
/// picked icon or an automatic colour shows the same everywhere.
///
/// Badges are read from many presentation helpers and Screen Models, not only views, so the app
/// keeps one shared instance (`shared`) that `AppContainer` configures with the real stores. It
/// is Observable: a view that reads a badge in `body` redraws when icons or colours change.
@MainActor
@Observable
final class BadgeIconResolver {
    static let shared = BadgeIconResolver()

    private(set) var profiles: [ConnectionProfile] = []
    private(set) var activeProfileID: String?
    private var projectPaths: [String: [String]] = [:]
    private var projectIcons: [String: [String: ItemIcon]] = [:]
    private var serverColors: [String: LetterAccent] = [:]
    private var storedServerColors: [String: String] = [:]
    private var projectColors: [String: [String: LetterAccent]] = [:]
    private var storedProjectColors: [String: [String: String]] = [:]

    @ObservationIgnored private var profileStore: (any ConnectionProfileStore)?
    @ObservationIgnored private var iconStore: (any BadgeIconStore)?
    @ObservationIgnored private var revisionTask: Task<Void, Never>?

    init() {}

    init(profileStore: any ConnectionProfileStore, iconStore: any BadgeIconStore) {
        self.profileStore = profileStore
        self.iconStore = iconStore
    }

    /// Connects the shared instance to the stores and follows their changes for the app's
    /// lifetime. Calling it again replaces the previous subscription.
    func configure(profileStore: any ConnectionProfileStore, iconStore: any BadgeIconStore) {
        revisionTask?.cancel()
        self.profileStore = profileStore
        self.iconStore = iconStore
        let revisions = profileStore.configurationRevisions()
        revisionTask = Task { [weak self] in
            await self?.reload()
            for await _ in revisions {
                guard !Task.isCancelled else { return }
                await self?.reload()
            }
        }
    }

    // MARK: - Reading

    func server(_ profile: ConnectionProfile) -> BadgeIdentity {
        let key = Self.serverKey(profile)
        let icon = profiles.first { Self.serverKey($0) == key }?.icon ?? profile.icon
        let accent = icon?.color ?? serverColors[key] ?? unsavedColor(key: key, scope: .servers)
        return BadgeIdentity(glyph: .glyph(for: profile.displayName, icon: icon), accent: accent)
    }

    /// A saved server known only by id and name (rows that do not carry the whole profile).
    func server(id: String, name: String) -> BadgeIdentity {
        if let profile = profiles.first(where: { !id.isEmpty && $0.id == id }) {
            var named = profile
            named.name = name
            return server(named)
        }
        return server(ConnectionProfile(baseURL: "", username: "", password: "", id: id, name: name))
    }

    /// A project on the active server, or on `profileID` when given.
    func project(path: String, name: String, profileID: String? = nil) -> BadgeIdentity {
        let profile = profileID ?? activeProfileID ?? ""
        let icon = projectIcons[profile]?[path]
        let accent = icon?.color ?? projectColors[profile]?[path] ?? unsavedColor(key: path, scope: .projects(profileID: profile))
        return BadgeIdentity(glyph: .glyph(for: name, icon: icon), accent: accent)
    }

    func serverIcon(profileID: String) -> ItemIcon? {
        profiles.first { $0.id == profileID }?.icon
    }

    func projectIcon(path: String, profileID: String) -> ItemIcon? {
        projectIcons[profileID]?[path]
    }

    /// How the icon editor previews a draft: the colour the item would get, and how many other
    /// items in its scope use each colour. Uses a copy of the stores; nothing is written.
    func preview(key: String, scope: BadgeScope, draft: ItemIcon) -> BadgeEditorPreview {
        var items = scopeItems(scope)
        if let index = items.firstIndex(where: { $0.key == key }) {
            items[index].picked = draft.color
        } else {
            items.append(.init(key: key, picked: draft.color))
        }
        let result = BadgeColorAssignment.resolve(items, stored: storedColors(scope))
        var usage: [LetterAccent: Int] = [:]
        for item in items where item.key != key {
            if let accent = result.colors[item.key] { usage[accent, default: 0] += 1 }
        }
        let resolved = result.colors[key] ?? LetterAccent.allCases[badgeSlot(for: key)]
        return BadgeEditorPreview(accent: resolved, usage: usage)
    }

    // MARK: - Writing

    func setServerIcon(profileID: String, icon: ItemIcon?) async {
        guard let profileStore else { return }
        await profileStore.setIcon(profileID: profileID, icon: icon?.storable)
        await reload()
    }

    func setProjectIcon(profileID: String, path: String, icon: ItemIcon?) async {
        iconStore?.setProjectIcon(profileID: profileID, path: path, icon: icon?.storable)
        await reload()
    }

    /// Reads the stores, resolves every scope and persists automatic colours that changed. The
    /// first run after an update fills the stores for existing servers and projects.
    func reload() async {
        guard let profileStore else { return }
        let profiles = await profileStore.listProfiles()
        let active = await profileStore.activeProfile()
        var paths: [String: [String]] = [:]
        for profile in profiles where !profile.id.isEmpty {
            paths[profile.id] = await profileStore.addedWorktrees(profileID: profile.id)
        }
        apply(profiles: profiles, activeProfileID: active?.id, projectPaths: paths)
    }

    /// Resolves from already-read store data. Visible for tests.
    func apply(profiles: [ConnectionProfile], activeProfileID: String?, projectPaths: [String: [String]]) {
        // Assign only what changed: every assignment redraws the views that read it.
        if self.profiles != profiles { self.profiles = profiles }
        if self.activeProfileID != activeProfileID { self.activeProfileID = activeProfileID }
        if self.projectPaths != projectPaths { self.projectPaths = projectPaths }

        let serverItems = profiles.map { BadgeColorAssignment.Item(key: Self.serverKey($0), picked: $0.icon?.color) }
        let storedServers = iconStore?.storedServerColors() ?? storedServerColors
        let servers = BadgeColorAssignment.resolve(serverItems, stored: storedServers)
        if servers.nextStored != storedServers { iconStore?.setStoredServerColors(servers.nextStored) }
        if storedServerColors != servers.nextStored { storedServerColors = servers.nextStored }
        if serverColors != servers.colors { serverColors = servers.colors }

        var icons: [String: [String: ItemIcon]] = [:]
        var colors: [String: [String: LetterAccent]] = [:]
        var stored: [String: [String: String]] = [:]
        for (profileID, paths) in projectPaths {
            let profileIcons = iconStore?.projectIcons(profileID: profileID) ?? projectIcons[profileID] ?? [:]
            icons[profileID] = profileIcons
            let items = paths.map { BadgeColorAssignment.Item(key: $0, picked: profileIcons[$0]?.color) }
            let previous = iconStore?.storedProjectColors(profileID: profileID) ?? storedProjectColors[profileID] ?? [:]
            let result = BadgeColorAssignment.resolve(items, stored: previous)
            if result.nextStored != previous { iconStore?.setStoredProjectColors(profileID: profileID, result.nextStored) }
            colors[profileID] = result.colors
            stored[profileID] = result.nextStored
        }
        if projectIcons != icons { projectIcons = icons }
        if projectColors != colors { projectColors = colors }
        if storedProjectColors != stored { storedProjectColors = stored }
    }

    // MARK: - Scopes

    private func scopeItems(_ scope: BadgeScope) -> [BadgeColorAssignment.Item] {
        switch scope {
        case .servers:
            profiles.map { .init(key: Self.serverKey($0), picked: $0.icon?.color) }
        case let .projects(profileID):
            (projectPaths[profileID] ?? []).map { .init(key: $0, picked: projectIcons[profileID]?[$0]?.color) }
        }
    }

    private func storedColors(_ scope: BadgeScope) -> [String: String] {
        switch scope {
        case .servers: storedServerColors
        case let .projects(profileID): storedProjectColors[profileID] ?? [:]
        }
    }

    /// An item outside its saved scope (a project that is not added, a server being set up) gets
    /// the colour it would get if it joined the scope now, without storing it.
    private func unsavedColor(key: String, scope: BadgeScope) -> LetterAccent {
        let items = scopeItems(scope) + [.init(key: key)]
        return BadgeColorAssignment.resolve(items, stored: storedColors(scope)).colors[key]
            ?? LetterAccent.allCases[badgeSlot(for: key)]
    }

    static func serverKey(_ profile: ConnectionProfile) -> String {
        profile.id.isEmpty ? profile.displayName : profile.id
    }
}

struct BadgeEditorPreview: Equatable {
    /// The colour the draft resolves to (picked, or automatic).
    var accent: LetterAccent
    /// How many other items in the scope resolve to each colour.
    var usage: [LetterAccent: Int]
}

/// A project's badge on the active server, from the shared resolver.
@MainActor
func projectBadge(path: String, name: String) -> BadgeIdentity {
    BadgeIconResolver.shared.project(path: path, name: name)
}

/// A saved server's badge, from the shared resolver.
@MainActor
func serverBadge(_ profile: ConnectionProfile) -> BadgeIdentity {
    BadgeIconResolver.shared.server(profile)
}

extension StartDecorator {
    /// A server or project badge.
    static func badge(
        _ identity: BadgeIdentity,
        statusDot: OpenCodeListItemStatusTone? = nil,
        worktree: Bool = false,
        editable: Bool = false
    ) -> StartDecorator {
        .letter(identity.glyph, identity.accent, statusDot: statusDot, worktree: worktree, editable: editable)
    }
}

extension OpenCodeTopBarSubtitleLeading {
    static func badge(_ identity: BadgeIdentity) -> OpenCodeTopBarSubtitleLeading {
        .letter(identity.glyph, identity.accent)
    }
}

extension OpenCodeMenuChipLeading {
    static func badge(_ identity: BadgeIdentity) -> OpenCodeMenuChipLeading {
        .letter(identity.glyph, identity.accent)
    }
}

/// What a badge shows, kept in Screen Model state instead of the resolved glyph and colour so a
/// changed icon or stored colour redraws at once: views resolve it while drawing, which
/// registers them with the Observable resolver.
nonisolated enum BadgeSubject: Hashable, Sendable {
    /// A project on the active server, by its primary path.
    case project(path: String, name: String)
    /// A fixed badge (previews, gallery, fixtures).
    case fixed(BadgeIdentity)

    static func fixed(_ glyph: BadgeGlyph, _ accent: LetterAccent) -> BadgeSubject {
        .fixed(BadgeIdentity(glyph: glyph, accent: accent))
    }

    @MainActor
    var identity: BadgeIdentity { identity(in: .shared) }

    @MainActor
    func identity(in resolver: BadgeIconResolver) -> BadgeIdentity {
        switch self {
        case let .project(path, name): resolver.project(path: path, name: name)
        case let .fixed(identity): identity
        }
    }
}
