package dev.opencode.mobile.domain.worktree

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs worktree creates that must finish after their screen closes. Lives as long as the app
 * process; each create in it ends with its request, which the HTTP client's timeout bounds.
 */
@Singleton
class WorktreeCreateScope(
    val coroutineScope: CoroutineScope,
) {
    @Inject
    constructor() : this(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
}
