@testable import DesignSystemKit
import SwiftUI
import Testing

/// An action of Swipe Actions that is a button of its own.
@MainActor
struct SwipeActionButtonTests {
    private static let look = DSSwipeActionsLook.own("opencode.reveal")

    private func button(_ label: String = "Remove", _ settings: [String: String] = [:], look: DSSwipeActionsLook? = nil, width: CGFloat = 104) throws -> CGImage {
        let theme = try DSTheme(style: #require(DSLibrary.shared.style("opencode"))).overriding("swipeActions", settings)
        return try picture(DSSwipeActionButton(DSSwipeAction(label: label, tone: .danger) {}, look: look).frame(width: width, height: 60), theme: theme)
    }

    @Test(arguments: [("shape", "card"), ("weight", "semibold"), ("text", "title"), ("fill", "tonal")])
    func aSettingChangesTheDrawing(key: String, word: String) throws {
        #expect(try differ(button(), button("Remove", [key: word])))
    }

    /// The button leaves 8 beside it and 4 above and below, so its place shows there.
    @Test func aCardHasRoomRoundIt() throws {
        let card = try button(look: Self.look)
        #expect(card.width == 104 && card.height == 60)
        #expect(try differ(card, button()))
    }

    /// Words that are too long never make the button wider than its place.
    @Test func longWordsStayInTheirPlace() throws {
        #expect(try button("Aus den Favoriten entfernen", look: Self.look).width == 104)
        #expect(try button("Aus den Favoriten entfernen", look: Self.look, width: 40).width == 40)
    }

    @Test func aLongLabelShrinksBeforeItIsCut() throws {
        func remove(_ fit: String) throws -> CGImage { try button("Remove from here", ["shape": "card", "labelFit": fit]) }
        #expect(try differ(remove("widen"), remove("shrink")))
    }

    @Test func assistiveTechnologyHearsTheLongerWords() {
        #expect(DSSwipeAction(label: "Remove", accessibilityLabel: "Remove Harbour from favourites") {}.spoken == "Remove Harbour from favourites")
        #expect(DSSwipeAction(label: "Remove") {}.spoken == "Remove")
    }

    /// As wide as its word with 12 on each side, at least 66, and 8 round it. `labelFit` of the look does not count.
    @Test func itCanSayHowWideItsWordIs() throws {
        let theme = try DSTheme(style: #require(DSLibrary.shared.style("opencode")))
        func width(_ label: String) throws -> Int {
            try picture(DSSwipeActionButton(DSSwipeAction(label: label, tone: .danger) {}, width: .hug, look: .own("opencode.reveal")).frame(height: 60).fixedSize(), theme: theme).width
        }
        #expect(try width("No") == 82)
        #expect(try width("Remove") < width("Olib tashlash"))
        #expect(try width("Olib tashlash") > 100)
    }
}
