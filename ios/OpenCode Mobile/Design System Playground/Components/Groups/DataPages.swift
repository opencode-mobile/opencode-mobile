import DesignSystemKit
import SwiftUI

/// Pages of the `data` group, by catalogue id.
enum DataPages {
    static let pages: [String: SpecimenPage] = [
        "card": SpecimenPage { CardSpecimens() },
        "selectableCard": SpecimenPage { SelectableCardSpecimens() },
        "tag": SpecimenPage { TagSpecimens() },
        "badge": SpecimenPage { BadgeSpecimens() },
        "statTile": SpecimenPage { StatTileSpecimens() },
        "meter": SpecimenPage { MeterSpecimens() },
        "pageIndicator": SpecimenPage { PageIndicatorSpecimens() },
        "codeSnippet": SpecimenPage { CodeSnippetSpecimens() },
    ]

    /// This group's part of the Compare overview.
    static let overview: SpecimenPage? = SpecimenPage { DataOverview() }
}

private let cabin = (title: "Cabin by the lake", body: "Sleeps four, with a stove and a small boat.")

private struct DataOverview: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSCard(cabin.title, body: cabin.body, emphasis: .raised, media: .top, actions: { CardButtons() })
        SpecimenFlow {
            DSTag("New", tone: .accent)
            DSTag("Paid", tone: .success, leadingIcon: .check)
            DSTag("Late", tone: .danger)
            DSBadge(kind: .count, count: 3)
        }
        DSStatTile(value: "42 km", label: "Distance", trend: .up, delta: "12%", deltaAccessibilityLabel: "Up 12%")
        DSMeter("Storage", value: 0.62)
    }
}

private struct CardButtons: View {
    var body: some View {
        DSButton("Book", size: .compact) {}
        DSButton("Save", emphasis: .secondary, size: .compact) {}
    }
}

private struct CardSpecimens: View {
    @State private var presses = 0
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Emphasis") {
            ForEach(DSCardEmphasis.allCases, id: \.self) { emphasis in
                Specimen(emphasis.rawValue) { DSCard(cabin.title, body: cabin.body, emphasis: emphasis) }
            }
        }
        SpecimenSection("Media") {
            Specimen("top, with actions") {
                DSCard(cabin.title, body: cabin.body, emphasis: .raised, media: .top, actions: { CardButtons() })
            }
        }
        SpecimenSection("Pressable") {
            Specimen("pressed \(presses) times, the buttons are their own") {
                DSCard(
                    cabin.title, body: "Press anywhere on this card.", emphasis: .raised, action: { presses += 1 },
                    content: { HStack(spacing: theme.space.sm) { DSTag("Quiet", tone: .info); DSTag("Free", tone: .success) } },
                    actions: { CardButtons() }
                )
            }
        }
        SpecimenSection("States") {
            Specimen("enabled") { card }
            Specimen("pressed") { card.dsPreviewState(.pressed) }
            Specimen("focused") { card.dsPreviewState(.focused) }
            Specimen("disabled") { card.disabled(true) }
        }
    }

    private var card: some View {
        DSCard(cabin.title, body: cabin.body, emphasis: .raised, action: {})
    }
}

private struct SelectableCardSpecimens: View {
    @State private var choice = "Cabin"

    var body: some View {
        SpecimenSection("Pick one") {
            option("Cabin", "Quiet, by the water", .home)
            option("Hostel", "In the middle of town", .globe)
            option("Tent", "Under the pines", .moon)
        }
        SpecimenSection("States") {
            Specimen("enabled") { card() }
            Specimen("selected") { card(isSelected: true) }
            Specimen("pressed") { card().dsPreviewState(.pressed) }
            Specimen("focused") { card().dsPreviewState(.focused) }
            Specimen("disabled") { card().disabled(true) }
        }
    }

    private func option(_ title: String, _ body: String, _ glyph: DSGlyph) -> some View {
        DSSelectableCard(title, body: body, glyph: glyph, isSelected: choice == title) { choice = title }
    }

    private func card(isSelected: Bool = false) -> some View {
        DSSelectableCard("Cabin", body: "Quiet, by the water", glyph: .home, isSelected: isSelected) {}
    }
}

private struct TagSpecimens: View {
    var body: some View {
        SpecimenSection("Tone") {
            SpecimenFlow {
                ForEach(DSTag.Tone.allCases, id: \.self) { tone in
                    Specimen(tone.rawValue) { DSTag("Draft", tone: tone) }
                }
            }
        }
        SpecimenSection("Leading icon") {
            SpecimenFlow {
                Specimen("success") { DSTag("Paid", tone: .success, leadingIcon: .check) }
                Specimen("danger") { DSTag("Late", tone: .danger, leadingIcon: .clock) }
            }
        }
        SpecimenSection("Icon only") {
            SpecimenFlow {
                Specimen("success") { DSTag(icon: .check, tone: .success, accessibilityLabel: "On track") }
                Specimen("warning") { DSTag(icon: .clock, tone: .warning, accessibilityLabel: "At risk") }
                Specimen("danger") { DSTag(icon: .close, tone: .danger, accessibilityLabel: "Off track") }
            }
        }
    }
}

private struct BadgeSpecimens: View {
    var body: some View {
        ForEach(DSBadge.Kind.allCases, id: \.self) { kind in
            SpecimenSection("Tone, \(kind.rawValue)") {
                SpecimenFlow {
                    ForEach(DSBadge.Tone.allCases, id: \.self) { tone in
                        Specimen(tone.rawValue) { DSBadge(kind: kind, tone: tone, count: 3, accessibilityLabel: kind == .dot ? "New" : nil) }
                    }
                }
            }
        }
        SpecimenSection("Counts") {
            SpecimenFlow {
                ForEach([1, 24, 128], id: \.self) { count in
                    Specimen(count.formatted()) { DSBadge(kind: .count, count: count) }
                }
            }
        }
    }
}

private struct StatTileSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Trend") {
            DSGrid {
                Specimen("none") { DSStatTile(value: "42 km", label: "Distance") }
                Specimen("up") {
                    DSStatTile(value: "42 km", label: "Distance", trend: .up, delta: "12%", deltaAccessibilityLabel: "Up 12%")
                }
                Specimen("down") {
                    DSStatTile(value: "7", label: "Stops", trend: .down, delta: "2", deltaAccessibilityLabel: "Down 2")
                }
            }
        }
        SpecimenSection("In a narrow space") {
            DSStatTile(value: "3 h 40 min", label: "Moving time", trend: .down, delta: "20 min", deltaAccessibilityLabel: "Down 20 min")
                .frame(maxWidth: theme.size.row * 4, alignment: .leading)
        }
    }
}

private struct MeterSpecimens: View {
    @State private var value = 0.38

    var body: some View {
        ForEach(DSMeter.Kind.allCases, id: \.self) { kind in
            SpecimenSection("Tone, \(kind.rawValue)") {
                ForEach(DSMeter.Tone.allCases, id: \.self) { tone in
                    Specimen(tone.rawValue) { DSMeter("Storage", value: 0.62, kind: kind, tone: tone) }
                }
            }
        }
        SpecimenSection("Value") {
            Specimen("empty") { DSMeter("Battery", value: 0) }
            Specimen("full") { DSMeter("Battery", value: 1) }
            Specimen("changes") { DSMeter("Battery", value: value) }
            DSButton("Change", emphasis: .secondary, size: .compact) { value = value > 0.8 ? 0.12 : value + 0.26 }
        }
    }
}

private struct PageIndicatorSpecimens: View {
    @State private var current = 2

    var body: some View {
        SpecimenSection("Position") {
            SpecimenFlow {
                ForEach([1, 3, 5], id: \.self) { page in
                    Specimen("\(page) of 5") { DSPageIndicator(count: 5, current: page, accessibilityLabel: "Page \(page) of 5") }
                }
            }
        }
        SpecimenSection("Try it") {
            DSPageIndicator(count: 5, current: current, accessibilityLabel: "Page \(current) of 5")
            DSButton("Next page", emphasis: .secondary, size: .compact) { current = current % 5 + 1 }
        }
    }
}

private struct CodeSnippetSpecimens: View {
    private let lines = """
    git switch -c new-idea
    git commit --message "Try a different order for the opening chapter"
    git push
    """

    var body: some View {
        ForEach(DSCodeSnippet.Kind.allCases, id: \.self) { kind in
            SpecimenSection("States, \(kind.rawValue)") {
                Specimen("enabled, press to copy") { snippet("npm run build", kind) }
                Specimen("copied") { snippet("npm run build", kind, isCopied: true) }
            }
        }
        SpecimenSection("Several lines") { snippet(lines, .block) }
    }

    private func snippet(_ code: String, _ kind: DSCodeSnippet.Kind, isCopied: Bool = false) -> DSCodeSnippet {
        DSCodeSnippet(code, kind: kind, copyLabel: "Copy", copiedLabel: "Copied", isCopied: isCopied)
    }
}
