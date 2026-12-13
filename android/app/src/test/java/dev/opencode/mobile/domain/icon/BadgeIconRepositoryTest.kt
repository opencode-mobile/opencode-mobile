package dev.opencode.mobile.domain.icon

import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileCatalog
import dev.opencode.mobile.domain.connection.ConnectionProfileStore
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.ui.components.BadgeGlyph
import dev.opencode.mobile.ui.components.BadgeSubject
import dev.opencode.mobile.ui.icon.ItemIconEditorViewModel
import dev.opencode.mobile.ui.icon.ItemIconTarget
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BadgeIconRepositoryTest {
    private val studio = ConnectionProfile(id = "srv-a", baseUrl = "http://192.0.2.10:4096/", username = "opencode", name = "Studio")
    private val laptop = ConnectionProfile(id = "srv-b", baseUrl = "http://192.0.2.11:4096/", username = "opencode", name = "laptop")

    @Test
    fun firstReadStoresAutomaticColorsForExistingInstalls() =
        runTest {
            val store = BadgeStore(listOf(studio, laptop), projects = mapOf("srv-a" to listOf("/p/a", "/p/b", "/p/c")))

            val snapshot = BadgeIconRepository(store).readSnapshot()

            assertEquals(mapOf("/p/a" to "cyan", "/p/b" to "blue", "/p/c" to "violet"), store.projectColors["srv-a"])
            assertEquals(snapshot.servers.resolution.nextStored, store.serverColors)
            assertEquals(1, store.saves)
        }

    @Test
    fun storedColorsStayWhenAProjectIsAdded() =
        runTest {
            val store = BadgeStore(listOf(studio), projects = mapOf("srv-a" to listOf("/p/a", "/p/b", "/p/c")))
            BadgeIconRepository(store).readSnapshot()
            store.projects = mapOf("srv-a" to listOf("/p/d", "/p/a", "/p/b", "/p/c"))

            val snapshot = BadgeIconRepository(store).readSnapshot()

            val scope = snapshot.projectScope("srv-a")
            assertEquals(LetterAccent.Cyan, scope.color("/p/a"))
            assertEquals(LetterAccent.Blue, scope.color("/p/b"))
            assertEquals(LetterAccent.Violet, scope.color("/p/c"))
            assertEquals(LetterAccent.Rose, scope.color("/p/d"))
        }

    @Test
    fun customIconsResolveForEveryBadge() =
        runTest {
            val store =
                BadgeStore(
                    listOf(studio.copy(icon = ItemIcon(emoji = "🚀", color = LetterAccent.Red)), laptop),
                    projects = mapOf("srv-a" to listOf("/p/a")),
                    projectIcons = mapOf("srv-a" to mapOf("/p/a" to ItemIcon(emoji = "👩🏽‍💻"))),
                )

            val snapshot = BadgeIconRepository(store).readSnapshot()

            val server = snapshot.resolve(BadgeSubject.server("srv-a", "Studio"))
            assertEquals(BadgeGlyph.Emoji("🚀"), server.glyph)
            assertEquals(LetterAccent.Red, server.accent)
            val project = snapshot.resolve(BadgeSubject.project("/p/a", "web"))
            assertEquals(BadgeGlyph.Emoji("👩🏽‍💻"), project.glyph)
            assertEquals(BadgeGlyph.Letter("L"), snapshot.resolve(BadgeSubject.server("srv-b", "laptop")).glyph)
        }

    @Test
    fun editorPreviewsTheDraftWithoutWritingTheStore() =
        runTest {
            val store = BadgeStore(listOf(studio), projects = mapOf("srv-a" to listOf("/p/a", "/p/b", "/p/c")))
            val snapshot = BadgeIconRepository(store).readSnapshot()
            val saves = store.saves
            val target = ItemIconTarget.Project("srv-a", "/p/c", "c", "Studio")

            val state = ItemIconEditorViewModel.present(target, ItemIcon(color = LetterAccent.Cyan), snapshot)

            assertEquals(LetterAccent.Cyan, state.editor.resolvedColor)
            assertEquals(mapOf(LetterAccent.Cyan to 1, LetterAccent.Blue to 1), state.editor.othersUsing)
            assertEquals(saves, store.saves)
            val automatic = ItemIconEditorViewModel.present(target, ItemIcon.Automatic, snapshot)
            assertEquals(LetterAccent.Violet, automatic.editor.resolvedColor)
            assertNull(automatic.editor.pickedColor)
        }
}

private class BadgeStore(
    private val profiles: List<ConnectionProfile>,
    var projects: Map<String, List<String>> = emptyMap(),
    private val projectIcons: Map<String, Map<String, ItemIcon>> = emptyMap(),
) : ConnectionProfileStore {
    var serverColors: Map<String, String> = emptyMap()
    val projectColors = mutableMapOf<String, Map<String, String>>()
    var saves = 0

    override suspend fun activeProfile(): ConnectionProfile? = profiles.firstOrNull()

    override suspend fun catalogWithoutPasswords(): ConnectionProfileCatalog =
        ConnectionProfileCatalog(profiles, profiles.firstOrNull()?.id)

    override suspend fun badgeIconRecords(): BadgeIconRecords = BadgeIconRecords(serverColors, projectIcons, projectColors.toMap())

    override suspend fun saveBadgeColors(
        servers: Map<String, String>?,
        projects: Map<String, Map<String, String>>,
    ) {
        saves++
        servers?.let { serverColors = it }
        projectColors.putAll(projects)
    }

    override suspend fun saveProfile(profile: ConnectionProfile) = Unit

    override suspend fun addedWorktrees(serverBaseUrl: String): List<String> = emptyList()

    override suspend fun addedWorktreesForProfile(
        profileId: String,
        serverBaseUrl: String,
    ): List<String> = projects[profileId].orEmpty()

    override suspend fun addWorktree(
        serverBaseUrl: String,
        worktree: String,
    ) = Unit

    override suspend fun removeWorktree(
        serverBaseUrl: String,
        worktree: String,
    ) = Unit

    override suspend fun setAddedWorktrees(
        serverBaseUrl: String,
        worktrees: List<String>,
    ) = Unit

    override suspend fun clearAll() = Unit
}
