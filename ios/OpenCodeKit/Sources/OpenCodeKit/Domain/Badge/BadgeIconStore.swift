import Foundation

/// Device-local badge data: per-server project icons and the automatic colour stores. Server
/// icons live on the Connection Profile itself. Nothing here is sent to the opencode server.
public nonisolated protocol BadgeIconStore: Sendable {
    func projectIcons(profileID: String) -> [String: ItemIcon]
    /// nil or an automatic icon removes the entry.
    func setProjectIcon(profileID: String, path: String, icon: ItemIcon?)
    func storedServerColors() -> [String: String]
    func setStoredServerColors(_ colors: [String: String])
    func storedProjectColors(profileID: String) -> [String: String]
    func setStoredProjectColors(profileID: String, _ colors: [String: String])
}

public nonisolated enum BadgeIconStoreKeys {
    public static let projectIconsPrefix = "projectIcons."
    public static let projectColorsPrefix = "badgeColors.projects."
    public static let serverColors = "badgeColors.servers"

    /// Every per-profile key, deleted with the profile.
    public static func profileKeys(_ profileID: String) -> [String] {
        [projectIconsPrefix + profileID, projectColorsPrefix + profileID]
    }
}

public nonisolated struct UserDefaultsBadgeIconStore: BadgeIconStore, @unchecked Sendable {
    private let defaults: UserDefaults

    public init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
    }

    public func projectIcons(profileID: String) -> [String: ItemIcon] {
        guard let data = defaults.data(forKey: BadgeIconStoreKeys.projectIconsPrefix + profileID) else { return [:] }
        do {
            return try JSONDecoder().decode([String: ItemIcon].self, from: data).filter { !$0.value.isAutomatic }
        } catch {
            DiagnosticLog.warning(.connection, "Project icons could not be read (\(type(of: error)))")
            return [:]
        }
    }

    public func setProjectIcon(profileID: String, path: String, icon: ItemIcon?) {
        var icons = projectIcons(profileID: profileID)
        icons[path] = icon?.storable
        let key = BadgeIconStoreKeys.projectIconsPrefix + profileID
        guard !icons.isEmpty else {
            defaults.removeObject(forKey: key)
            return
        }
        do {
            defaults.set(try JSONEncoder().encode(icons), forKey: key)
        } catch {
            DiagnosticLog.error(.connection, "Project icons could not be written (\(type(of: error)))")
        }
    }

    public func storedServerColors() -> [String: String] {
        defaults.dictionary(forKey: BadgeIconStoreKeys.serverColors) as? [String: String] ?? [:]
    }

    public func setStoredServerColors(_ colors: [String: String]) {
        write(colors, key: BadgeIconStoreKeys.serverColors)
    }

    public func storedProjectColors(profileID: String) -> [String: String] {
        defaults.dictionary(forKey: BadgeIconStoreKeys.projectColorsPrefix + profileID) as? [String: String] ?? [:]
    }

    public func setStoredProjectColors(profileID: String, _ colors: [String: String]) {
        write(colors, key: BadgeIconStoreKeys.projectColorsPrefix + profileID)
    }

    private func write(_ colors: [String: String], key: String) {
        if colors.isEmpty {
            defaults.removeObject(forKey: key)
        } else {
            defaults.set(colors, forKey: key)
        }
    }
}
