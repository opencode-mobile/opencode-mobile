import XCTest
@testable import OpenCode_Mobile

@MainActor
final class OpenCodeBottomSheetHeaderActionTests: XCTestCase {
    private func action(enabled: Bool = true, active: Bool = false) -> OpenCodeBottomSheetHeaderAction {
        OpenCodeBottomSheetHeaderAction(
            text: .verbatim("Edit"),
            enabled: enabled,
            active: active,
            accessibilityIdentifier: "edit",
            action: {}
        )
    }

    func testEnabledAndNotActiveIsANormalSegment() {
        XCTAssertEqual(action().buttonGroupItem?.state, .normal)
    }

    func testActiveMarksTheToggledModeAsOn() {
        XCTAssertEqual(action(active: true).buttonGroupItem?.state, .active)
    }

    func testDisabledWinsOverActive() {
        XCTAssertEqual(action(enabled: false).buttonGroupItem?.state, .disabled)
        XCTAssertEqual(action(enabled: false, active: true).buttonGroupItem?.state, .disabled)
    }

    func testSegmentKeepsTheAccessibilityIdentifier() {
        XCTAssertEqual(action().buttonGroupItem?.accessibilityIdentifier, "edit")
    }

    func testIconActionStaysOutOfTheGroup() {
        let back = OpenCodeBottomSheetHeaderAction(icon: .arrowBack, accessibilityLabel: .verbatim("Back"), action: {})
        XCTAssertNil(back.buttonGroupItem)
    }
}
