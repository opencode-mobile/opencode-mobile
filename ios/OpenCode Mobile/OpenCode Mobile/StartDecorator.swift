import SwiftUI

enum StartDecorator {
    case none
    /// Round badge with a letter or emoji glyph. `editable` adds the pencil mark that says
    /// tapping the badge (or row, in an edit mode) changes the icon.
    case letter(
        BadgeGlyph,
        LetterAccent,
        statusDot: OpenCodeListItemStatusTone? = nil,
        worktree: Bool = false,
        editable: Bool = false
    )
    /// Smaller round letter badge for compact rows. The status dot sits on its top-right edge;
    /// `pulsing` fades it slowly while work is in progress.
    case compactLetter(BadgeGlyph, LetterAccent, statusDot: OpenCodeListItemStatusTone? = nil, pulsing: Bool = false)
    case icon(OpenCodeIcon, accessibilityLabel: OpenCodeText? = nil)
    /// An icon in a soft circle. `tone` colours the icon and its circle, such as a success check;
    /// nil keeps the neutral text colour.
    case iconCircle(OpenCodeIcon, accessibilityLabel: OpenCodeText? = nil, tone: OpenCodeListItemStatusTone? = nil)
}
