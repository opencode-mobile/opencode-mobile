import XCTest

/// Captures the screens of `scripts/evidence/screens.json` in light and dark, against the store
/// screenshot fixture server. `scripts/evidence.sh` runs it; any other run skips it.
/// `ScreenEvidenceTest` is the Android counterpart.
final class ScreenEvidenceUITests: XCTestCase {
    private struct Plan: Decodable {
        let serverURL: String
        let password: String
        let screens: [Screen]
    }

    private struct Screen: Decodable {
        let name: String
        /// Ends with a `wait` for the text that shows the screen is up.
        let steps: [Step]
    }

    private struct Step: Decodable {
        enum Action: String, Decodable { case tap, scroll, scrollUp, wait }
        let action: Action
        let target: String
    }

    private struct StepFailure: Error {
        let message: String
    }

    private static let stepTimeout: TimeInterval = 20
    private static let restyleTimeout: TimeInterval = 3
    /// A long page takes many drags, each of which waits for the app to settle.
    private static let scrollTimeout: TimeInterval = 90

    @MainActor
    func testCapture() throws {
        let environment = ProcessInfo.processInfo.environment
        guard let planPath = environment["EVIDENCE_PLAN"], let outPath = environment["EVIDENCE_OUT"] else {
            throw XCTSkip("Run scripts/evidence.sh to capture screens.")
        }
        let plan = try JSONDecoder().decode(Plan.self, from: Data(contentsOf: URL(fileURLWithPath: planPath)))
        let out = URL(fileURLWithPath: outPath, isDirectory: true)
        // One screen that cannot be reached must not cost the others their images.
        continueAfterFailure = true
        for screen in plan.screens {
            let app = XCUIApplication()
            do {
                try capture(screen, of: plan, in: app, to: out)
            } catch let failure as StepFailure {
                let shown = app.staticTexts.allElementsBoundByIndex.prefix(40).map(\.label).filter { !$0.isEmpty }
                let message = "\(failure.message). On screen: \(shown.joined(separator: " | "))"
                try Data(message.utf8).write(to: out.appendingPathComponent("ios-\(screen.name).error.txt"))
                try pngData().write(to: out.appendingPathComponent("ios-\(screen.name)-failed.png"))
                XCTFail("\(screen.name): \(message)")
            }
        }
    }

    @MainActor
    private func capture(_ screen: Screen, of plan: Plan, in app: XCUIApplication, to out: URL) throws {
        try setAppearance("light", in: out)
        app.launchArguments = [
            "-OPENCODE_STORE_SERVER_URL", plan.serverURL,
            "-OPENCODE_STORE_SERVER_PASSWORD", plan.password,
            // Long enough to be shortened in a row.
            "-OPENCODE_STORE_OTHER_SERVER_URL", "https://a1b2c3d4e5f6a7b8.home-server.tunnel.example.com",
            // A seeded app reads as an existing install, which would get the What's new sheet.
            "-whatsNew.lastSeenVersion", "9999.0.0",
        ]
        try open(screen, in: app)
        try settledScreenshot().write(to: out.appendingPathComponent("ios-\(screen.name)-light.png"))
        try setAppearance("dark", in: out)
        // A snackbar can be gone by the time the appearance has changed.
        if let ready = screen.steps.last {
            do {
                try perform(ready, timeout: Self.restyleTimeout, in: app)
            } catch is StepFailure {
                try open(screen, in: app)
            }
        }
        try settledScreenshot().write(to: out.appendingPathComponent("ios-\(screen.name)-dark.png"))
    }

    @MainActor
    private func open(_ screen: Screen, in app: XCUIApplication) throws {
        app.launch()
        for (index, step) in screen.steps.enumerated() {
            let isLastAction = index == screen.steps.count - 2
            try perform(step, before: isLastAction ? screen.steps.last?.target : nil, in: app)
        }
    }

    /// `XCUIDevice.appearance` has no effect on the iOS 27 simulator, so capture-ios.sh switches
    /// it with simctl: it reads the request and deletes the file when done.
    @MainActor
    private func setAppearance(_ appearance: String, in out: URL) throws {
        let request = out.appendingPathComponent("appearance.request")
        try Data(appearance.utf8).write(to: request, options: .atomic)
        let deadline = Date().addingTimeInterval(Self.stepTimeout)
        while FileManager.default.fileExists(atPath: request.path) {
            guard Date() < deadline else { throw StepFailure(message: "switch to \(appearance) timed out") }
            RunLoop.current.run(until: Date().addingTimeInterval(0.05))
        }
    }

    /// `ready` is the text that shows the next screen is up, so it must not be on this one.
    @MainActor
    private func perform(_ step: Step, before ready: String? = nil, timeout: TimeInterval? = nil, in app: XCUIApplication) throws {
        let isScroll = step.action == .scroll || step.action == .scrollUp
        let deadline = Date().addingTimeInterval(timeout ?? (isScroll ? Self.scrollTimeout : Self.stepTimeout))
        while Date() < deadline {
            if let element = find(step.target, in: app, hittable: step.action != .wait) {
                guard step.action == .tap else { return }
                if let ready, find(ready, in: app, hittable: false) != nil {
                    let message = "ready \"\(ready)\" already shows before the tap on \"\(step.target)\", pick another text"
                    throw StepFailure(message: message)
                }
                element.tap()
                return
            }
            switch step.action {
            // A drag that starts on the keyboard moves nothing; one above it scrolls and closes it.
            case .scroll where app.keyboards.firstMatch.exists: drag(in: app, from: 0.55, to: 0.25)
            case .scroll: drag(in: app, from: 0.8, to: 0.4)
            case .scrollUp: drag(in: app, from: 0.4, to: 0.8)
            case .tap, .wait: RunLoop.current.run(until: Date().addingTimeInterval(0.1))
            }
        }
        throw StepFailure(message: "\(step.action.rawValue) \"\(step.target)\" timed out")
    }

    /// Drags between two heights of the screen. `swipeUp` starts mid-screen, above a sheet at half height.
    @MainActor
    private func drag(in app: XCUIApplication, from startY: CGFloat, to endY: CGFloat) {
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: startY))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: endY))
        start.press(forDuration: 0.05, thenDragTo: end, withVelocity: .slow, thenHoldForDuration: 0)
    }

    /// An element whose label or identifier is `target`, else one whose label starts with it:
    /// a row reads its title, subtitle and status as one label.
    @MainActor
    private func find(_ target: String, in app: XCUIApplication, hittable: Bool) -> XCUIElement? {
        for format in ["label == %@ OR identifier == %@", "label BEGINSWITH %@ OR placeholderValue == %@"] {
            let matches = app.descendants(matching: .any).matching(NSPredicate(format: format, target, target))
            guard matches.firstMatch.exists else { continue }
            guard hittable, !matches.firstMatch.isHittable else { return matches.firstMatch }
            // The screen underneath can hold the same text.
            if let element = matches.allElementsBoundByIndex.first(where: \.isHittable) { return element }
        }
        return nil
    }

    /// Waits for two equal screenshots in a row, so a transition or a loading state is over. A
    /// screen that keeps moving, such as one with a running session, is taken as it is.
    @MainActor
    private func settledScreenshot() -> Data {
        var last = pngData()
        for _ in 0 ..< 12 {
            RunLoop.current.run(until: Date().addingTimeInterval(0.25))
            let next = pngData()
            if next == last { return next }
            last = next
        }
        return last
    }

    @MainActor
    private func pngData() -> Data {
        XCUIScreen.main.screenshot().pngRepresentation
    }
}
