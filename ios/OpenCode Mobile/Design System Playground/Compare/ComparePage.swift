import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The same specimens in two styles, A and B: side by side on a wide window, one at a time on a phone.
struct ComparePage: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.toolMargin) private var margin
    @State private var width: CGFloat = 0

    var body: some View {
        let isWide = width >= ToolWindow.wide
        // What opens on a specimen stays under the controls, on the side of its style.
        ComparedPage()
            .environment(model)
            .dsOverlayHost {
                CompareControls(isWide: isWide).environment(model).environment(\.toolMargin, margin)
            }
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
            .onChange(of: isWide, initial: true) { model.compare.isWide = isWide }
    }
}

private struct CompareControls: View {
    let isWide: Bool
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dynamicTypeSize) private var textSize

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if isWide {
                subject.toolMargins()
                HStack(spacing: 0) { ForEach(CompareChoice.Side.allCases, id: \.self) { SideBar(side: $0) } }
                    .toolLine(.top)
            } else {
                Group {
                    if textSize.isAccessibilitySize {
                        // One line that scrolls, or they would leave little room for what is compared.
                        ScrollView(.horizontal, showsIndicators: false) { HStack(spacing: 12) { selects }.padding(.vertical, 6) }
                            .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
                            .padding(.vertical, -6)
                    } else {
                        WrapLayout(spacing: 12, lines: 8) { selects }
                    }
                    switcher
                }
                .toolMargins()
            }
        }
        .padding(.top, 8)
        .padding(.bottom, isWide ? 0 : 8)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(ToolColor.page)
        .toolLine(.bottom, .edge)
        .tint(ToolColor.text)
    }

    @ViewBuilder private var selects: some View {
        ForEach(CompareChoice.Side.allCases, id: \.self) { StyleSelect(side: $0) }
        subject
    }

    private var subject: some View {
        ToolSelect(label: "Show", name: "Compare", choices: subjects, value: model.compare.subject ?? Self.overview) {
            model.compare.subject = $0 == Self.overview ? nil : $0
        }
    }

    /// Which of the two is drawn, with the theme of that one in its pill, between the buttons that change its style.
    @ViewBuilder private var switcher: some View {
        let compare = model.compare
        if let shown = model.library.style(compare.style(of: compare.shown)) {
            HStack(spacing: 4) {
                StepButton(side: compare.shown, step: -1)
                ToolStyleTrack(
                    styles: CompareChoice.Side.allCases.compactMap { side in model.styleChoices.first { $0.id == compare.style(of: side) } }, chosen: shown.id,
                    themes: shown.themeChoices, theme: model.themeID(of: shown),
                    // The largest words leave no room for a theme in the pill.
                    form: textSize.isAccessibilitySize ? .rows : .line, fillsWidth: true, accessibilityLabel: "Style shown",
                    chooseStyle: { model.compare.shown = $0 == compare.b ? .b : .a }, chooseTheme: { model.choose(theme: $0, of: shown) }
                )
                StepButton(side: compare.shown, step: 1)
            }
            .padding(.horizontal, -8)
        }
    }

    private static let overview = "overview"

    private var subjects: [ToolChoice] {
        [ToolChoice(id: Self.overview, name: "Overview")] + model.library.catalog.components
            .filter { PageRegistry.pages[$0.id] != nil }
            .map { ToolChoice(id: $0.id, name: $0.title) }
    }
}

private extension CompareChoice.Side {
    var name: String { self == .a ? "A" : "B" }
}

private struct StyleSelect: View {
    let side: CompareChoice.Side
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        ToolSelect(label: side.name, name: "Style \(side.name)", choices: model.styleChoices, value: model.compare.style(of: side)) {
            model.compare.choose($0, for: side)
        }
    }
}

/// Goes to the style before or after the one a side has.
private struct StepButton: View {
    let side: CompareChoice.Side
    let step: Int
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        ToolButton(step < 0 ? "Previous style" : "Next style", glyph: step < 0 ? .chevronLeft : .chevronRight, showsTitle: false) {
            model.compare.step(side, by: step)
            if let style = model.library.style(model.compare.style(of: side)) { AccessibilityNotification.Announcement(style.name).post() }
        }
    }
}

/// Over one side of the page: its style and the theme of that, which does not make it the current style.
private struct SideBar: View {
    let side: CompareChoice.Side
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 8) {
                style
                Spacer(minLength: 0)
                theme
            }
            // With large text.
            VStack(alignment: .leading, spacing: 0) {
                style
                theme
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 6)
        .frame(maxWidth: .infinity, alignment: .leading)
        .overlay(alignment: .trailing) { if side == .a { Rectangle().fill(ToolColor.edge).frame(width: 1) } }
        .accessibilityElement(children: .contain)
        .accessibilityLabel("Style \(side.name)")
    }

    private var style: some View {
        HStack(spacing: 4) {
            StyleSelect(side: side)
            StepButton(side: side, step: -1)
            StepButton(side: side, step: 1)
        }
    }

    @ViewBuilder private var theme: some View {
        if let style = model.library.style(model.compare.style(of: side)), style.themes.count > 1 {
            ToolMenu("\(style.name) theme", choices: style.themeChoices, chosen: model.themeID(of: style), choose: { model.choose(theme: $0, of: style) }) {
                ToolMenuLabel(style.themes.first { $0.id == model.themeID(of: style) }?.name ?? "", color: .muted).frame(minHeight: 32)
            }
        }
    }
}

/// What is compared, under the controls.
private struct ComparedPage: View {
    @State private var scroller = PageScroller()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    private var sides: [ComparedSide] {
        model.compare.sides.enumerated().compactMap { place, side in
            // Every style shows the theme it was last shown in. The mode is the same for all.
            model.library.style(model.compare.style(of: side)).map {
                ComparedSide(id: model.compare.views(of: side), place: place, theme: DSTheme(style: $0, themeID: model.themeID(of: $0), dark: theme.isDark))
            }
        }
    }

    var body: some View {
        let sides = sides
        ScrollView {
            VStack(alignment: .leading, spacing: 24) { ComparedSpecimens(subject: model.compare.subject) }
                .coordinateSpace(.pageContent)
                .padding(.vertical, 24)
        }
        .modifier(KeepsPlace(scroller: scroller, style: sides.map(\.theme.style.id).joined(separator: " ")))
        .id(model.compare.subject ?? "overview")
        .environment(scroller)
        .environment(\.compared, sides)
        .environment(\.specimenStore, model.compare.store)
        // For what lies over the page, such as a tooltip.
        .dsTheme(style: theme.style, themeID: theme.colorTheme.id, dark: theme.isDark)
        .background {
            HStack(spacing: 0) {
                ForEach(sides) { side in
                    side.theme.colors.bg.overlay(alignment: .trailing) {
                        if side.place + 1 < sides.count { Rectangle().fill(ToolColor.edge).frame(width: 1) }
                    }
                }
            }
            .ignoresSafeArea()
            .accessibilityHidden(true)
        }
    }
}

private struct ComparedSpecimens: View {
    let subject: String?
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        if let subject, let component = model.library.catalog.component(subject), let page = PageRegistry.pages[subject] {
            ComparedRows { Text("Variants").tool(.heading).accessibilityAddTraits(.isHeader) }
            VariantSpecimens(component: component, page: page)
            ComparedRows { Text("States").tool(.heading).accessibilityAddTraits(.isHeader) }
            StateSpecimens(component: component, page: page)
        } else {
            ComparedRows(isColumn: true) { CompareOverview() }
        }
    }
}
