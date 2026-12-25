import DesignSystemKit
import SwiftUI

/// The same specimens in every style side by side, each column in its own nested theme. It starts at
/// the current style's column.
struct ComparePage: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme
    @State private var position = ScrollPosition(idType: String.self)
    @State private var height: CGFloat = 0

    /// Wide enough for a full-width control, narrow enough to see the next style.
    private static let columnWidth: CGFloat = 300

    var body: some View {
        VStack(spacing: 0) {
            subjects
            DSDivider()
            if let screen = model.comparedScreen { ComparedScreens(screen: screen) } else { columns }
        }
    }

    private var columns: some View {
        ScrollView {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(alignment: .top, spacing: 0) {
                    ForEach(model.library.styles) { column($0, minHeight: height).id($0.id) }
                }
                .scrollTargetLayout()
            }
            .scrollPosition($position)
        }
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
        .onAppear { position.scrollTo(id: model.style.id, anchor: .leading) }
    }

    private func column(_ style: DSStyle, minHeight: CGFloat) -> some View {
        CompareColumn(comparedID: model.comparedID)
            .frame(width: Self.columnWidth)
            .frame(minHeight: minHeight, maxHeight: .infinity, alignment: .top)
            .modifier(ColumnBackground())
            .dsTheme(style: style, themeID: style.id == model.style.id ? model.themeID : nil, dark: theme.isDark)
    }

    private var subjects: some View {
        let isScreen = model.comparedScreen != nil
        return VStack(spacing: theme.space.xs) {
            DSSegmentedControl(
                [DSInputOption(false, label: "Components"), DSInputOption(true, label: "Screens")],
                selection: Binding { isScreen } set: { model.comparedID = $0 ? "screen:home" : nil },
                width: .fill, accessibilityLabel: "What to compare"
            )
            .padding(.horizontal, theme.space.screen)
            .padding(.top, theme.space.sm)
            DSChips(
                isScreen ? Self.screens : components,
                selection: Binding { model.comparedID ?? Self.overview } set: { model.comparedID = $0 == Self.overview ? nil : $0 },
                accessibilityLabel: "Subject"
            )
            .dsScreenBleed()
            .id(isScreen)
        }
        .padding(.bottom, theme.space.sm)
    }

    private static let overview = "overview"
    private static let screens = SampleScreen.allCases.map { DSInputOption("screen:\($0.id)", label: $0.title) }

    private var components: [DSInputOption<String>] {
        [DSInputOption(Self.overview, label: "Overview")] + model.library.catalog.components
            .filter { PageRegistry.pages[$0.id] != nil }
            .map { DSInputOption($0.id, label: $0.title) }
    }
}

private extension PlaygroundModel {
    var comparedScreen: SampleScreen? {
        guard let comparedID, comparedID.hasPrefix("screen:") else { return nil }
        return SampleScreen(rawValue: String(comparedID.dropFirst("screen:".count)))
    }
}

/// One screen in every style, each on a small phone: a row on a wide display, two rows on a phone.
private struct ComparedScreens: View {
    let screen: SampleScreen
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    private static let phone = CGSize(width: 402, height: 780)

    var body: some View {
        GeometryReader { area in
            let styles = model.library.styles
            let columns = area.size.width > area.size.height ? styles.count : (styles.count + 1) / 2
            let rows = (styles.count + columns - 1) / columns
            let gap = theme.space.sm
            let label = theme.type.labelSmall.lineHeight + theme.space.xs
            let scale = max(0.05, min(
                (area.size.width - gap * CGFloat(columns + 1)) / CGFloat(columns) / Self.phone.width,
                (area.size.height - (gap + label) * CGFloat(rows) - gap) / CGFloat(rows) / Self.phone.height
            ))
            LazyVGrid(
                columns: Array(repeating: GridItem(.fixed(Self.phone.width * scale), spacing: gap), count: columns), spacing: gap
            ) {
                ForEach(styles) { style in
                    VStack(spacing: theme.space.xs) {
                        phone(style, scale: scale)
                        DSText(style.name, role: .labelSmall, tone: .muted).lineLimit(1)
                    }
                }
            }
            .padding(.top, gap)
            .frame(maxWidth: .infinity)
        }
    }

    private func phone(_ style: DSStyle, scale: CGFloat) -> some View {
        screen.view(isInPlace: true)
            .defaultScrollAnchor(model.startAnchor)
            .frame(width: Self.phone.width, height: Self.phone.height)
            .clipped()
            .dsTheme(style: style, themeID: style.id == model.style.id ? model.themeID : nil, dark: theme.isDark)
            .scaleEffect(scale, anchor: .topLeading)
            .frame(width: Self.phone.width * scale, height: Self.phone.height * scale, alignment: .topLeading)
            .border(theme.colors.border, width: theme.stroke.hairline)
            // To look at, not to use.
            .allowsHitTesting(false)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("\(screen.title), \(style.name)")
    }
}

private struct ColumnBackground: ViewModifier {
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View { content.background(theme.colors.bg) }
}

private struct CompareColumn: View {
    let comparedID: String?
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.lg) {
            DSText("\(theme.style.name), \(theme.colorTheme.name)", role: .overline, tone: .muted)
            if let comparedID {
                PageRegistry.pages[comparedID]?.content()
            } else {
                ForEach(PageRegistry.overview.indices, id: \.self) { PageRegistry.overview[$0].content() }
            }
        }
        // As tall as on a page. Offered the column's height, a flexible specimen would shift the others.
        .fixedSize(horizontal: false, vertical: true)
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.vertical, theme.space.lg)
        .dsScreenInset()
    }
}
