import Foundation

/// How two drawings of the same thing may differ. The system draws the edges of shapes and letters one colour level up or down from one
/// time to the next, and two in a few pixels where shapes lie on each other, as in a Top Bar with a joined capsule.
public enum PictureRounding {
    /// Any channel of a pixel may be this far off.
    public static let levels = 2
    /// So many pixels may be that far. All others are at most one level off.
    public static let pixels = 16
}

/// Whether two drawings differ by more than rounding. Every comparison of pictures in the tests goes through here.
public func picturesDiffer(_ first: Data, _ second: Data) -> Bool {
    guard first.count == second.count else { return true }
    var place = 0, last = -1, pixels = 0
    for (one, two) in zip(first, second) {
        let distance = abs(Int(one) - Int(two))
        if distance > PictureRounding.levels { return true }
        // Four channels are a pixel, which counts once.
        if distance == PictureRounding.levels, place / 4 != last {
            last = place / 4
            pixels += 1
            if pixels > PictureRounding.pixels { return true }
        }
        place += 1
    }
    return false
}
