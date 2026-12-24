package dev.opencode.mobile.domain.agent

import dev.opencode.mobile.domain.diagnostic.LogSafeCause
import dev.opencode.mobile.domain.text.TitleCaseIdentifier

data class SelectableAgent(
    val id: String,
    val displayName: String,
    val description: String? = null,
    /** The model the agent is configured to run with; null when it follows the session's. */
    val model: AgentModelRef? = null,
) {
    companion object {
        const val DefaultId = "build"

        val Fallback =
            listOf(
                SelectableAgent(id = "build", displayName = "Build"),
                SelectableAgent(id = "plan", displayName = "Plan"),
            )

        fun displayNameFor(id: String): String = TitleCaseIdentifier.displayName(id)
    }
}

/** An agent's configured model: provider, model id, and optional variant (reasoning effort). */
data class AgentModelRef(
    val providerId: String,
    val modelId: String,
    val variant: String? = null,
) {
    /** The config's short form: `provider/model` or `provider/model#variant`. */
    val configValue: String = "$providerId/$modelId" + (variant?.takeIf { it.isNotBlank() }?.let { "#$it" } ?: "")
}

/** Kind of agent in Settings › Agents. */
enum class AgentKind {
    Primary,
    Subagent,
}

/** An agent as Settings › Agents lists it: every agent that is not hidden. */
data class ConfigurableAgent(
    val id: String,
    val displayName: String,
    val description: String?,
    val kind: AgentKind,
    val model: AgentModelRef?,
)

data class MentionableAgent(
    val name: String,
    val description: String? = null,
)

data class AgentMention(
    val id: String,
    val name: String,
    val start: Int,
    val end: Int,
) {
    val token: String get() = "@$name"
}

/** A project file referenced from the composer. Separate from an agent mention and from an Attachment. */
data class FileMention(
    val id: String,
    val path: String,
    val start: Int,
    val end: Int,
) {
    val token: String get() = "@$path"
}

/** A v2 skill admitted from the composer as an inline `/name` span. */
data class SkillMention(
    val id: String,
    val skillId: String,
    val name: String,
    val start: Int,
    val end: Int,
) {
    val token: String get() = "/$name"
}

data class AgentPartPayload(
    val name: String,
    val sourceValue: String,
    val start: Int,
    val end: Int,
)

data class SkillPartPayload(
    val skillId: String,
    val name: String,
    val sourceValue: String,
    val start: Int,
    val end: Int,
)

data class FilePartPayload(
    val path: String,
    val filename: String,
    val sourceValue: String,
    val start: Int,
    val end: Int,
)

data class MentionInsertResult(
    val text: String,
    val cursor: Int,
    val mentions: List<AgentMention>,
    val fileMentions: List<FileMention> = emptyList(),
    val skillMentions: List<SkillMention> = emptyList(),
)

data class MentionReconcileResult(
    val text: String,
    val cursor: Int,
    val mentions: List<AgentMention>,
    val fileMentions: List<FileMention> = emptyList(),
    val skillMentions: List<SkillMention> = emptyList(),
)

data class TrimmedPrompt(
    val text: String,
    val agentMentions: List<AgentMention>,
    val fileMentions: List<FileMention> = emptyList(),
    val skillMentions: List<SkillMention> = emptyList(),
)

sealed class ComposerSuggestionMode {
    data object None : ComposerSuggestionMode()

    /** [isLeading]: the open `/` sits at offset 0, so server commands are offered too. */
    data class Slash(
        val query: String,
        val isLeading: Boolean = true,
    ) : ComposerSuggestionMode()

    data class At(
        val query: String,
    ) : ComposerSuggestionMode()
}

sealed class AgentError : Exception() {
    data class Transport(
        override val cause: Throwable,
    ) : AgentError()

    data class Http(
        val statusCode: Int,
        override val message: String?,
    ) : AgentError(),
        LogSafeCause {
        override val logCause: String get() = "HTTP $statusCode"
    }

    data class Decoding(
        override val cause: Throwable,
    ) : AgentError()

    /** The server cannot set an agent's model (v1, or a v2 release without the route). */
    data object Unsupported : AgentError() {
        private fun readResolve(): Any = Unsupported
    }
}
