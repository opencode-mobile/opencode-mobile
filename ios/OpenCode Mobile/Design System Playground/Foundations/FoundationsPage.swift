import DesignSystemKit
import SwiftUI

/// The tokens of the current style, drawn.
struct FoundationsPage: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        PageScroll {
            DSText(theme.style.blurb, tone: .muted)
            ColorTokens()
            TypeTokens()
            ShapeTokens()
            SpaceTokens()
            StrokeTokens()
            ElevationTokens()
            IconTokens()
            MotionTokens()
        }
    }
}

private struct ColorTokens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Colour, \(theme.colorTheme.name)") {
            TokenGrid(minimum: 96) {
                ForEach(DSColorRole.allCases, id: \.self) { role in
                    VStack(alignment: .leading, spacing: theme.space.xs) {
                        dsShape(theme.shape.sm)
                            .fill(theme.colors[role])
                            .strokeBorder(theme.colors.border, lineWidth: theme.stroke.hairline)
                            .frame(height: theme.size.controlLg)
                        DSText(role.rawValue, role: .caption).lineLimit(1).minimumScaleFactor(0.6)
                    }
                }
            }
        }
    }
}

private struct TypeTokens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Typography") {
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
        SpecimenSection("Shape") {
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
        SpecimenSection("Spacing") {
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
        SpecimenSection("Stroke") {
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
        SpecimenSection("Elevation") {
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
        SpecimenSection("Icons") {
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
        SpecimenSection("Motion and press") {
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
            SpecimenFlow {
                DSButton("Play", emphasis: .secondary, leadingIcon: .play) { isMoved.toggle() }
                Specimen("press: \(theme.state.press.rawValue)") { DSButton("Pressed") {}.dsPreviewState(.pressed) }
            }
        }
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
