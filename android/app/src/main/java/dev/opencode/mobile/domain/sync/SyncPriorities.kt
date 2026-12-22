package dev.opencode.mobile.domain.sync

/** The priority a key loads at, from its kind and the focused transcript (design 4.4). */
internal object SyncPriorities {
    fun of(
        key: ProjectionKey,
        spec: LoadSpec,
        focused: ProjectionKey.Transcript?,
        manual: Boolean,
    ): SyncPriority {
        if (manual) return SyncPriority.Interactive
        spec.priority?.let { return it }
        return when (key) {
            is ProjectionKey.Transcript ->
                if (key == focused) SyncPriority.Interactive else SyncPriority.Secondary
            is ProjectionKey.SessionStatuses,
            is ProjectionKey.SessionList,
            -> SyncPriority.Visible
            is ProjectionKey.Permissions,
            is ProjectionKey.Questions,
            -> if (focused?.directory == key.directory) SyncPriority.Visible else SyncPriority.Secondary
            is ProjectionKey.Todos -> SyncPriority.Secondary
        }
    }
}
