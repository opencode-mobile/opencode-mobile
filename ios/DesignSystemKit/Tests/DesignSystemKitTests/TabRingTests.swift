import Testing
@testable import DesignSystemKit

/// Where Tab goes with a first stop over the screen, such as the bubble of a gallery.
struct TabRingTests {
    /// The sign-in screen: the bubble, two fields that are a group each, and four controls that are one.
    private let signIn = [0, 1, 2, 3, 3, 3, 3]

    /// `count` presses of Tab from the first stop, where the system offers `offers[from]`.
    private func round(_ groups: [Int], count: Int, isForward: Bool = true, offers: [Int: Int] = [:]) -> [Int] {
        var at = 0
        return (0 ..< count).map { _ in
            at = DSTabRing.next(from: at, groups: groups, offered: offers[at], isForward: isForward)
            return at
        }
    }

    @Test func tabReachesEveryStopInOrderAndGoesRound() {
        // As the system does it: from the password to the bubble, and from there back to the password.
        #expect(round(signIn, count: 8, offers: [0: 2, 1: 2, 2: 0, 3: 1]) == [1, 2, 3, 0, 1, 2, 3, 0])
        #expect(round(signIn, count: 5, isForward: false, offers: [0: 2, 3: 0]) == [3, 2, 1, 0, 3])
    }

    @Test func theSystemChoosesTheControlInAGroup() {
        #expect(DSTabRing.next(from: 2, groups: signIn, offered: 5, isForward: true) == 5)
        #expect(DSTabRing.next(from: 5, groups: signIn, offered: 1, isForward: true) == 0)
    }

    /// A field between the controls of the page, which are one stop where the first of them is.
    @Test func aGroupIsOneStopAlsoWithAnotherInItsMiddle() {
        #expect(round([0, 1, 2, 1, 3, 1], count: 4) == [1, 2, 4, 0])
        #expect(round([0], count: 2) == [0, 0])
    }
}
