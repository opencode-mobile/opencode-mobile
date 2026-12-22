import Foundation

nonisolated enum DisplayMessageListUpdate: Sendable {
    /// `isFromCache`: the sync state, still-unconfirmed cache (drives Syncing chrome; cleared on
    /// confirm). `contentFromCache`: where these rows came from, the cache seed even when the
    /// network confirmed it while they were being prepared; sync timing labels the painted
    /// frame with it. Same as Android.
    case messages([DisplayMessage], isFromCache: Bool, contentFromCache: Bool)

    static func messages(_ messages: [DisplayMessage], isFromCache: Bool) -> DisplayMessageListUpdate {
        .messages(messages, isFromCache: isFromCache, contentFromCache: isFromCache)
    }
    case loadFailed(Error)
    /// Network confirmed cache without a second UI snapshot (fingerprint unchanged).
    case cacheSyncConfirmed
}
