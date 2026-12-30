import CoreGraphics

/// Where the bubble with the playground's controls lies over a sample screen, for a window of any size.
public struct BubblePlace: Equatable, Sendable {
    public enum Side: String, Sendable {
        case leading, trailing

        public var other: Side { self == .leading ? .trailing : .leading }
    }

    public var side: Side
    /// How far down the window its centre is, as a part of the window's height.
    public var share: CGFloat

    public init(side: Side, share: CGFloat) {
        self.side = side
        self.share = share
    }

    public static let start = BubblePlace(side: .trailing, share: 2 / 3)
}

/// The window the bubble lies in, and what of it the system or the keyboard keeps. Everything is counted from the left.
public struct BubbleWindow: Equatable, Sendable {
    public static let side: CGFloat = 48
    /// From the bubble to the side of the safe area, and to its top and bottom.
    static let margin: CGFloat = 16, gap: CGFloat = 8
    static let panelWidth: CGFloat = 320

    public let size: CGSize
    /// What is left for the bubble and its panel.
    let safe: CGRect
    let isRightToLeft: Bool

    /// `bottom` has the keyboard in it.
    public init(size: CGSize, top: CGFloat = 0, bottom: CGFloat = 0, left: CGFloat = 0, right: CGFloat = 0, isRightToLeft: Bool = false) {
        self.size = size
        safe = CGRect(x: left, y: top, width: max(0, size.width - left - right), height: max(0, size.height - top - bottom))
        self.isRightToLeft = isRightToLeft
    }

    /// No bar of the system is as tall as its keyboard.
    public var hasKeyboard: Bool { size.height - safe.maxY > 120 }

    private func isAtRight(_ side: BubblePlace.Side) -> Bool { (side == .trailing) != isRightToLeft }

    /// The centre of the bubble. What is too near to the top or the bottom is moved in.
    public func center(of place: BubblePlace) -> CGPoint {
        let out = Self.margin + Self.side / 2
        return CGPoint(x: isAtRight(place.side) ? safe.maxX - out : safe.minX + out, y: held(place.share * size.height))
    }

    private func held(_ y: CGFloat) -> CGFloat {
        let out = Self.gap + Self.side / 2
        return max(safe.minY + out, min(y, safe.maxY - out))
    }

    /// Where the bubble stays that is let go with its centre here.
    public func place(droppedAt center: CGPoint) -> BubblePlace {
        let isLeft = center.x < safe.midX, isMiddle = center.x == safe.midX
        let share = size.height > 0 ? held(center.y) / size.height : BubblePlace.start.share
        return BubblePlace(side: isMiddle || isLeft == isRightToLeft ? .trailing : .leading, share: share)
    }

    // MARK: The panel

    public var panelWidth: CGFloat { max(0, min(Self.panelWidth, safe.width - 2 * Self.margin)) }

    /// Where the panel opens that would be `height` tall: over the bubble, under it, beside it, or where there is most room, and there
    /// it is less tall and scrolls.
    public func panel(at place: BubblePlace, height: CGFloat) -> CGRect {
        let center = center(of: place), half = Self.side / 2, width = panelWidth, atRight = isAtRight(place.side)
        let x = atRight ? center.x + half - width : center.x - half
        let above = max(0, center.y - half - Self.gap - (safe.minY + Self.gap)), below = max(0, safe.maxY - Self.gap - (center.y + half + Self.gap))
        func over(_ height: CGFloat) -> CGRect { CGRect(x: x, y: center.y - half - Self.gap - height, width: width, height: height) }
        func under(_ height: CGFloat) -> CGRect { CGRect(x: x, y: center.y + half + Self.gap, width: width, height: height) }
        if height <= above { return over(height) }
        if height <= below { return under(height) }
        let beside = atRight ? center.x - half - Self.gap - width : center.x + half + Self.gap
        if beside >= safe.minX + Self.margin, beside + width <= safe.maxX - Self.margin {
            let top = safe.minY + Self.gap, room = max(0, safe.height - 2 * Self.gap), height = min(height, room)
            return CGRect(x: beside, y: max(top, min(center.y - height / 2, top + room - height)), width: width, height: height)
        }
        return above >= below ? over(above) : under(below)
    }
}
