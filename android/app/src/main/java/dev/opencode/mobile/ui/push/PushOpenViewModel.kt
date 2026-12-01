package dev.opencode.mobile.ui.push

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.opencode.mobile.domain.connection.ConnectionSessionCoordinator
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.push.PushDeepLink
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/** Opens a tapped push notification's Connection Profile (#1171); navigation then opens its session. */
@HiltViewModel
class PushOpenViewModel
    @Inject
    constructor(
        private val connectionSessionCoordinator: ConnectionSessionCoordinator,
    ) : ViewModel() {
        enum class Result { Missing, Active, Switched }

        suspend fun activate(link: PushDeepLink): Result {
            if (connectionSessionCoordinator.currentProfile()?.id == link.profileId) return Result.Active
            if (connectionSessionCoordinator.listProfiles().none { it.id == link.profileId }) return Result.Missing
            return try {
                connectionSessionCoordinator.switchProfile(link.profileId)
                Result.Switched
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                DiagnosticLog.warning(DiagnosticLogArea.Push, "push open switch failed", error)
                Result.Missing
            }
        }
    }
