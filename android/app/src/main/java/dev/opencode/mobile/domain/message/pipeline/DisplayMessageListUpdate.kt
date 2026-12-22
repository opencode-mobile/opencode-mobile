package dev.opencode.mobile.domain.message

sealed interface DisplayMessageListUpdate {
    data class Messages(
        val messages: List<DisplayMessage>,
        /** The sync state: still unconfirmed cache (drives Syncing chrome; cleared on confirm). */
        val isFromCache: Boolean = false,
        val hasOlder: Boolean = false,
        /**
         * Where these rows came from: the cache seed, even when the network confirmed it while
         * they were being prepared. Sync timing labels the painted frame with it.
         */
        val contentFromCache: Boolean = isFromCache,
    ) : DisplayMessageListUpdate

    data class LoadFailed(
        val error: Throwable,
    ) : DisplayMessageListUpdate

    /** Network confirmed cache without a second UI snapshot (frame identity unchanged). */
    data class CacheSyncConfirmed(
        val hasOlder: Boolean = false,
    ) : DisplayMessageListUpdate
}
