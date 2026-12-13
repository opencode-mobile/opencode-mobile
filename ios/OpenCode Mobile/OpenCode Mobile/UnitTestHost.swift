import Foundation

/// Unit tests run inside the app, which hosts the test bundle. There the app's own startup
/// (push registration, the hang watchdog, release observability, the root view and its live
/// connections) only competes with the tests for the main actor and fills the log, so the app
/// skips it. UI tests launch the app as a separate process without this variable, so they get
/// the real startup.
enum UnitTestHost {
    static let isActive: Bool = {
        #if DEBUG
        ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] != nil
        #else
        false
        #endif
    }()
}
