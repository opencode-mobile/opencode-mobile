import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension PlaygroundModel {
    var styleChoices: [ToolChoice] { library.styles.map { ToolChoice(id: $0.id, name: $0.name) } }
}

extension DSStyle {
    var themeChoices: [ToolChoice] { themes.map { ToolChoice(id: $0.id, name: $0.name) } }
}

/// The styles, each with its themes.
struct StyleTrack: View {
    let form: ToolStyleTrack.Form
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        ToolStyleTrack(
            styles: model.styleChoices, chosen: model.style.id, themes: model.style.themeChoices, theme: model.themeID, form: form,
            chooseStyle: { if let style = model.library.style($0) { model.select(style) } }, chooseTheme: { model.choose(theme: $0, of: model.style) }
        )
    }
}

/// Light or dark, which holds for every style.
struct ModeButton: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let isDark = scheme == .dark
        ToolButton(isDark ? "Dark" : "Light", glyph: isDark ? .moon : .sun) { model.switchMode(from: isDark) }
            .accessibilityLabel("Mode")
            .accessibilityValue(isDark ? "Dark" : "Light")
    }
}

/// The bar at the top of every page: where one is, the styles, and how things are shown. On a window with room for it all
/// this is one line.
struct ControlBar<Place: View, Tools: View>: View {
    let hasOneLine: Bool
    @ViewBuilder let place: Place
    @ViewBuilder let tools: Tools

    /// The words of the last button end where the page does.
    private var toolsAtEnd: some View { HStack(spacing: 0) { tools }.fixedSize().padding(.trailing, -8) }

    var body: some View {
        ViewThatFits(in: .horizontal) {
            if hasOneLine {
                HStack(spacing: 16) {
                    place.fixedSize().frame(maxWidth: .infinity, alignment: .leading)
                    StyleTrack(form: .line).fixedSize()
                    toolsAtEnd
                }
                .frame(minHeight: 48)
                .modifier(BesideWindowControls())
            }
            VStack(spacing: 0) {
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: 4) {
                        place.frame(maxWidth: .infinity, alignment: .leading)
                        toolsAtEnd
                    }
                    // With large text on a phone.
                    VStack(alignment: .leading, spacing: 0) {
                        place.frame(maxWidth: .infinity, alignment: .leading)
                        toolsAtEnd.padding(.leading, -8)
                    }
                    .padding(.vertical, 6)
                }
                .frame(minHeight: 48)
                .modifier(BesideWindowControls())
                if hasOneLine {
                    // Not on a narrow window, so the theme stays in the pill and costs no row.
                    StyleTrack(form: .line).frame(maxWidth: .infinity, alignment: .leading).padding(.bottom, 8)
                } else {
                    StyleTrack(form: .rows).padding(.bottom, 12)
                }
            }
        }
        .toolMargins()
        .background(ToolColor.page)
        .overlay(alignment: .bottom) { ToolLine().ignoresSafeArea(.container, edges: .horizontal) }
        .tint(ToolColor.text)
    }
}

/// The window of an iPad has its own buttons in this corner.
private struct BesideWindowControls: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 26, *) { content.containerCornerOffset(.leading, sizeToFit: true) } else { content }
    }
}

struct BackButton: View {
    let title: String
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 4) {
                ToolGlyph(.chevronLeft).foregroundStyle(ToolColor.muted)
                Text(title).tool(.ui, .muted).lineLimit(1)
            }
            .frame(minHeight: 32)
            .padding(.trailing, 8)
            .contentShape(ToolReach(6))
        }
        .buttonStyle(ToolPress(outset: 4))
        .accessibilityLabel(label)
    }
}

/// The four areas along the bottom.
struct AreaBar: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.verticalSizeClass) private var height

    var body: some View {
        HStack(spacing: 0) {
            ForEach(PlaygroundModel.Area.allCases, id: \.self) { area in
                let isCurrent = area == model.area
                let layout = height == .compact ? AnyLayout(HStackLayout(spacing: 6)) : AnyLayout(VStackLayout(spacing: 2))
                Button { model.open(area) } label: {
                    layout {
                        ToolGlyph(area.glyph, side: 18)
                        Text(area.title).tool(isCurrent ? .label : .caption, isCurrent ? .text : .muted).lineLimit(1).minimumScaleFactor(0.7)
                    }
                    .foregroundStyle(isCurrent ? ToolColor.text : .muted)
                    .frame(maxWidth: .infinity, minHeight: height == .compact ? ToolSize.touch : 50)
                    .contentShape(Rectangle())
                }
                .buttonStyle(ToolPress())
                .accessibilityAddTraits(isCurrent ? .isSelected : [])
                .accessibilityShowsLargeContentViewer {
                    ToolGlyph(area.glyph)
                    Text(area.title)
                }
            }
        }
        .frame(maxWidth: 640)
        .frame(maxWidth: .infinity)
        .toolMargins()
        // As in the system's own tab bar: the four words share one line and stop growing, and one shows large while a
        // finger rests on it.
        .dynamicTypeSize(...DynamicTypeSize.xLarge)
        .background { Rectangle().fill(ToolColor.page).ignoresSafeArea(edges: .bottom) }
        .toolLine(.top)
        .accessibilityElement(children: .contain)
        .accessibilityLabel("Areas")
        .accessibilityAddTraits(.isTabBar)
    }
}

extension PlaygroundModel.Area {
    var title: String {
        switch self {
        case .foundations: "Foundations"
        case .components: "Components"
        case .screens: "Screens"
        case .compare: "Compare"
        }
    }

    var glyph: DSGlyph {
        switch self {
        case .foundations: .palette
        case .components: .grid
        case .screens: .home
        case .compare: .sliders
        }
    }
}
