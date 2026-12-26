import CoreGraphics

/// Keeps a page at the same specimen when another style makes everything on it higher or lower.
public enum ScrollKeeper {
    /// `old` and `new` are the tops of the same parts of the page before and after, by name.
    public static func offset(_ offset: CGFloat, from old: [String: CGFloat], to new: [String: CGFloat]) -> CGFloat {
        // Parts side by side share a top. The one that comes first in both layouts stands for its row.
        let rows = Dictionary(grouping: old.keys.filter { new[$0] != nil }) { old[$0]! }
            .map { top, names in (old: top, new: names.map { new[$0]! }.min()!) }
            .sorted { $0.old < $1.old }
        guard offset > 0, let place = rows.lastIndex(where: { $0.old <= offset }) else { return offset }
        let past = offset - rows[place].old
        guard place + 1 < rows.count else { return rows[place].new + past }
        // As far through the row as before.
        let share = past / (rows[place + 1].old - rows[place].old)
        return rows[place].new + share * max(0, rows[place + 1].new - rows[place].new)
    }
}
