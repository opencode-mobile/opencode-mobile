import Foundation

@MainActor
protocol PermissionLiveStore: AnyObject, Sendable {
    func observePermissions(directory: String) -> AsyncStream<[PermissionRequest]>
    /// The pending permissions a live observation of `directory` already holds, readable before the first
    /// paint; nil when nothing observes it or nothing has loaded yet.
    func currentPermissions(directory: String) -> [PermissionRequest]?
    func clearCache()
    func invalidate(directory: String?)
}

extension PermissionLiveStore {
    func currentPermissions(directory: String) -> [PermissionRequest]? { nil }

    func invalidate(directory: String?) {}
}
