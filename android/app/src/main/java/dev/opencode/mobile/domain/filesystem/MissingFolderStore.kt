package dev.opencode.mobile.domain.filesystem

import dev.opencode.mobile.data.remote.HttpBodyResponseException
import dev.opencode.mobile.domain.model.ModelSelectionError
import dev.opencode.mobile.domain.session.ServerErrorMessage
import dev.opencode.mobile.domain.session.ServerErrorReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Project folders the connected server says are gone: moved, renamed or deleted while the app
 * still lists the project. `V2LocationCache` and `ModelCatalogStore` record each answer, so any
 * later success for the folder clears it. Holds the current connection only. Same on iOS.
 */
@Singleton
class MissingFolderStore
    @Inject
    constructor() {
        private val _directories = MutableStateFlow<Set<String>>(emptySet())

        /** Canonical directories. */
        val directories: StateFlow<Set<String>> = _directories.asStateFlow()

        fun record(
            directory: String,
            isMissing: Boolean,
        ) {
            val canonical = ServerPathPolicy.canonical(directory)
            _directories.update { if (isMissing) it + canonical else it - canonical }
        }

        /** Another connection, or Settings "Clear cache". */
        fun clear() {
            _directories.value = emptySet()
        }
    }

/**
 * Reads the v2 `LocationNotFoundError` 404. A bare 404 (an older server without the route) says
 * nothing about the folder.
 */
object MissingFolderError {
    fun matches(error: Throwable): Boolean {
        val body =
            when (error) {
                is ModelSelectionError.Http -> error.message.takeIf { error.statusCode == NOT_FOUND }
                is HttpBodyResponseException -> error.bodyText.takeIf { error.response.status.value == NOT_FOUND }
                else -> null
            }
        return ServerErrorMessage.reason(body) is ServerErrorReason.NotFound
    }

    private const val NOT_FOUND = 404
}
