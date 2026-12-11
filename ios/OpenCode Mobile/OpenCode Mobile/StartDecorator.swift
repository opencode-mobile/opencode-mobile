import SwiftUI

enum StartDecorator {
    case none
    case letter(Character, LetterAccent, statusDot: OpenCodeListItemStatusTone? = nil, worktree: Bool = false)
    /// Smaller round letter badge for compact rows. The status dot sits on its top-right edge;
    /// `pulsing` fades it slowly while work is in progress.
    case compactLetter(Character, LetterAccent, statusDot: OpenCodeListItemStatusTone? = nil, pulsing: Bool = false)
    case icon(OpenCodeIcon, accessibilityLabel: OpenCodeText? = nil)
    /// An icon in a soft circle. `tone` colours the icon and its circle, such as a success check;
    /// nil keeps the neutral text colour.
    case iconCircle(OpenCodeIcon, accessibilityLabel: OpenCodeText? = nil, tone: OpenCodeListItemStatusTone? = nil)
}
