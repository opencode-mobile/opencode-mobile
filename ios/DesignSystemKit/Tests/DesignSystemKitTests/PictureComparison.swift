import Foundation

/// Whether two drawings differ by more than rounding: the system draws the edges of shapes and letters one
/// colour level up or down from one time to the next.
func picturesDiffer(_ first: Data, _ second: Data) -> Bool {
    first.count != second.count || zip(first, second).contains { abs(Int($0) - Int($1)) > 1 }
}
