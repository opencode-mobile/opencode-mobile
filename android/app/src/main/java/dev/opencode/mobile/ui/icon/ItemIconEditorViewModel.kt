package dev.opencode.mobile.ui.icon

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.icon.BadgeIconRepository
import dev.opencode.mobile.domain.icon.BadgeIconScope
import dev.opencode.mobile.domain.icon.BadgeIconSnapshot
import dev.opencode.mobile.domain.icon.ItemIcon
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.ui.components.OpenCodeIconEditorKind
import dev.opencode.mobile.ui.components.OpenCodeIconEditorState
import dev.opencode.mobile.ui.components.compactHomePath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The server or project whose icon the editor changes. */
sealed interface ItemIconTarget {
    val name: String

    /** A saved server; [host] is the example row's subtitle. */
    data class Server(
        val profileId: String,
        override val name: String,
        val host: String,
    ) : ItemIconTarget

    /** A project on [profileId], keyed by its primary [path]. */
    data class Project(
        val profileId: String,
        val path: String,
        override val name: String,
        val serverName: String,
    ) : ItemIconTarget
}

/** The open editor: its target, the draft, and what the editor component shows. */
data class ItemIconEditorUiState(
    val target: ItemIconTarget,
    val draft: ItemIcon,
    val editor: OpenCodeIconEditorState,
)

/**
 * Screen Model of the server and project icon editor sheet. The draft resolves against a copy of
 * the stored colors on every change; only Done writes it, and dismissing discards it.
 */
@HiltViewModel
class ItemIconEditorViewModel
    @Inject
    constructor(
        private val repository: BadgeIconRepository,
    ) : ViewModel() {
        private val open = MutableStateFlow<Pair<ItemIconTarget, ItemIcon>?>(null)

        /** Saved icons and resolved colors, for rows that summarise an icon (Edit server). */
        val badges: StateFlow<BadgeIconSnapshot> = repository.snapshot

        val uiState: StateFlow<ItemIconEditorUiState?> =
            combine(open, repository.snapshot) { opened, snapshot ->
                opened?.let { (target, draft) -> present(target, draft, snapshot) }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

        /** Opens the editor on [target]'s saved icon. */
        fun open(target: ItemIconTarget) {
            val saved = scopeOf(target, repository.snapshot.value).icon(keyOf(target)) ?: ItemIcon.Automatic
            open.value = target to saved
        }

        fun setEmoji(emoji: String?) = updateDraft { it.copy(emoji = emoji) }

        fun setColor(color: LetterAccent?) = updateDraft { it.copy(color = color) }

        fun reset() = updateDraft { ItemIcon.Automatic }

        fun dismiss() {
            open.value = null
        }

        /** Saves the draft and closes the editor. */
        fun done() {
            val (target, draft) = open.value ?: return
            open.value = null
            viewModelScope.launch {
                try {
                    when (target) {
                        is ItemIconTarget.Server -> repository.setServerIcon(target.profileId, draft)
                        is ItemIconTarget.Project -> repository.setProjectIcon(target.profileId, target.path, draft)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    DiagnosticLog.warning(DiagnosticLogArea.Connection, "badge icon was not saved", error)
                }
            }
        }

        private fun updateDraft(transform: (ItemIcon) -> ItemIcon) {
            val (target, draft) = open.value ?: return
            open.value = target to transform(draft)
        }

        companion object {
            fun keyOf(target: ItemIconTarget): String =
                when (target) {
                    is ItemIconTarget.Server -> target.profileId.ifBlank { target.name }
                    is ItemIconTarget.Project -> target.path
                }

            fun scopeOf(
                target: ItemIconTarget,
                snapshot: BadgeIconSnapshot,
            ): BadgeIconScope =
                when (target) {
                    is ItemIconTarget.Server -> snapshot.servers
                    is ItemIconTarget.Project -> snapshot.projectScope(target.profileId)
                }

            /** The editor for [draft] on [target], resolved against [snapshot] without writing it. */
            fun present(
                target: ItemIconTarget,
                draft: ItemIcon,
                snapshot: BadgeIconSnapshot,
            ): ItemIconEditorUiState {
                val preview = scopeOf(target, snapshot).preview(keyOf(target), draft)
                return ItemIconEditorUiState(
                    target = target,
                    draft = draft,
                    editor =
                        OpenCodeIconEditorState(
                            kind =
                                when (target) {
                                    is ItemIconTarget.Server -> OpenCodeIconEditorKind.Server
                                    is ItemIconTarget.Project -> OpenCodeIconEditorKind.Project
                                },
                            name = target.name,
                            subtitle =
                                when (target) {
                                    is ItemIconTarget.Server -> target.host
                                    is ItemIconTarget.Project -> compactHomePath(target.path)
                                },
                            emoji = draft.emoji,
                            pickedColor = draft.color,
                            resolvedColor = preview.color,
                            othersUsing = preview.othersUsing,
                            serverName = (target as? ItemIconTarget.Project)?.serverName.orEmpty(),
                        ),
                )
            }
        }
    }
