import DesignSystemKit
import SwiftUI

/// Pages of the `primitives` group, by catalogue id.
enum PrimitivesPages {
    static let pages: [String: SpecimenPage] = [
        "text": SpecimenPage { TextSpecimens() },
        "icon": SpecimenPage { IconSpecimens() },
        "surface": SpecimenPage { SurfaceSpecimens() },
        "divider": SpecimenPage { DividerSpecimens() },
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
