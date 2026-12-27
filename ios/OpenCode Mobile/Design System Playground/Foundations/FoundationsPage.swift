import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The tokens of the current style, drawn.
struct FoundationsPage: View {
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        PageScroll(savedAs: "foundations") {
            Text(model.style.blurb).tool(.body, .muted).toolMargins()
            if model.style.themes.count > 1 { StyleThemes().toolMargins().pagePart("Themes") }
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

/// The themes of the style, each on its own background, to choose from.
private struct StyleThemes: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("\(model.style.name) themes").tool(.heading).accessibilityAddTraits(.isHeader)
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 140, maximum: 200), spacing: 16)], alignment: .leading, spacing: 16) {
                ForEach(model.style.themes) { theme in card(DSTheme(style: model.style, themeID: theme.id, dark: scheme == .dark)) }
            }
        }
    }

    private func card(_ theme: DSTheme) -> some View {
        let isChosen = theme.colorTheme.id == model.themeID, shape = RoundedRectangle(cornerRadius: ToolSize.track)
        return Button { model.choose(theme: theme.colorTheme.id, of: model.style) } label: {
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 6) {
                    ForEach([DSColorRole.text, .primary, .accent, .surfaceSunken], id: \.self) { role in
                        Circle().fill(theme.colors[role]).strokeBorder(ToolColor.edge).frame(width: 18, height: 18)
                    }
                }
                .frame(maxWidth: .infinity, minHeight: 64, alignment: .leading)
                .padding(.horizontal, 12)
                .background(theme.colors.bg, in: shape)
                .overlay { shape.strokeBorder(isChosen ? ToolColor.text : .edge, lineWidth: isChosen ? 2 : 1) }
                Text(theme.colorTheme.name).tool(isChosen ? .strong : .ui, isChosen ? .text : .muted)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(isChosen ? .isSelected : [])
    }
}

private struct ColorTokens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let colors = theme.isDark ? theme.colorTheme.dark : theme.colorTheme.light
        TokenBlock("Colour", hint: "Text roles show their contrast against the page, bg.") {
            TokenGrid(minimum: 100) {
                ForEach(DSColorRole.allCases, id: \.self) { role in
                    VStack(alignment: .leading, spacing: 0) {
                        RoundedRectangle(cornerRadius: ToolSize.control)
                            .fill(theme.colors[role])
                            .strokeBorder(ToolColor.edge)
                            .frame(height: 48)
                            .padding(.bottom, 8)
                        Text(role.rawValue).tool(.label).lineLimit(1).minimumScaleFactor(0.6)
                        Text(ColorFacts.hex(colors[role])).tool(.caption, .muted)
                        if Self.textRoles.contains(role) {
                            Text(ColorFacts.contrast(colors[role], colors[.bg])).tool(.caption, .muted)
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
                TokenRow("\(step.rawValue) \(theme.space[step].formatted())") {
                    Rectangle().fill(theme.colors.accent).frame(width: theme.space[step], height: 12)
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
                TokenRow("\(step.rawValue) \(theme.stroke[step].formatted())") {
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
                    Text(level.rawValue).tool(.caption, .muted)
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
                    VStack(spacing: 8) {
                        DSIcon(glyph, size: .large)
                        Text(glyph.rawValue).tool(.caption, .muted).lineLimit(1).minimumScaleFactor(0.5)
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
                TokenRow("\(name) \(Int(theme.motion.seconds(speed) * 1000)) ms", width: 112) {
                    dsShape(theme.shape.xs)
                        .fill(theme.colors.accent)
                        .frame(width: theme.size.iconMd, height: theme.size.iconMd)
                        .frame(maxWidth: .infinity, alignment: isMoved ? .trailing : .leading)
                        .animation(theme.motion.animation(speed), value: isMoved)
                }
            }
            WrapLayout(spacing: 32, lines: 24) {
                ToolButton("Play", glyph: .play) { isMoved.toggle() }
                    .overlay { RoundedRectangle(cornerRadius: ToolSize.control).strokeBorder(ToolColor.edge).allowsHitTesting(false) }
                Specimen("press: \(theme.state.press.rawValue)") { DSButton("Pressed") {}.dsPreviewState(.pressed) }
            }
        }
    }
}

/// The name of a token beside what it does, or over it where large text leaves no room beside it.
private struct TokenRow<Content: View>: View {
    let name: String
    let width: CGFloat
    @ViewBuilder let content: Content
    @Environment(\.dynamicTypeSize) private var textSize

    init(_ name: String, width: CGFloat = 72, @ViewBuilder content: () -> Content) {
        self.name = name
        self.width = width
        self.content = content()
    }

    var body: some View {
        let isLarge = textSize > .xxLarge
        let layout = isLarge ? AnyLayout(VStackLayout(alignment: .leading, spacing: 4)) : AnyLayout(HStackLayout(spacing: 12))
        layout {
            Text(name).tool(.caption, .muted).frame(width: isLarge ? nil : width * (textSize > .large ? 1.25 : 1), alignment: .leading)
            content
        }
    }
}

private struct TokenBlock<Content: View>: View {
    let title: String
    let hint: String
    @ViewBuilder let content: Content

    init(_ title: String, hint: String = "", @ViewBuilder content: () -> Content) {
        self.title = title
        self.hint = hint
        self.content = content()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            VStack(alignment: .leading, spacing: 0) {
                Text(title).tool(.heading).accessibilityAddTraits(.isHeader)
                if !hint.isEmpty { Text(hint).tool(.caption, .muted) }
            }
            .toolMargins()
            Stage { VStack(alignment: .leading, spacing: 16) { content } }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

private struct TokenGrid<Content: View>: View {
    private let minimum: CGFloat
    @ScaledMetric(relativeTo: .caption) private var growth: CGFloat = 1
    private let content: Content

    init(minimum: CGFloat, @ViewBuilder content: () -> Content) {
        self.minimum = minimum
        self.content = content()
    }

    var body: some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: min(minimum * growth, 300)), spacing: 16, alignment: .top)], alignment: .leading, spacing: 24) {
            content
        }
    }
}
