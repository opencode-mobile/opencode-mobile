import Foundation
import Observation

/// Project folders the connected server says are gone: moved, renamed or deleted while the app
/// still lists the project. `V2LocationCache` and `ModelCatalogStore` record each answer, so any
/// later success for the folder clears it. Holds the current connection only. Same on Android.
@MainActor
@Observable
final class MissingFolderStore {
    /// Canonical directories.
    private(set) var directories: Set<String> = []

    func record(_ directory: String, isMissing: Bool) {
        let canonical = ServerPathPolicy.canonical(directory)
        guard directories.contains(canonical) != isMissing else { return }
        if isMissing {
            directories.insert(canonical)
        } else {
            directories.remove(canonical)
        }
    }

    /// Another connection, or Settings "Clear cache".
    func clear() {
        if !directories.isEmpty { directories.removeAll() }
    }
}

/// Reads the v2 `LocationNotFoundError` 404. A bare 404 (an older server without the route) says
/// nothing about the folder.
nonisolated enum MissingFolderError {
    static func matches(_ error: Error) -> Bool {
        switch error {
        // The session list and project resolution read `/api/location` through their own clients.
        case let ModelSelectionError.http(404, body),
             let ProjectsAPIError.httpStatus(404, body),
             let SessionsAPIError.httpStatus(404, body):
            if case .notFound = ServerErrorMessage.reason(body) { return true }
            return false
        default:
            return false
        }
    }
}
