package dev.opencode.mobile.domain.live

import dev.opencode.mobile.domain.session.PermissionRequest
import dev.opencode.mobile.domain.session.QuestionRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** No pending permissions anywhere: for screens and tests without a server. */
object IdlePermissionLiveStore : PermissionLiveStore {
    override fun observePermissions(directory: String): Flow<List<PermissionRequest>> = flowOf(emptyList())

    override fun clearCache() = Unit
}

/** No pending questions anywhere: for screens and tests without a server. */
object IdleQuestionLiveStore : QuestionLiveStore {
    override fun observeQuestions(directory: String): Flow<List<QuestionRequest>> = flowOf(emptyList())

    override fun clearCache() = Unit
}
