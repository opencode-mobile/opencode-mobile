import Foundation
import Testing
@testable import DesignSystemKit

struct CalendarDayTests {
    private func june(_ day: Int) -> DSDay { DSDay(year: 2025, month: 6, day: day) }

    @Test func aMonthOnIsTheLastDayOfAShorterOne() {
        #expect(DSDay(year: 2025, month: 1, day: 31).adding(months: 1) == DSDay(year: 2025, month: 2, day: 28))
        #expect(june(30).adding(days: 1) == DSDay(year: 2025, month: 7, day: 1))
        #expect(DSDay(year: 2024, month: 2, day: 5).lastOfMonth.day == 29)
        #expect(DSDay(june(14).date) == june(14))
    }

    @Test func theWeekStartsWhereTheLocaleSaysSo() {
        #expect(june(1).placeInWeek(Locale(identifier: "en_GB")) == 6)
        #expect(june(1).placeInWeek(Locale(identifier: "en_US")) == 0)
    }

    @Test func tapsMakeARangeAndThenBeginAgain() {
        #expect(DSDayRange.tapping(june(19), value: june(14), end: nil) == (june(14), june(19)))
        #expect(DSDayRange.tapping(june(9), value: june(14), end: nil) == (june(9), nil))
        #expect(DSDayRange.tapping(june(16), value: june(14), end: june(19)) == (june(16), nil))
        #expect([13, 14, 16, 19, 20].map { DSDayRange.part(june($0), value: june(14), end: june(19)) } == [nil, .start, .middle, .end, nil])
        #expect(DSDayRange.part(june(14), value: june(14), end: june(14)) == nil)
    }

    @Test func limitsHoldDaysMonthsAndYears() {
        let limits = DSDayLimits(min: june(10), max: june(26)), none = DSDayLimits(min: nil, max: nil)
        #expect([9, 10, 26, 27].map { limits.allows(june($0)) } == [false, true, true, false])
        #expect(limits.held(june(2)) == june(10))
        #expect(limits.held(june(30)) == june(26))
        #expect(limits.allowsMonth(of: june(1)))
        #expect(!limits.allowsMonth(of: june(1).adding(months: 1)))
        #expect(limits.years(value: june(14), today: nil) == 2025 ... 2025)
        #expect(none.years(value: june(14), today: june(12)) == 1925 ... 2075)
        #expect(none.years(value: DSDay(year: 1900, month: 1, day: 1), today: june(12)) == 1900 ... 2075)
    }
}
