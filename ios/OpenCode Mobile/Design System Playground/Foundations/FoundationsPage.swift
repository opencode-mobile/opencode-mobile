import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The tokens of the current style, drawn.
struct FoundationsPage: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        PageScroll(savedAs: "foundations") {
            DSText(theme.style.blurb, tone: .muted)
            ColorTokens().pagePart("Color")
            TypeTokens().pagePart("Type")
            ShapeTokens().pagePart("Shape")
            SpaceTokens().pagePart("Space")
            StrokeTokens().pagePart("Stroke")
            ElevationTokens().pagePart("Elevation")
            IconTokens().pagePart("Icon")
            MotionTokens().pagePart("Motion")
        }
    }
}

private struct ColorTokens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let colors = theme.isDark ? theme.colorTheme.dark : theme.colorTheme.light
        TokenBlock("Colour, \(theme.colorTheme.name)", hint: "Text roles show their contrast against the page, bg.") {
            TokenGrid(minimum: 104) {
                ForEach(DSColorRole.allCases, id: \.self) { role in
                    VStack(alignment: .leading, spacing: 0) {
                        dsShape(theme.shape.sm)
                            .fill(theme.colors[role])
                            .strokeBorder(theme.colors.border, lineWidth: theme.stroke.hairline)
                            .frame(height: theme.size.controlLg)
                            .padding(.bottom, theme.space.xs)
                        DSText(role.rawValue, role: .labelSmall).lineLimit(1).minimumScaleFactor(0.6)
                        DSText(ColorFacts.hex(colors[role]), role: .caption, tone: .muted)
                        if Self.textRoles.contains(role) {
                            DSText(ColorFacts.contrast(colors[role], colors[.bg]), role: .caption, tone: .muted)
                        }
                    }
                    .accessibilityElement(children: .combine)
                }
            }
        }
    }

    private static let textRoles: Set<DSColorRole> = [.text, .textMuted, .textSubtle, .accentText]
}

private struct TypeTokens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        TokenBlock("Typography") {
            ForEach(DSTextRole.allCases, id: \.self) { role in
                let style = theme.type[role]
                Specimen("\(role.rawValue), \(style.family.rawValue) \(style.size.formatted()) / \(style.lineHeight.formatted()), \(style.weight)") {
                    DSText("Seven quiet boats", role: role)
                }
            }
        }
    }
}

private struct ShapeTokens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        TokenBlock("Shape") {
            TokenGrid(minimum: 72) {
                ForEach(DSRadiusStep.allCases, id: \.self) { step in
                    Specimen("\(step.rawValue) \(theme.shape[step].formatted())") {
                        Color.clear
                            .frame(height: theme.size.controlLg)
                            .dsBox(DSBox(theme.fill(.tonal, tone: .accent, stroke: theme.stroke.thin), radius: theme.shape[step]))
                    }
                }
            }
        }
    }
}

private struct SpaceTokens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        TokenBlock("Spacing") {
            ForEach(DSSpaceStep.allCases, id: \.self) { step in
                HStack(spacing: theme.space.md) {
                    DSText("\(step.rawValue) \(theme.space[step].formatted())", role: .caption, tone: .muted)
                        .frame(width: 72, alignment: .leading)
                    Rectangle().fill(theme.colors.accent).frame(width: theme.space[step], height: theme.space.md)
                }
            }
        }
    }
}

private struct StrokeTokens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        TokenBlock("Stroke") {
            ForEach(DSStrokeStep.allCases, id: \.self) { step in
                HStack(spacing: theme.space.md) {
                    DSText("\(step.rawValue) \(theme.stroke[step].formatted())", role: .caption, tone: .muted)
                        .frame(width: 72, alignment: .leading)
                    Rectangle().fill(theme.colors.borderStrong).frame(height: theme.stroke[step])
                }
            }
        }
    }
}

private struct ElevationTokens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        TokenBlock("Elevation") {
            TokenGrid(minimum: 120) {
                ForEach(DSElevationLevel.allCases, id: \.self) { level in
                    DSText(level.rawValue, role: .label)
                        .frame(maxWidth: .infinity, minHeight: theme.size.row)
                        .dsBox(DSBox(
                            theme.fill(.surface, stroke: theme.stroke.hairline),
                            radius: theme.shape.md,
                            elevation: theme.elevation[level]
                        ))
                        .padding(.bottom, theme.space.md)
                }
            }
        }
    }
}

private struct IconTokens: View {
    var body: some View {
        TokenBlock("Icons") {
            TokenGrid(minimum: 72) {
                ForEach(DSGlyph.allCases, id: \.self) { glyph in
                    VStack {
                        DSIcon(glyph, size: .large)
                        DSText(glyph.rawValue, role: .caption, tone: .muted).lineLimit(1).minimumScaleFactor(0.5)
                    }
                }
            }
        }
    }
}

private struct MotionTokens: View {
    @Environment(\.dsTheme) private var theme
    @State private var isMoved = false

    private let speeds: [(String, DSMotion.Speed)] = [("quick", .quick), ("standard", .standard), ("slow", .slow)]

    var body: some View {
        TokenBlock("Motion and press") {
            ForEach(speeds, id: \.0) { name, speed in
                HStack(spacing: theme.space.md) {
                    DSText("\(name) \(Int(theme.motion.seconds(speed) * 1000)) ms", role: .caption, tone: .muted)
                        .frame(width: 112, alignment: .leading)
                    dsShape(theme.shape.xs)
                        .fill(theme.colors.accent)
                        .frame(width: theme.size.iconMd, height: theme.size.iconMd)
                        .frame(maxWidth: .infinity, alignment: isMoved ? .trailing : .leading)
                        .animation(theme.motion.animation(speed), value: isMoved)
                }
            }
            WrapLayout(spacing: theme.space.lg) {
                DSButton("Play", emphasis: .secondary, leadingIcon: .play) { isMoved.toggle() }
                Specimen("press: \(theme.state.press.rawValue)") { DSButton("Pressed") {}.dsPreviewState(.pressed) }
            }
        }
    }
}

private struct TokenBlock<Content: View>: View {
    let title: String
    let hint: String
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    init(_ title: String, hint: String = "", @ViewBuilder content: () -> Content) {
        self.title = title
        self.hint = hint
        self.content = content()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.md) {
            DSText(title, role: .heading).accessibilityAddTraits(.isHeader)
            if !hint.isEmpty { DSText(hint, role: .caption, tone: .muted) }
            content
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

private struct TokenGrid<Content: View>: View {
    let minimum: CGFloat
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: minimum), spacing: theme.space.md, alignment: .top)], alignment: .leading, spacing: theme.space.md) {
            content
        }
    }
}
