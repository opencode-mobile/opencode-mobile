import SwiftUI

/// The fill words of the spec ("Words that mean the same everywhere").
public enum DSFill: String, Sendable, CaseIterable {
    case solid, tonal, outline, surface, raised, ghost, underline, sunken, inverse
    /// The accent's soft colours, whatever the tone.
    case soft
    /// `bgSubtle`, a quiet disc on the page.
    case subtle
    /// The page's own colour.
    case bg
    /// `surfaceQuiet`, a block that lies as flat as its page and is known by its line.
    case quiet
    /// For an Avatar: one that stands back, and one that offers something.
    case muted, link
}

/// The colour a fill is made from.
public enum DSTone: String, Sendable, CaseIterable {
    case neutral, primary, accent, success, warning, danger, info
    /// What is chosen, where the app does not use its accent there. Other fills than `solid` are the accent's.
    case selection
}

extension DSTone {
    /// The role of words in this tone.
    var textRole: DSColorRole {
        switch self {
        case .neutral: .text
        case .accent, .selection: .accentText
        case .primary: .primary
        case .success: .success
        case .warning: .warning
        case .danger: .dangerText
        case .info: .info
        }
    }

    /// The role of what is painted in this tone: a line, a dot, a bar.
    var paintRole: DSColorRole { self == .danger ? .danger : textRole }
}

/// A fill turned into colours.
public struct DSFillStyle: Sendable {
    public var background: Color?
    public var content: Color
    public var border: Color?
    public var borderWidth: CGFloat
    public var isUnderlined = false
}

public extension DSTheme {
    /// `stroke` is the component's stroke setting; the fill decides whether and in which colour it is drawn.
    func fill(_ fill: DSFill, tone: DSTone = .neutral, stroke width: CGFloat = 0) -> DSFillStyle {
        func bordered(_ background: Color, _ content: Color) -> DSFillStyle {
            DSFillStyle(background: background, content: content, border: width > 0 && !isWash(background) ? colors.border : nil, borderWidth: width)
        }
        switch fill {
        case .solid:
            let border = state.solidBorder == .fill ? solid(tone) : colors.borderStrong
            return DSFillStyle(background: solid(tone), content: onSolid(tone), border: width > 0 ? border : nil, borderWidth: width)
        case .tonal: return bordered(soft(tone), onSoft(tone))
        case .soft: return bordered(colors.accentSoft, colors.onAccentSoft)
        // On glass every neutral fill is the same wash.
        case .subtle: return bordered(isOnGlass ? colors.surfaceSunken : colors.bgSubtle, colors.text)
        case .bg: return bordered(isOnGlass ? colors.surfaceSunken : colors.bg, colors.text)
        case .muted: return bordered(colors.borderStrong, colors.text)
        case .link: return bordered(marks.link, marks.bg)
        case .quiet: return bordered(colors[.surfaceQuiet], colors.text)
        case .surface: return bordered(colors.surface, colors.text)
        case .raised: return bordered(colors.surfaceRaised, colors.text)
        case .sunken: return bordered(colors.surfaceSunken, colors.text)
        case .inverse: return bordered(colors.surfaceInverse, colors.textInverse)
        case .outline:
            let border = tone == .neutral ? colors.borderStrong : marks[tone.paintRole]
            return DSFillStyle(background: nil, content: content(tone.textRole, .word), border: border, borderWidth: max(width, stroke.thin))
        case .ghost, .underline:
            let content = [.accent, .selection].contains(tone) ? colors.accentText : colors.text
            return DSFillStyle(background: nil, content: content, border: nil, borderWidth: 0, isUnderlined: fill == .underline)
        }
    }

    /// The tone at full strength. Neutral uses `primary`.
    func solid(_ tone: DSTone) -> Color {
        switch tone {
        case .neutral, .primary: colors.primary
        case .accent: colors.accent
        case .selection: colors.selection
        case .success: colors.success
        case .warning: colors.warning
        case .danger: colors.danger
        case .info: colors.info
        }
    }

    /// The tone as text or an icon on `bg` or a surface.
    func text(_ tone: DSTone) -> Color { colors[tone.textRole] }

    /// The glyph of a tone on `fill`, which may have a ground of its own on glass.
    func glyph(_ tone: DSTone, on fill: DSFillStyle) -> Color {
        fill.background == nil || isWash(fill.background) ? content(tone.textRole, .glyph) : text(tone)
    }

    /// Content on `solid(_:)`.
    func onSolid(_ tone: DSTone) -> Color {
        switch tone {
        case .neutral, .primary: colors.onPrimary
        case .accent: colors.onAccent
        case .selection: colors.onSelection
        case .success: colors.onSuccess
        case .warning: colors.onWarning
        case .danger: colors.onDanger
        case .info: colors.onInfo
        }
    }

    /// The soft background of a tone.
    func soft(_ tone: DSTone) -> Color {
        switch tone {
        case .neutral, .primary: colors.surfaceSunken
        case .accent, .selection: colors.accentSoft
        case .success: colors.successSoft
        case .warning: colors.warningSoft
        case .danger: colors.dangerSoft
        case .info: colors.infoSoft
        }
    }

    /// Content on `soft(_:)`.
    func onSoft(_ tone: DSTone) -> Color {
        switch tone {
        case .neutral, .primary: colors.text
        case .accent, .selection: colors.onAccentSoft
        case .success, .warning, .danger, .info: text(tone)
        }
    }
}
