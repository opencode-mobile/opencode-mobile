import DesignSystemKit
import SwiftUI

/// Pages of the `feedback` group, by catalogue id.
enum FeedbackPages {
    static let pages: [String: SpecimenPage] = [
        "spinner": SpecimenPage { SpinnerSpecimens() },
    ]

    /// This group's part of the Compare overview.
    static let overview: SpecimenPage? = SpecimenPage { FeedbackOverview() }
}

private struct FeedbackOverview: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        HStack(spacing: theme.space.md) {
            DSSpinner(size: .large)
            DSText("Finding a route", role: .label)
        }
    }
}

private struct SpinnerSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Size") {
            SpecimenFlow {
                ForEach(DSSpinner.Size.allCases, id: \.self) { size in
                    Specimen(size.rawValue) { DSSpinner(size: size) }
                }
            }
        }
        SpecimenSection("Tone") {
            SpecimenFlow {
                ForEach(DSSpinner.Tone.allCases, id: \.self) { tone in
                    Specimen(tone.rawValue) {
                        DSSpinner(size: .large, tone: tone)
                            .padding(theme.space.sm)
                            .dsBox(DSBox(theme.fill(tone == .inverse ? .inverse : .ghost), radius: theme.shape.sm))
                    }
                }
            }
        }
        SpecimenSection("Every kind a style can pick") {
            SpecimenFlow {
                ForEach(DSSpinnerConfiguration.Kind.allCases, id: \.self) { kind in
                    Specimen(kind.rawValue) {
                        DSSpinner(size: .large)
                            .environment(\.dsTheme, theme.overriding("spinner", ["kind": kind.rawValue, "renderer": ""]))
                    }
                }
                Specimen("slab.spinner") {
                    DSSpinner(size: .large).environment(\.dsTheme, theme.overriding("spinner", ["renderer": "slab.spinner"]))
                }
            }
        }
    }
}
