import CoreGraphics
import XCTest
@testable import OpenCode_Mobile

final class OpenCodeBottomSheetHeightTests: XCTestCase {
    // iPhone 17 portrait: 874pt window, 62pt top safe area, 336pt keyboard.
    private let containerHeight: CGFloat = 874
    private let topSafeArea: CGFloat = 62
    private let keyboard: CGFloat = 336

    func testAvailableHeightSubtractsBottomInsetAndKeyboard() {
        XCTAssertEqual(
            OpenCodeBottomSheetLayoutMath.availableHeight(containerHeight: containerHeight, keyboardOverlap: 0),
            866
        )
        XCTAssertEqual(
            OpenCodeBottomSheetLayoutMath.availableHeight(containerHeight: containerHeight, keyboardOverlap: keyboard),
            530
        )
        XCTAssertEqual(
            OpenCodeBottomSheetLayoutMath.availableHeight(containerHeight: 100, keyboardOverlap: 200),
            0
        )
    }

    func testKeepKeepsTheLayoutHeightThatFitsAboveTheKeyboard() {
        let available = OpenCodeBottomSheetLayoutMath.availableHeight(
            containerHeight: containerHeight,
            keyboardOverlap: keyboard
        )
        // The half stop of the space the keyboard leaves (265).
        let height = OpenCodeBottomSheetLayoutMath.cardHeight(
            layoutHeight: 265,
            availableHeight: available,
            topSafeArea: topSafeArea,
            keyboardOverlap: keyboard,
            keyboard: .keep
        )
        XCTAssertEqual(height, 265)
    }

    func testKeepStopsComeFromTheSpaceAboveTheKeyboard() {
        // As before detents, a keyboard-up half sheet is half of what the keyboard leaves.
        let stops = OpenCodeBottomSheetLayoutMath.stops(
            height: .half,
            mode: .scrollable,
            fittedHeight: 0,
            availableHeight: 530,
            topSafeArea: topSafeArea
        )
        XCTAssertEqual(stops, OpenCodeBottomSheetStops(low: 265, high: 460))
    }

    func testKeepCapsTheCardAtTheRoomAboveTheKeyboard() {
        // Full (796) with the keyboard up: 530 above it - 62 safe area - 8 gap.
        let height = OpenCodeBottomSheetLayoutMath.cardHeight(
            layoutHeight: 796,
            availableHeight: 530,
            topSafeArea: topSafeArea,
            keyboardOverlap: keyboard,
            keyboard: .keep
        )
        XCTAssertEqual(height, 460)
        XCTAssertEqual(OpenCodeBottomSheetLayoutMath.keyboardRoom(availableHeight: 530, topSafeArea: topSafeArea), 460)
    }

    func testWithoutTheKeyboardTheCardIsItsLayoutHeightUpToTheAvailableSpace() {
        for policy in [OpenCodeBottomSheetKeyboard.dismiss, .keep, .expand] {
            XCTAssertEqual(
                OpenCodeBottomSheetLayoutMath.cardHeight(
                    layoutHeight: 600,
                    availableHeight: 866,
                    topSafeArea: topSafeArea,
                    keyboardOverlap: 0,
                    keyboard: policy
                ),
                600
            )
            XCTAssertEqual(
                OpenCodeBottomSheetLayoutMath.cardHeight(
                    layoutHeight: 900,
                    availableHeight: 866,
                    topSafeArea: topSafeArea,
                    keyboardOverlap: 0,
                    keyboard: policy
                ),
                866
            )
        }
    }

    func testKeepHeightLeavesContentSizedCardContentSized() {
        XCTAssertNil(
            OpenCodeBottomSheetLayoutMath.cardHeight(
                layoutHeight: nil,
                availableHeight: 530,
                topSafeArea: topSafeArea,
                keyboardOverlap: keyboard,
                keyboard: .keep
            )
        )
    }

    func testExpandFillsSpaceBetweenTopSafeAreaAndKeyboard() {
        let available = OpenCodeBottomSheetLayoutMath.availableHeight(
            containerHeight: containerHeight,
            keyboardOverlap: keyboard
        )
        let height = OpenCodeBottomSheetLayoutMath.cardHeight(
            layoutHeight: available * 0.5,
            availableHeight: available,
            topSafeArea: topSafeArea,
            keyboardOverlap: keyboard,
            keyboard: .expand
        )
        // 874 - 8 bottom inset - 336 keyboard - 62 safe area - 8 top gap.
        XCTAssertEqual(height, 460)
        XCTAssertEqual(OpenCodeBottomSheetLayoutMath.expandedTopGap, 8)
    }

    func testExpandReturnsToRestingHeightWhenKeyboardHides() {
        let available = OpenCodeBottomSheetLayoutMath.availableHeight(
            containerHeight: containerHeight,
            keyboardOverlap: 0
        )
        let height = OpenCodeBottomSheetLayoutMath.cardHeight(
            layoutHeight: available * 0.5,
            availableHeight: available,
            topSafeArea: topSafeArea,
            keyboardOverlap: 0,
            keyboard: .expand
        )
        XCTAssertEqual(height, 433)
    }

    func testExpandWithoutKeyboardKeepsContentSizedCard() {
        XCTAssertNil(
            OpenCodeBottomSheetLayoutMath.cardHeight(
                layoutHeight: nil,
                availableHeight: 866,
                topSafeArea: topSafeArea,
                keyboardOverlap: 0,
                keyboard: .expand
            )
        )
    }

    func testExpandGivesContentSizedCardAFixedHeightWithKeyboard() {
        let height = OpenCodeBottomSheetLayoutMath.cardHeight(
            layoutHeight: nil,
            availableHeight: 530,
            topSafeArea: topSafeArea,
            keyboardOverlap: keyboard,
            keyboard: .expand
        )
        XCTAssertEqual(height, 460)
    }

    func testExpandShrinksATallerCardToTheRoom() {
        // Landscape-like: little room, layout height already larger than the room (150 - 40 - 8).
        let height = OpenCodeBottomSheetLayoutMath.cardHeight(
            layoutHeight: 120,
            availableHeight: 150,
            topSafeArea: 40,
            keyboardOverlap: 200,
            keyboard: .expand
        )
        XCTAssertEqual(height, 102)
    }

    func testExpandFillsTheRoomFromFullToo() {
        let height = OpenCodeBottomSheetLayoutMath.cardHeight(
            layoutHeight: 796,
            availableHeight: 530,
            topSafeArea: topSafeArea,
            keyboardOverlap: keyboard,
            keyboard: .expand
        )
        XCTAssertEqual(height, 460)
    }

    func testExpandedHeightIsNeverNegative() {
        let height = OpenCodeBottomSheetLayoutMath.cardHeight(
            layoutHeight: nil,
            availableHeight: 20,
            topSafeArea: 62,
            keyboardOverlap: keyboard,
            keyboard: .expand
        )
        XCTAssertEqual(height, 0)
    }

    func testKeyboardExpandedOnlyForExpandWithVisibleKeyboard() {
        XCTAssertTrue(OpenCodeBottomSheetLayoutMath.isKeyboardExpanded(keyboard: .expand, keyboardOverlap: keyboard))
        XCTAssertFalse(OpenCodeBottomSheetLayoutMath.isKeyboardExpanded(keyboard: .expand, keyboardOverlap: 0))
        XCTAssertFalse(OpenCodeBottomSheetLayoutMath.isKeyboardExpanded(keyboard: .keep, keyboardOverlap: keyboard))
        XCTAssertFalse(OpenCodeBottomSheetLayoutMath.isKeyboardExpanded(keyboard: .dismiss, keyboardOverlap: keyboard))
    }

    func testOnlyDismissSheetsIgnoreTheKeyboard() {
        XCTAssertFalse(OpenCodeBottomSheetLayoutMath.tracksKeyboard(.dismiss))
        XCTAssertTrue(OpenCodeBottomSheetLayoutMath.tracksKeyboard(.keep))
        XCTAssertTrue(OpenCodeBottomSheetLayoutMath.tracksKeyboard(.expand))
    }

    func testDismissKeyboardNeverGrowsTheCard() {
        let height = OpenCodeBottomSheetLayoutMath.cardHeight(
            layoutHeight: 433,
            availableHeight: 866,
            topSafeArea: topSafeArea,
            keyboardOverlap: keyboard,
            keyboard: .dismiss
        )
        XCTAssertEqual(height, 433)
    }

    func testScrollableHeightIsHalfOfAvailable() {
        XCTAssertEqual(OpenCodeBottomSheetLayoutMath.scrollableHeight(availableHeight: 866), 433)
        XCTAssertEqual(OpenCodeBottomSheetLayoutMath.scrollableDetentFraction, 0.5)
    }

    // MARK: Bottom clearance

    // iPhone 17: 34pt home indicator minus the card's 8pt bottom inset.
    private let safeAreaBottom: CGFloat = 26

    private func clearance(
        _ height: OpenCodeBottomSheetHeight,
        _ policy: OpenCodeBottomSheetKeyboard,
        keyboardOverlap: CGFloat = 0,
        safeAreaBottom: CGFloat? = nil
    ) -> CGFloat {
        OpenCodeBottomSheetLayoutMath.bottomClearance(
            height: height,
            keyboard: policy,
            keyboardOverlap: keyboardOverlap,
            safeAreaBottom: safeAreaBottom ?? self.safeAreaBottom
        )
    }

    func testFitContentSheetsUseTheCompactClearance() {
        XCTAssertEqual(clearance(.fitContent, .dismiss), 20)
        XCTAssertEqual(clearance(.fitContent, .keep), 20)
        XCTAssertEqual(clearance(.fitContent, .expand), 20)
        XCTAssertEqual(clearance(.fitContent, .keep, keyboardOverlap: keyboard), 20)
        XCTAssertEqual(clearance(.fitContent, .expand, keyboardOverlap: keyboard), 20)
    }

    func testHalfSheetThatDismissesTheKeyboardUsesTheCompactClearance() {
        XCTAssertEqual(clearance(.half, .dismiss), 20)
        XCTAssertEqual(clearance(.half, .dismiss, keyboardOverlap: keyboard), 20)
    }

    func testHalfSheetThatKeepsTheKeyboardClearsTheHomeIndicator() {
        XCTAssertEqual(clearance(.half, .keep), 26)
        XCTAssertEqual(clearance(.half, .keep, keyboardOverlap: keyboard), 26)
        XCTAssertEqual(clearance(.half, .expand), 26)
    }

    func testExpandedHalfSheetOnTheKeyboardUsesTheCompactClearance() {
        XCTAssertEqual(clearance(.half, .expand, keyboardOverlap: keyboard), 20)
    }

    func testHomeIndicatorClearanceNeverDropsBelowCompact() {
        XCTAssertEqual(clearance(.half, .keep, safeAreaBottom: 0), 20)
        XCTAssertEqual(OpenCodeBottomSheetLayoutMath.compactBottomClearance, 20)
    }

    // MARK: Fit content

    func testFitContentHeightCountsEveryPartIncludingThePinnedBottom() {
        let height = OpenCodeBottomSheetLayoutMath.fitContentHeight(
            headerHeight: 60,
            pinnedTopHeight: 40,
            contentHeight: 192,
            pinnedBottomHeight: 56,
            bottomClearance: 20
        )
        XCTAssertEqual(height, 368)
    }

    func testFitContentStaysCompactUpToTheLimit() {
        XCTAssertEqual(OpenCodeBottomSheetLayoutMath.compactMaxHeight, 420)
        XCTAssertTrue(OpenCodeBottomSheetLayoutMath.fitsCompact(fitContentHeight: 420))
        XCTAssertFalse(OpenCodeBottomSheetLayoutMath.fitsCompact(fitContentHeight: 420.5))
    }

    func testFitAllContentWrapsUpToTheExpandedLimit() {
        // iPhone 17: 866pt available, 62pt top safe area, 8pt top gap.
        let limit = OpenCodeBottomSheetLayoutMath.compactLimit(height: .fitAllContent, availableHeight: 866, topSafeArea: 62)
        XCTAssertEqual(limit, 796)
        XCTAssertEqual(limit, OpenCodeBottomSheetLayoutMath.fitAllMaxHeight(availableHeight: 866, topSafeArea: 62))
        XCTAssertEqual(OpenCodeBottomSheetLayoutMath.compactLimit(height: .fitContent, availableHeight: 866, topSafeArea: 62), 420)
        XCTAssertEqual(OpenCodeBottomSheetLayoutMath.compactLimit(height: .half, availableHeight: 866, topSafeArea: 62), 420)
    }

    func testFitAllContentScrollsAtItsLimitInsteadOfTheHalfDetent() {
        XCTAssertEqual(
            OpenCodeBottomSheetLayoutMath.restingScrollableHeight(height: .fitAllContent, availableHeight: 866, topSafeArea: 62),
            796
        )
        XCTAssertEqual(
            OpenCodeBottomSheetLayoutMath.restingScrollableHeight(height: .fitContent, availableHeight: 866, topSafeArea: 62),
            433
        )
        XCTAssertEqual(OpenCodeBottomSheetLayoutMath.fitAllMaxHeight(availableHeight: 40, topSafeArea: 62), 0)
    }

    func testPinnedBottomCanPushFitContentToTheScrollableDetent() {
        let withoutFooter = OpenCodeBottomSheetLayoutMath.fitContentHeight(
            headerHeight: 60,
            pinnedTopHeight: 0,
            contentHeight: 300,
            pinnedBottomHeight: 0,
            bottomClearance: 20
        )
        let withFooter = OpenCodeBottomSheetLayoutMath.fitContentHeight(
            headerHeight: 60,
            pinnedTopHeight: 0,
            contentHeight: 300,
            pinnedBottomHeight: 56,
            bottomClearance: 20
        )
        XCTAssertTrue(OpenCodeBottomSheetLayoutMath.fitsCompact(fitContentHeight: withoutFooter))
        XCTAssertFalse(OpenCodeBottomSheetLayoutMath.fitsCompact(fitContentHeight: withFooter))
    }

    // MARK: Scroll area

    func testScrollAreaGetsTheCardMinusPinnedPartsAndClearance() {
        // Half detent (433) - header 60 - pinned top 100 - footer 56 (8 gap + 48 button) - clearance 26.
        let height = OpenCodeBottomSheetLayoutMath.scrollAreaHeight(
            cardHeight: 433,
            headerHeight: 60,
            pinnedTopHeight: 100,
            pinnedBottomHeight: 56,
            bottomClearance: 26
        )
        XCTAssertEqual(height, 191)
    }

    func testScrollAreaWithoutPinnedBottomMatchesTheOldLayout() {
        let height = OpenCodeBottomSheetLayoutMath.scrollAreaHeight(
            cardHeight: 433,
            headerHeight: 60,
            pinnedTopHeight: 0,
            pinnedBottomHeight: 0,
            bottomClearance: 26
        )
        XCTAssertEqual(height, 347)
    }

    func testExpandedScrollAreaGrowsWhileTheFooterKeepsItsHeight() {
        let available = OpenCodeBottomSheetLayoutMath.availableHeight(
            containerHeight: containerHeight,
            keyboardOverlap: keyboard
        )
        let card = OpenCodeBottomSheetLayoutMath.cardHeight(
            layoutHeight: OpenCodeBottomSheetLayoutMath.scrollableHeight(availableHeight: available),
            availableHeight: available,
            topSafeArea: topSafeArea,
            keyboardOverlap: keyboard,
            keyboard: .expand
        ) ?? 0
        let bottomClearance = clearance(.half, .expand, keyboardOverlap: keyboard)
        let height = OpenCodeBottomSheetLayoutMath.scrollAreaHeight(
            cardHeight: card,
            headerHeight: 60,
            pinnedTopHeight: 100,
            pinnedBottomHeight: 56,
            bottomClearance: bottomClearance
        )
        // 460 expanded card - 60 - 100 - 56 - 20.
        XCTAssertEqual(height, 224)
    }

    func testScrollAreaKeepsAMinimumWhenPinnedPartsFillTheCard() {
        let height = OpenCodeBottomSheetLayoutMath.scrollAreaHeight(
            cardHeight: 200,
            headerHeight: 60,
            pinnedTopHeight: 100,
            pinnedBottomHeight: 56,
            bottomClearance: 26
        )
        XCTAssertEqual(height, OpenCodeBottomSheetLayoutMath.minScrollAreaHeight)
        XCTAssertEqual(OpenCodeBottomSheetLayoutMath.minScrollAreaHeight, 48)
    }

    func testPinnedBottomAddsItsGapOnlyWhenItRendersSomething() {
        XCTAssertEqual(OpenCodeBottomSheetLayoutMath.pinnedBottomTopSpacing, 8)
        XCTAssertEqual(OpenCodeBottomSheetLayoutMath.pinnedBottomHeight(contentHeight: 48), 56)
        XCTAssertEqual(OpenCodeBottomSheetLayoutMath.pinnedBottomHeight(contentHeight: 0), 0)
    }

    // MARK: Shared rules with Android

    func testCompactBodyHeightFollowsTheBodyBothWays() {
        XCTAssertEqual(
            OpenCodeBottomSheetLayoutMath.nextContentHeight(current: 300, measured: CGSize(width: 370, height: 120), availableHeight: 800, lockedScrollable: false),
            120
        )
        XCTAssertEqual(
            OpenCodeBottomSheetLayoutMath.nextContentHeight(current: 120, measured: CGSize(width: 370, height: 300), availableHeight: 800, lockedScrollable: false),
            300
        )
        XCTAssertNil(OpenCodeBottomSheetLayoutMath.nextContentHeight(current: 120, measured: CGSize(width: 370, height: 120), availableHeight: 800, lockedScrollable: false))
        XCTAssertNil(OpenCodeBottomSheetLayoutMath.nextContentHeight(current: 120, measured: CGSize(width: 370, height: 0), availableHeight: 800, lockedScrollable: false))
    }

    func testMeasureAtNoWidthIsIgnored() {
        // The first pass lays out at zero size: text wraps at no width and reads far too tall.
        XCTAssertNil(
            OpenCodeBottomSheetLayoutMath.nextContentHeight(current: 0, measured: CGSize(width: 0, height: 775), availableHeight: 800, lockedScrollable: false)
        )
        XCTAssertEqual(
            OpenCodeBottomSheetLayoutMath.nextContentHeight(current: 0, measured: CGSize(width: 370, height: 160), availableHeight: 800, lockedScrollable: false),
            160
        )
    }

    func testMeasureAtASliverOfWidthIsIgnored() {
        // A settling pass at 92 pt read a 230 pt body as 463 pt and locked the sheet at full height.
        XCTAssertNil(
            OpenCodeBottomSheetLayoutMath.nextContentHeight(current: 0, measured: CGSize(width: 92, height: 463), availableHeight: 800, lockedScrollable: false)
        )
        XCTAssertEqual(
            OpenCodeBottomSheetLayoutMath.nextContentHeight(current: 0, measured: CGSize(width: 386, height: 230), availableHeight: 800, lockedScrollable: false),
            230
        )
    }

    /// "Show all" attachments in Bulgarian: the long header gave the first pass a plausible width.
    func testMeasureBeforeTheContainerHasAHeightIsIgnored() {
        let early = CGSize(width: 279, height: 730)
        XCTAssertNil(
            OpenCodeBottomSheetLayoutMath.nextContentHeight(current: 0, measured: early, availableHeight: 0, lockedScrollable: false)
        )
        XCTAssertEqual(
            OpenCodeBottomSheetLayoutMath.nextContentHeight(current: 0, measured: CGSize(width: 386, height: 266), availableHeight: 866, lockedScrollable: false),
            266
        )
    }

    func testLockedScrollableSheetStopsMeasuring() {
        XCTAssertNil(OpenCodeBottomSheetLayoutMath.nextContentHeight(current: 900, measured: CGSize(width: 370, height: 120), availableHeight: 800, lockedScrollable: true))
    }

    func testHiddenOffsetSlidesTheCardJustBelowTheEdge() {
        XCTAssertEqual(
            OpenCodeBottomSheetLayoutMath.hiddenOffset(cardHeight: 300, containerHeight: containerHeight, bottomSpace: 8),
            308
        )
        // Before the card measures, half the container keeps it off screen.
        XCTAssertEqual(
            OpenCodeBottomSheetLayoutMath.hiddenOffset(cardHeight: 0, containerHeight: containerHeight, bottomSpace: 8),
            445
        )
    }

    // MARK: Display corner radius

    func testDisplayCornerRadiusIsNilWhenThePrivateKeyIsMissing() {
        XCTAssertNil(BottomSheetDisplayCornerRadius.read(from: NSObject()))
    }

    func testCardBottomRadiusIsConcentricAndNeverBelowTheMinimum() {
        XCTAssertEqual(BottomSheetDisplayCornerRadius.cardBottomRadius(displayRadius: 55), 47)
        XCTAssertEqual(BottomSheetDisplayCornerRadius.cardBottomRadius(displayRadius: 0), 16)
    }

    func testDisplayCornerRadiusFallsBackWithoutAScreen() {
        XCTAssertEqual(BottomSheetDisplayCornerRadius.value(for: nil), 55)
    }
}
