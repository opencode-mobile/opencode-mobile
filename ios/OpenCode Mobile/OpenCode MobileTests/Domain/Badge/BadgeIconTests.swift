import Foundation
import Observation
import Testing
@testable import OpenCode_Mobile

/// The shared #1218 contract: palette order, hash, assignment rule, icon JSON and storage.
@MainActor
struct BadgeIconTests {
    // MARK: Palette and hash

    @Test func paletteOrderAndIdsMatchTheContract() {
        #expect(LetterAccent.allCases.map(\.id) == ["red", "amber", "lime", "green", "cyan", "blue", "violet", "rose"])
    }

    @Test(arguments: [
        ("", UInt32(5381), 5),
        ("a", UInt32(177_670), 6),
        ("/repo", UInt32(194_101_130), 2),
        ("/Users/example/Projects/web-app", UInt32(4_272_118_389), 5),
        ("srv-studio", UInt32(1_759_669_157), 5),
        ("/home/example/проект", UInt32(746_746_551), 7),
        ("/Users/example/🚀", UInt32(574_519_641), 1),
    ])
    func hashVectors(key: String, hash: UInt32, slot: Int) {
        #expect(badgeHash(key) == hash)
        #expect(badgeSlot(for: key) == slot)
    }

    // MARK: Assignment

    @Test func v1_freshScopeGetsEightDistinctColors() {
        let keys = ["a", "b", "c", "d", "e", "f", "g", "h"].map { "/p/\($0)" }
        let result = BadgeColorAssignment.resolve(keys.map { .init(key: $0) }, stored: [:])
        let expected: [LetterAccent] = [.cyan, .blue, .violet, .rose, .red, .amber, .lime, .green]
        #expect(keys.map { result.colors[$0] } == expected)
        #expect(result.nextStored == Dictionary(uniqueKeysWithValues: zip(keys, expected.map(\.id))))
    }

    @Test func v2_pickedAndStoredColorsAreKeptAndRemovedKeysDropped() {
        let result = BadgeColorAssignment.resolve(
            [.init(key: "/p/a", picked: .blue), .init(key: "/p/b"), .init(key: "/p/c")],
            stored: ["/p/b": "blue", "/p/gone": "red"]
        )
        #expect(result.colors == ["/p/a": .blue, "/p/b": .blue, "/p/c": .violet])
        #expect(result.nextStored == ["/p/b": "blue", "/p/c": "violet"])
    }

    @Test func v3_addingAnItemKeepsTheOthers() {
        let first = BadgeColorAssignment.resolve(["/p/a", "/p/b", "/p/c"].map { .init(key: $0) }, stored: [:])
        #expect(first.colors == ["/p/a": .cyan, "/p/b": .blue, "/p/c": .violet])
        let second = BadgeColorAssignment.resolve(
            ["/p/a", "/p/b", "/p/c", "/p/d"].map { .init(key: $0) },
            stored: first.nextStored
        )
        #expect(second.colors == ["/p/a": .cyan, "/p/b": .blue, "/p/c": .violet, "/p/d": .rose])
    }

    @Test func pickedItemKeepsItsPreviousStoredColor() {
        let result = BadgeColorAssignment.resolve([.init(key: "/p/a", picked: .red)], stored: ["/p/a": "cyan"])
        #expect(result.colors["/p/a"] == .red)
        #expect(result.nextStored == ["/p/a": "cyan"])
    }

    @Test func unknownStoredIdIsReassigned() {
        let result = BadgeColorAssignment.resolve([.init(key: "/p/a")], stored: ["/p/a": "teal"])
        #expect(result.colors["/p/a"] == .cyan)
        #expect(result.nextStored == ["/p/a": "cyan"])
    }

    // MARK: Icon model

    @Test func itemIconJSONRoundTripsWithTheSharedKeys() throws {
        let icon = ItemIcon(emoji: "🚀", color: .blue)
        let data = try JSONEncoder().encode(icon)
        let object = try #require(try JSONSerialization.jsonObject(with: data) as? [String: String])
        #expect(object == ["emoji": "🚀", "color": "blue"])
        #expect(try JSONDecoder().decode(ItemIcon.self, from: data) == icon)

        let colorOnly = try JSONDecoder().decode(ItemIcon.self, from: Data(#"{"color":"lime"}"#.utf8))
        #expect(colorOnly == ItemIcon(color: .lime))
        let emojiOnly = try JSONDecoder().decode(ItemIcon.self, from: Data(#"{"emoji":"🦊"}"#.utf8))
        #expect(emojiOnly == ItemIcon(emoji: "🦊"))
        #expect(String(data: try JSONEncoder().encode(emojiOnly), encoding: .utf8) == #"{"emoji":"🦊"}"#)
    }

    @Test func automaticIconIsStoredAsAbsent() {
        #expect(ItemIcon().storable == nil)
        #expect(ItemIcon(color: .red).storable == ItemIcon(color: .red))
    }

    @Test func unknownColorIdDecodesAsAutomaticColor() throws {
        let icon = try JSONDecoder().decode(ItemIcon.self, from: Data(#"{"emoji":"🚀","color":"teal"}"#.utf8))
        #expect(icon == ItemIcon(emoji: "🚀"))
    }

    @Test(arguments: ["🚀", "👩🏽‍💻", "🏳️‍🌈", "🇺🇦", "1️⃣", "☁️", "⚡️", "🛰️"])
    func validEmoji(_ text: String) {
        #expect(ItemIcon.isValidEmoji(text))
    }

    @Test(arguments: ["", "a", "ab", "🚀🚀", "1", "#", "©", "🇺"])
    func invalidEmoji(_ text: String) {
        #expect(!ItemIcon.isValidEmoji(text))
    }

    @Test func typingTakesTheLastEmoji() {
        #expect(ItemIcon.lastEmoji(in: "a") == nil)
        #expect(ItemIcon.lastEmoji(in: "ab") == nil)
        #expect(ItemIcon.lastEmoji(in: "🚀🚀") == "🚀")
        #expect(ItemIcon.lastEmoji(in: "🚀a🦊b") == "🦊")
        #expect(ItemIcon.lastEmoji(in: "x👩🏽‍💻") == "👩🏽‍💻")
    }

    // MARK: Badge glyph

    @Test func badgeLetterIsTheFirstGraphemeUppercasedOrQuestionMark() {
        #expect(BadgeGlyph.letter(for: "web-app") == .letter("W"))
        #expect(BadgeGlyph.letter(for: "проект") == .letter("П"))
        #expect(BadgeGlyph.letter(for: "_tmp") == .letter("?"))
        #expect(BadgeGlyph.letter(for: "") == .letter("?"))
        #expect(BadgeGlyph.letter(for: "🚀 launch") == .letter("?"))
        #expect(BadgeGlyph.glyph(for: "web-app", icon: ItemIcon(emoji: "🏳️‍🌈")) == .emoji("🏳️‍🌈"))
        #expect(BadgeGlyph.emoji("👩🏽‍💻").text == "👩🏽‍💻")
    }

    @Test func emojiSizesFollowTheContract() {
        #expect(BadgeGlyph.emoji("🚀").pointSize(letterSize: 17) == 21)
        #expect(BadgeGlyph.emoji("🚀").pointSize(letterSize: 14) == 18)
        #expect(BadgeGlyph.emoji("🚀").pointSize(letterSize: 10) == 13)
        #expect(BadgeGlyph.emoji("🚀").pointSize(letterSize: 9) == 11)
        #expect(BadgeGlyph.letter("A").pointSize(letterSize: 14) == 14)
    }

    // MARK: Storage

    @Test func oldProfileRecordWithoutIconDecodes() async {
        let defaults = isolatedDefaults()
        let json = """
        {"activeId":"p","profiles":[{"id":"p","name":"Home","baseURL":"http://10.0.0.1:4096/","username":"opencode","serverURLs":[]}]}
        """
        defaults.set(Data(json.utf8), forKey: "connection_profiles_v2")
        let store = UserDefaultsConnectionProfileStore(defaults: defaults, secureCredentialStore: BadgeTestCredentialStore())
        let loaded = await store.activeProfile()
        #expect(loaded?.id == "p")
        #expect(loaded?.icon == nil)
    }

    @Test func serverIconIsSavedOnTheProfileAndKeptByAFormSave() async throws {
        let defaults = isolatedDefaults()
        let store = UserDefaultsConnectionProfileStore(defaults: defaults, secureCredentialStore: BadgeTestCredentialStore())
        try await store.saveProfile(ConnectionProfile(
            baseURL: "http://192.0.2.10:4096/",
            username: "opencode",
            password: "test-password",
            id: "p",
            name: "Studio"
        ))
        await store.setIcon(profileID: "p", icon: ItemIcon(emoji: "🚀", color: .blue))
        #expect(await store.activeProfile()?.icon == ItemIcon(emoji: "🚀", color: .blue))

        // The edit form saves without knowing the icon; the stored one stays.
        var edited = try #require(await store.activeProfile())
        edited.name = "Studio 2"
        edited.icon = nil
        try await store.saveProfile(edited)
        #expect(await store.activeProfile()?.icon == ItemIcon(emoji: "🚀", color: .blue))

        // Reset stores the record without an icon key.
        await store.setIcon(profileID: "p", icon: ItemIcon())
        #expect(await store.activeProfile()?.icon == nil)
        let raw = try #require(defaults.data(forKey: "connection_profiles_v2"))
        #expect(String(decoding: raw, as: UTF8.self).contains("\"icon\"") == false)
    }

    @Test func removingAProfileDeletesItsProjectIconsAndColors() async throws {
        let defaults = isolatedDefaults()
        let store = UserDefaultsConnectionProfileStore(defaults: defaults, secureCredentialStore: BadgeTestCredentialStore())
        let icons = UserDefaultsBadgeIconStore(defaults: defaults)
        try await store.saveProfile(ConnectionProfile(baseURL: "http://192.0.2.10:4096/", username: "opencode", password: "", id: "p"))
        try await store.saveProfile(ConnectionProfile(baseURL: "http://192.0.2.11:4096/", username: "opencode", password: "", id: "q"))
        icons.setProjectIcon(profileID: "p", path: "/Users/example/web-app", icon: ItemIcon(color: .lime))
        icons.setStoredProjectColors(profileID: "p", ["/Users/example/web-app": "cyan"])
        icons.setProjectIcon(profileID: "q", path: "/Users/example/api", icon: ItemIcon(emoji: "🦊"))

        await store.removeProfile(id: "p")

        #expect(defaults.object(forKey: "projectIcons.p") == nil)
        #expect(defaults.object(forKey: "badgeColors.projects.p") == nil)
        #expect(icons.projectIcons(profileID: "p").isEmpty)
        #expect(icons.projectIcons(profileID: "q") == ["/Users/example/api": ItemIcon(emoji: "🦊")])
    }

    @Test func projectIconsRoundTripAndAutomaticRemovesTheEntry() {
        let icons = UserDefaultsBadgeIconStore(defaults: isolatedDefaults())
        icons.setProjectIcon(profileID: "p", path: "/a", icon: ItemIcon(emoji: "🚀", color: .rose))
        icons.setProjectIcon(profileID: "p", path: "/b", icon: ItemIcon(color: .green))
        #expect(icons.projectIcons(profileID: "p") == ["/a": ItemIcon(emoji: "🚀", color: .rose), "/b": ItemIcon(color: .green)])
        icons.setProjectIcon(profileID: "p", path: "/a", icon: .automatic)
        #expect(icons.projectIcons(profileID: "p") == ["/b": ItemIcon(color: .green)])
    }

    // MARK: Resolver

    @Test func resolverFillsTheStoresOnFirstResolveAndKeepsColorsWhenItemsChange() {
        let defaults = isolatedDefaults()
        let icons = UserDefaultsBadgeIconStore(defaults: defaults)
        let resolver = BadgeIconResolver(profileStore: EmptyBadgeProfileStore(), iconStore: icons)
        let profiles = ["srv-a", "srv-b"].map { ConnectionProfile(baseURL: "", username: "", password: "", id: $0, name: $0) }
        resolver.apply(profiles: profiles, activeProfileID: "srv-a", projectPaths: ["srv-a": ["/p/a", "/p/b", "/p/c"]])

        #expect(icons.storedProjectColors(profileID: "srv-a") == ["/p/a": "cyan", "/p/b": "blue", "/p/c": "violet"])
        #expect(icons.storedServerColors().count == 2)
        #expect(resolver.project(path: "/p/b", name: "b").accent == .blue)

        // Removing /p/a frees cyan; the others keep theirs.
        resolver.apply(profiles: profiles, activeProfileID: "srv-a", projectPaths: ["srv-a": ["/p/b", "/p/c"]])
        #expect(icons.storedProjectColors(profileID: "srv-a") == ["/p/b": "blue", "/p/c": "violet"])
    }

    @Test func editorPreviewDoesNotWriteTheStore() {
        let defaults = isolatedDefaults()
        let icons = UserDefaultsBadgeIconStore(defaults: defaults)
        let resolver = BadgeIconResolver(profileStore: EmptyBadgeProfileStore(), iconStore: icons)
        let profiles = [ConnectionProfile(baseURL: "", username: "", password: "", id: "srv", name: "Studio")]
        resolver.apply(profiles: profiles, activeProfileID: "srv", projectPaths: ["srv": ["/p/a", "/p/b"]])
        let before = icons.storedProjectColors(profileID: "srv")

        let model = ItemIconEditorModel(
            target: .project(profileID: "srv", serverName: "Studio", path: "/p/a", name: "a", subtitle: "/p/a"),
            resolver: resolver
        )
        model.send(.pickColor(.blue))
        model.send(.selectMode(.emoji))
        #expect(model.state.badge == BadgeIdentity(glyph: .emoji("🚀"), accent: .blue))
        #expect(model.state.usage[.blue] == 1)
        #expect(icons.storedProjectColors(profileID: "srv") == before)
        #expect(icons.projectIcons(profileID: "srv").isEmpty)

        model.send(.typeEmoji("ab🦊"))
        #expect(model.draft.emoji == "🦊")
        model.send(.selectMode(.letter))
        #expect(model.draft == ItemIcon(color: .blue))
        model.send(.reset)
        #expect(model.draft == .automatic)
    }

    @Test func cachedScreenStateShowsAChangedIconAtOnce() throws {
        let icons = UserDefaultsBadgeIconStore(defaults: isolatedDefaults())
        let resolver = BadgeIconResolver(profileStore: EmptyBadgeProfileStore(), iconStore: icons)
        let profiles = [ConnectionProfile(baseURL: "", username: "", password: "", id: "srv", name: "Studio")]
        let paths = ["srv": ["/p/a", "/p/b"]]
        resolver.apply(profiles: profiles, activeProfileID: "srv", projectPaths: paths)

        // Session Chat keeps the identity in its UI state; it holds the subject, not the colour.
        let identity = SessionChatProjectIdentity.folder("/p/a")
        let subject = try #require(identity.badge)
        #expect(subject.identity(in: resolver) == BadgeIdentity(glyph: "A", accent: .cyan))

        let redrawn = ObservationFlag()
        withObservationTracking {
            _ = subject.identity(in: resolver)
        } onChange: {
            redrawn.fired = true
        }
        icons.setProjectIcon(profileID: "srv", path: "/p/a", icon: ItemIcon(emoji: "🦊", color: .rose))
        resolver.apply(profiles: profiles, activeProfileID: "srv", projectPaths: paths)

        #expect(redrawn.fired)
        #expect(subject.identity(in: resolver) == BadgeIdentity(glyph: .emoji("🦊"), accent: .rose))
    }

    private func isolatedDefaults() -> UserDefaults {
        let suite = "BadgeIconTests.\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        return defaults
    }
}

private struct EmptyBadgeProfileStore: ConnectionProfileStore {
    func activeProfile() async -> ConnectionProfile? { nil }
    func saveProfile(_: ConnectionProfile) async throws {}
    func addedWorktrees(serverBaseURL _: String) async -> [String] { [] }
    func addWorktree(serverBaseURL _: String, worktree _: String) async {}
    func removeWorktree(serverBaseURL _: String, worktree _: String) async {}
    func setAddedWorktrees(serverBaseURL _: String, worktrees _: [String]) async {}
    func clearAll() async {}
}

private final class BadgeTestCredentialStore: SecureCredentialStore, @unchecked Sendable {
    private var passwords: [String: String] = [:]

    func readPassword(serverBaseURL: String) -> String? { passwords[serverBaseURL] }
    func writePassword(serverBaseURL: String, password: String) throws { passwords[serverBaseURL] = password }
    func deletePassword(serverBaseURL: String) { passwords.removeValue(forKey: serverBaseURL) }
    func clearAll() { passwords.removeAll() }
}

private final class ObservationFlag: @unchecked Sendable {
    var fired = false
}
