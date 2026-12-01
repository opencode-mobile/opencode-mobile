package dev.opencode.mobile.domain.push

import dev.opencode.mobile.domain.connection.ConnectionProfileStore
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.message.FollowUpDelivery
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts installing the OpenCode Mobile notifications plugin on a profile's server (#1171): a new
 * session there, prompted to run `opencode plugin add`. The user approves the shell permission in
 * that session, so the result is the session to open. It works for any saved profile through its
 * own client, the same way notification replies do; opening the session switches profile.
 */
@Singleton
class PushPluginSetup
    @Inject
    constructor(
        private val remotes: ProfilePushRemotes,
        private val profileStore: ConnectionProfileStore,
    ) {
        /** The new session, or null when the server couldn't be reached or refused. */
        suspend fun start(profileId: String): PushDeepLink? {
            val profile = remotes.profile(profileId) ?: return null
            val directory = runCatching { profileStore.addedWorktreesForProfile(profileId, profile.baseUrl).firstOrNull() }.getOrNull()
            return try {
                remotes.withSessions(profileId) { api ->
                    val session = api.createSessionV2(directory = directory)
                    api.promptTextV2(id = session.id, text = PROMPT, delivery = FollowUpDelivery.Steer.wireValue)
                    PushDeepLink(
                        profileId = profileId,
                        sessionId = session.id,
                        directory = session.location?.directory ?: directory,
                        title = session.title,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                DiagnosticLog.warning(DiagnosticLogArea.Push, "push plugin setup failed ${error::class.java.simpleName}")
                null
            }
        }

        companion object {
            /** The prompt from the plugin contract, word for word. */
            const val PROMPT =
                "Install the OpenCode Mobile notifications plugin by running " +
                    "`opencode plugin add 'github:opencode-mobile/push-plugin#semver:^1'`. " +
                    "Then confirm it loaded with `opencode plugin list`. Don't change anything else."
        }
    }
