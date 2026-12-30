import CoreGraphics
import Foundation
@testable import PlaygroundCore
import Testing

struct BubbleWindowTests {
    private let phone = BubbleWindow(size: CGSize(width: 402, height: 874), top: 62, bottom: 34)
    private let turned = BubbleWindow(size: CGSize(width: 874, height: 402), bottom: 21, left: 62, right: 62)

    @Test func startsAtTheTrailingEdgeTwoThirdsDown() {
        #expect(phone.center(of: .start) == CGPoint(x: 362, y: 874 * BubblePlace.start.share))
        let mirrored = BubbleWindow(size: phone.size, top: 62, bottom: 34, isRightToLeft: true)
        #expect(mirrored.center(of: .start).x == 40)
    }

    @Test(arguments: [(CGPoint(x: 150, y: 300), 40, 300), (CGPoint(x: 260, y: 300), 362, 300), (CGPoint(x: 201, y: 300), 362, 300),
                      (CGPoint(x: -20, y: -50), 40, 94), (CGPoint(x: 500, y: 2000), 362, 808)] as [(CGPoint, CGFloat, CGFloat)])
    func glidesToTheNearerSideInsideTheSafeArea(dropped: CGPoint, x: CGFloat, y: CGFloat) {
        let center = phone.center(of: phone.place(droppedAt: dropped))
        #expect(abs(center.x - x) < 0.01 && abs(center.y - y) < 0.01)
    }

    @Test func theSideIsThatOfTheInterface() {
        let mirrored = BubbleWindow(size: phone.size, isRightToLeft: true)
        #expect(phone.place(droppedAt: CGPoint(x: 10, y: 300)).side == .leading)
        #expect(mirrored.place(droppedAt: CGPoint(x: 10, y: 300)).side == .trailing)
        #expect(mirrored.center(of: mirrored.place(droppedAt: CGPoint(x: 10, y: 300))).x == 40)
    }

    @Test func keepsItsSideAndShareWhenTheWindowTurns() {
        let place = phone.place(droppedAt: CGPoint(x: 30, y: 437))
        #expect(place == BubblePlace(side: .leading, share: 0.5))
        #expect(turned.center(of: place) == CGPoint(x: 62 + 40, y: 201))
        // Pushed in by the lower window, and back where it was in the first one.
        let low = phone.place(droppedAt: CGPoint(x: 390, y: 800))
        #expect(turned.center(of: low).y == 349)
        #expect(phone.center(of: low).y == 800)
    }

    @Test func standsOnTheKeyboard() {
        let typing = BubbleWindow(size: phone.size, top: 62, bottom: 336)
        #expect(typing.center(of: .start).y == 506)
        #expect(typing.center(of: BubblePlace(side: .trailing, share: 0.3)).y == 874 * 0.3)
    }

    @Test func thePanelOpensWhereThereIsRoom() {
        let start = phone.center(of: .start)
        #expect(phone.panel(at: .start, height: 300) == CGRect(x: 386 - 320, y: start.y - 32 - 300, width: 320, height: 300))
        let high = BubblePlace(side: .leading, share: 0.2)
        #expect(phone.panel(at: high, height: 300) == CGRect(x: 16, y: phone.center(of: high).y + 32, width: 320, height: 300))
        // Neither over nor under it: beside it, as tall as it is.
        let beside = turned.panel(at: .start, height: 300)
        #expect(beside.maxX == turned.center(of: .start).x - 32 && beside.height == 300)
    }

    @Test(arguments: [100, 300, 640, 3000] as [CGFloat], [0, 0.2, 0.5, 2 / 3, 1] as [CGFloat])
    func thePanelNeverLeavesTheSafeAreaOrCoversTheBubble(height: CGFloat, share: CGFloat) {
        let narrow = BubbleWindow(size: CGSize(width: 320, height: 568), top: 20, bottom: 260)
        for window in [phone, turned, narrow, BubbleWindow(size: CGSize(width: 1194, height: 834), top: 24, bottom: 20, isRightToLeft: true)] {
            for side in [BubblePlace.Side.leading, .trailing] {
                let place = BubblePlace(side: side, share: share), panel = window.panel(at: place, height: height), center = window.center(of: place)
                #expect(window.safe.contains(panel), "\(window.size) \(panel)")
                #expect(!panel.insetBy(dx: 0.01, dy: 0.01).intersects(CGRect(x: center.x - 24, y: center.y - 24, width: 48, height: 48)))
                #expect(panel.height > 0 && panel.height <= height)
            }
        }
    }
}

@MainActor
struct BubbleMemoryTests {
    @Test func theBubbleKeepsItsPlaceAcrossScreensAndStarts() throws {
        let name = "bubble-tests-\(UUID().uuidString)", defaults = try #require(UserDefaults(suiteName: name))
        defer { defaults.removePersistentDomain(forName: name) }
        let model = PlaygroundModel(arguments: defaults), place = BubblePlace(side: .leading, share: 0.25)
        #expect(model.bubble == .start)
        model.move(bubble: place)
        model.open(page: .screen("home"))
        model.reset()
        #expect(model.bubble == place)
        #expect(PlaygroundModel(arguments: defaults).bubble == place)
        // A capture neither reads nor writes it.
        defaults.set("x", forKey: "dsCaptureToken")
        #expect(PlaygroundModel(arguments: defaults).bubble == .start)
    }

    @Test func aShareThatIsNoneIsHeld() throws {
        let name = "bubble-tests-\(UUID().uuidString)", defaults = try #require(UserDefaults(suiteName: name))
        defer { defaults.removePersistentDomain(forName: name) }
        defaults.set("nowhere", forKey: "keptBubbleSide")
        defaults.set(7.0, forKey: "keptBubbleShare")
        #expect(PlaygroundModel(arguments: defaults).bubble == BubblePlace(side: .trailing, share: 1))
    }
}
