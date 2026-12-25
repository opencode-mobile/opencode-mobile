import DesignSystemKit
import SwiftUI

/// Pages of the `primitives` group, by catalogue id.
enum PrimitivesPages {
    static let pages: [String: SpecimenPage] = [
        "text": SpecimenPage { TextSpecimens() },
        "icon": SpecimenPage { IconSpecimens() },
        "surface": SpecimenPage { SurfaceSpecimens() },
        "divider": SpecimenPage { DividerSpecimens() },
        "image": SpecimenPage { ImageSpecimens() },
        "avatar": SpecimenPage { AvatarSpecimens() },
        "skeleton": SpecimenPage { SkeletonSpecimens() },
        "focusRing": SpecimenPage { FocusRingSpecimens() },
    ]

    /// This group's part of the Compare overview.
    static let overview: SpecimenPage? = SpecimenPage { PrimitivesOverview() }
}

private struct PrimitivesOverview: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.sm) {
            DSText("Morning walk", role: .display)
            DSText("Two paths through the park, one of them flat.", tone: .muted)
        }
        DSSurface(level: .raised) {
            HStack(spacing: theme.space.md) {
                DSIcon(.pin, size: .large)
                VStack(alignment: .leading, spacing: theme.space.xxs) {
                    DSText("North gate", role: .heading)
                    DSText("Opens at seven", role: .caption, tone: .muted)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(theme.space.lg)
        }
        DSDivider()
        SpecimenFlow {
            DSAvatar("MO", size: .large)
            DSAvatar("MO", size: .large, content: .icon)
            DSAvatar("MO", size: .large, content: .image, source: SamplePicture.source)
        }
        DSImage(SamplePicture.source, ratio: .wide)
        DSSkeleton(.line)
    }
}

private struct TextSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Role") {
            ForEach(DSText.Role.allCases, id: \.self) { role in
                Specimen(role.rawValue) { DSText("Seven quiet boats left the harbour", role: role) }
            }
        }
        SpecimenSection("Tone") {
            SpecimenFlow {
                ForEach(DSText.Tone.allCases, id: \.self) { tone in
                    Specimen(tone.rawValue) {
                        DSText("Harbour", role: .bodyStrong, tone: tone)
                            .padding(theme.space.sm)
                            .dsBox(DSBox(theme.fill(tone == .inverse ? .inverse : .ghost), radius: theme.shape.sm))
                    }
                }
            }
        }
        SpecimenSection("States") {
            SpecimenFlow {
                Specimen("enabled") { DSText("Harbour") }
                Specimen("disabled") { DSText("Harbour").disabled(true) }
            }
        }
    }
}

private struct IconSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Size") {
            SpecimenFlow {
                ForEach(DSIcon.Size.allCases, id: \.self) { size in
                    Specimen(size.rawValue) { DSIcon(.bell, size: size) }
                }
            }
        }
        SpecimenSection("Tone") {
            SpecimenFlow {
                ForEach(DSIcon.Tone.allCases, id: \.self) { tone in
                    Specimen(tone.rawValue) {
                        DSIcon(.heart, size: .large, tone: tone)
                            .padding(theme.space.sm)
                            .dsBox(DSBox(theme.fill(tone == .inverse ? .inverse : .ghost), radius: theme.shape.sm))
                    }
                }
            }
        }
        SpecimenSection("States") {
            SpecimenFlow {
                Specimen("enabled") { DSIcon(.star) }
                Specimen("disabled") { DSIcon(.star).disabled(true) }
            }
        }
    }
}

private struct SurfaceSpecimens: View {
    var body: some View {
        SpecimenSection("Level") {
            ForEach(DSSurfaceLevel.allCases, id: \.self) { level in
                Specimen(level.rawValue) {
                    DSSurface(level: level) { SurfaceSample(text: "Content at the \(level.rawValue) level") }
                }
            }
        }
        SpecimenSection("States") {
            Specimen("enabled, press it") {
                DSSurface(level: .raised, action: {}) { SurfaceSample(text: "Pressable surface") }
            }
            Specimen("pressed") {
                DSSurface(level: .raised, action: {}) { SurfaceSample(text: "Pressable surface") }.dsPreviewState(.pressed)
            }
        }
    }
}

private struct SurfaceSample: View {
    let text: String
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSText(text).frame(maxWidth: .infinity, alignment: .leading).padding(theme.space.lg)
    }
}

private struct DividerSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Horizontal") {
            ForEach(DSDivider.Inset.allCases, id: \.self) { inset in
                Specimen("inset \(inset.rawValue)") { DSDivider(inset: inset) }
            }
        }
        SpecimenSection("Vertical") {
            SpecimenFlow {
                ForEach(DSDivider.Inset.allCases, id: \.self) { inset in
                    Specimen("inset \(inset.rawValue)") {
                        DSDivider(axis: .vertical, inset: inset).frame(height: theme.size.row)
                    }
                }
            }
        }
    }
}

/// An invented picture, 4 by 3, so the specimens need no file and no network. The web gallery draws the same one.
enum SamplePicture {
    static let source = DSImageSource.image(image)
    /// As the sample screens show it.
    static var wide: DSImage { DSImage(source, ratio: .wide, accessibilityLabel: "Hills under a low sun") }
    static func square(_ label: String) -> DSImage { DSImage(source, ratio: .square, accessibilityLabel: label) }
    /// Loads nothing, to show what happens then.
    static let missing = DSImageSource.url(URL.temporaryDirectory.appending(path: "no-such-picture.png"))

    private static let image = Image(size: CGSize(width: 400, height: 300)) { context in
        func color(_ red: Double, _ green: Double, _ blue: Double) -> GraphicsContext.Shading {
            .color(Color(red: red / 255, green: green / 255, blue: blue / 255))
        }
        context.fill(Path(CGRect(x: 0, y: 0, width: 400, height: 300)), with: color(156, 196, 217))
        context.fill(Path(ellipseIn: CGRect(x: 256, y: 46, width: 68, height: 68)), with: color(248, 220, 140))
        let hills = [(0, 190), (120, 80), (220, 180), (280, 130), (400, 230), (400, 300), (0, 300)]
        context.fill(Path { $0.addLines(hills.map { CGPoint(x: $0.0, y: $0.1) }) }, with: color(107, 154, 154))
        let shore = Path { path in
            path.move(to: CGPoint(x: 0, y: 240))
            path.addQuadCurve(to: CGPoint(x: 200, y: 230), control: CGPoint(x: 100, y: 180))
            path.addQuadCurve(to: CGPoint(x: 400, y: 210), control: CGPoint(x: 300, y: 280))
            path.addLine(to: CGPoint(x: 400, y: 300))
            path.addLine(to: CGPoint(x: 0, y: 300))
        }
        context.fill(shore, with: color(63, 107, 98))
    }
}

private struct ImageSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("States") {
            SpecimenFlow {
                Specimen("loaded") { picture() }
                Specimen("loading") { picture(.loading) }
                Specimen("failed") { picture(.failed) }
                Specimen("loading, placeholder") { picture(.loading, placeholder: .camera) }
                Specimen("address with no picture") { picture(SamplePicture.missing) }
            }
        }
        ForEach(DSImage.Fit.allCases, id: \.self) { fit in
            SpecimenSection("Ratio, \(fit.rawValue)") {
                SpecimenFlow {
                    ForEach(DSImage.Ratio.allCases, id: \.self) { ratio in
                        Specimen(ratio.rawValue) { picture(fit: fit, ratio: ratio) }
                    }
                }
            }
        }
    }

    private func picture(
        _ source: DSImageSource = SamplePicture.source,
        fit: DSImage.Fit = .cover,
        ratio: DSImage.Ratio = .square,
        placeholder: DSGlyph = .image
    ) -> some View {
        DSImage(source, fit: fit, ratio: ratio, placeholder: placeholder, accessibilityLabel: "Hills under a low sun")
            .frame(width: theme.size.row * 2.3)
    }
}

private struct AvatarSpecimens: View {
    var body: some View {
        ForEach(DSAvatar.Content.allCases, id: \.self) { content in
            SpecimenSection("Size, \(content.rawValue)") {
                SpecimenFlow {
                    ForEach(DSAvatar.Size.allCases, id: \.self) { size in
                        Specimen(size.rawValue) { avatar(size, content, SamplePicture.source) }
                    }
                }
            }
        }
        SpecimenSection("Picture that fails") {
            Specimen("shows the initials") { avatar(.large, .image, SamplePicture.missing) }
        }
    }

    private func avatar(_ size: DSAvatar.Size, _ content: DSAvatar.Content, _ source: DSImageSource) -> DSAvatar {
        DSAvatar("MO", size: size, content: content, source: source, accessibilityLabel: "Sample person")
    }
}

private struct SkeletonSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Shape") {
            ForEach(DSSkeleton.Shape.allCases, id: \.self) { shape in
                Specimen(shape.rawValue) { DSSkeleton(shape) }
            }
        }
        SpecimenSection("Together") {
            HStack(spacing: theme.space.md) {
                DSSkeleton(.circle)
                VStack(alignment: .leading, spacing: theme.space.sm) {
                    DSSkeleton(.line)
                    DSSkeleton(.line).padding(.trailing, theme.space.xxl)
                }
            }
        }
        ForEach(["shimmer", "pulse", "none"], id: \.self) { animation in
            SpecimenSection("Animation, \(animation)") {
                DSSkeleton(.line).environment(\.dsTheme, theme.overriding("skeleton", ["animation": animation]))
            }
        }
    }
}

private struct FocusRingSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Follows the shape of") {
            SpecimenFlow {
                Specimen("button") { DSFocusRing { DSButton("Continue") {} } }
                Specimen("iconButton") { DSFocusRing { DSIconButton(.plus, accessibilityLabel: "Add") {} } }
                Specimen("link") { DSFocusRing { DSLink("Read the guide") {} } }
                Specimen("surface") {
                    DSFocusRing { DSSurface(action: {}) { DSText("Pressable surface").padding(theme.space.lg) } }
                }
            }
        }
        SpecimenSection("Live: press Tab on a keyboard") {
            SpecimenFlow {
                DSButton("First") {}
                DSButton("Second", emphasis: .secondary) {}
                DSIconButton(.plus, accessibilityLabel: "Add") {}
            }
        }
    }
}
