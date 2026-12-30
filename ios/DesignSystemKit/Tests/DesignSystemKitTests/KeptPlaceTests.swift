import CoreGraphics
@testable import DesignSystemKit
import Testing

struct KeptPlaceTests {
    private let place = DSKeptPlace(offset: 600, size: CGSize(width: 400, height: 1400))

    @Test func aPageThatIsTooShortStopsAtItsEndAndTheFirstLayoutShowsThePlaceAgain() {
        #expect(place.offset(in: CGSize(width: 1000, height: 900), moved: 380, least: 0, most: 100) == 100)
        #expect(place.offset(in: CGSize(width: 1000, height: 700), moved: nil, least: 0, most: -100) == 0)
        #expect(place.offset(in: place.size, moved: 590, least: 0, most: 600) == 600)
    }

    @Test func anotherLayoutShowsWhatWasAtTheTopOrIsAsFarAlong() {
        #expect(place.offset(in: CGSize(width: 500, height: 1200), moved: 480, least: 0, most: 900) == 480)
        #expect(place.offset(in: CGSize(width: 500, height: 700), moved: nil, least: 0, most: 900) == 300)
    }
}
