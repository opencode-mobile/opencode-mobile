package dev.opencode.mobile

import androidx.navigation3.runtime.NavKey
import dev.opencode.mobile.ui.changes.ChangeSource
import dev.opencode.mobile.ui.componentgallery.ComponentGalleryEntryId
import kotlinx.serialization.Serializable

@Serializable data object ProjectListHome : NavKey

@Serializable data object SettingsHome : NavKey

@Serializable data object ConnectionSetupHome : NavKey

@Serializable data object ServersHome : NavKey

/** The Notifications screen (#1273); [focusProfileId] is the server it opens on, from Edit server. */
@Serializable data class NotificationsHome(
    val focusProfileId: String? = null,
) : NavKey

/** Server Health of Connection Profile [profileId]. */
@Serializable data class ServerHealth(
    val profileId: String,
) : NavKey

/** Settings › Agents (#1278). */
@Serializable data object AgentsHome : NavKey

@Serializable data object AppearanceHome : NavKey

@Serializable data object LanguageHome : NavKey

@Serializable data object ThemePickerHome : NavKey

/** Settings › Speech models (#1347); [openSearch] opens it on Find more models, from a composer's card. */
@Serializable data class SpeechModelsHome(
    val openSearch: Boolean = false,
) : NavKey

/** Settings › Speech models › Storage. */
@Serializable data object SpeechModelsStorageHome : NavKey

@Serializable data object SyntaxPickerHome : NavKey

@Serializable data object DiagnosticLogsHome : NavKey

@Serializable data object DeveloperToolsHome : NavKey

@Serializable data object WhatsNewHome : NavKey

@Serializable data object PrivacySecurityHome : NavKey

@Serializable data object StorageHome : NavKey

@Serializable data object AboutHome : NavKey

/** Settings › About › Support us (#1430). */
@Serializable data object SupportUsHome : NavKey

@Serializable data object FeatureFlagsHome : NavKey

@Serializable data object ComponentGalleryHome : NavKey

@Serializable data object SessionChatPlaygroundHome : NavKey

@Serializable data class ComponentGalleryDetail(
    val entryId: ComponentGalleryEntryId,
) : NavKey

@Serializable data object TerminalsCatalog : NavKey

/** Archived sessions of Home scope [scopeId] (`all`, a project key or a worktree scope id). */
@Serializable data class ArchivedSessions(
    val scopeId: String,
) : NavKey

@Serializable data object WorktreesHome : NavKey

/**
 * All sessions (#1217), opened from Home with Home's scope [homeFilterId]; its project chips
 * start there and never change Home's own scope. Search sessions (#1336) opens it with
 * [focusSearch], so its field takes focus.
 */
@Serializable data class AllSessionsHome(
    val homeFilterId: String,
    val focusSearch: Boolean = false,
) : NavKey

/** Root of the Home split view's trailing pane stack while no session is selected. */
@Serializable data object HomeSessionPanePlaceholder : NavKey

@Serializable data class Terminal(
    val worktree: String,
    val projectTitle: String,
    val ptyId: String? = null,
) : NavKey

@Serializable data class SessionChat(
    val sessionId: String,
    val sessionTitle: String,
    val worktree: String,
    val optimisticNavigationInstanceId: String? = null,
    val parentId: String? = null,
) : NavKey

@Serializable data class SessionContext(
    val sessionId: String,
    val worktree: String,
) : NavKey

@Serializable data class Changes(
    val sessionId: String,
    val worktree: String,
    val messageId: String? = null,
    val initialSource: ChangeSource = ChangeSource.LastTurn,
    val initialFilePath: String? = null,
) : NavKey

/** Read-only File Browser rooted at a Session Chat worktree. */
@Serializable data class FileBrowser(
    val worktree: String,
) : NavKey

/**
 * A collapsed tool group opened from Session Chat. It names the group's tools by block id only;
 * the route resolves them from the session's transcript, so this key (saved state, and printed
 * by Navigation3) stays small however large the tools' output is (#1033).
 */
@Serializable data class SessionToolGroup(
    val sessionId: String,
    val worktree: String,
    /** The directory the session's transcript is loaded under; differs from [worktree] after a move. */
    val transcriptWorktree: String = worktree,
    val parentId: String? = null,
    val blockID: String,
    /** App text or server content, resolved when the route is shown so it follows the app language. */
    val title: @Serializable(with = dev.opencode.mobile.ui.sessionchat.UiTextSerializer::class) dev.opencode.mobile.domain.text.UiText,
    val subtitle: @Serializable(with = dev.opencode.mobile.ui.sessionchat.UiTextSerializer::class) dev.opencode.mobile.domain.text.UiText? = null,
    val messageId: String,
    val owningTurnMessageId: String? = null,
    val supportsSessionMessageDiff: Boolean,
    val lastTurnDiffUnavailable: Boolean = false,
    /** The members' tool card block ids ([dev.opencode.mobile.domain.message.PresentationBlockId.direct]), in call order. */
    val memberBlockIDs: List<String>,
) : NavKey
