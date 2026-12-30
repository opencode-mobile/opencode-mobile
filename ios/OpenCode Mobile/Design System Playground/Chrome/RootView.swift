import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The playground's bars round the current page. They look the same in every style.
struct RootView: View {
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        Group {
            if case let .screen(id) = model.page { screen(id) } else { Browser().environment(model).dsFocusHost() }
        }
        // The system's bars and menus follow the mode too.
        .preferredColorScheme(model.isDark.map { $0 ? .dark : .light })
    }

    /// The bubble may lie beside the screen's own area, and Tab goes round both.
    @ViewBuilder private func screen(_ id: String) -> some View {
        let page = ScreenPage(id: id).id(id)
        if model.isCapturing { page } else { page.environment(model).dsFocusHost() }
    }
}

/// How wide a window is, for the playground's own layout.
enum ToolWindow {
    static let wide: CGFloat = 700
    /// Where a page's title is larger.
    static let roomy: CGFloat = 900

    static func margin(_ area: GeometryProxy) -> CGFloat {
        let sides = max(area.safeAreaInsets.leading, area.safeAreaInsets.trailing)
        return sides + (area.size.width >= wide && sides == 0 ? 40 : 16)
    }
}

private struct Browser: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.verticalSizeClass) private var height

    var body: some View {
        GeometryReader { area in
            VStack(spacing: 0) {
                ControlBar(hasOneLine: height == .compact || area.size.width >= ToolWindow.wide) { place } tools: { ModeButton() }
                page.frame(maxWidth: .infinity, maxHeight: .infinity)
                AreaBar()
            }
            .environment(\.toolMargin, ToolWindow.margin(area))
            .environment(\.toolTitle, area.size.width >= ToolWindow.roomy ? .display : .title)
            .ignoresSafeArea(.container, edges: .horizontal)
        }
        .background { Rectangle().fill(ToolColor.page).ignoresSafeArea() }
        .tint(ToolColor.text)
    }

    @ViewBuilder private var place: some View {
        if model.page != nil {
            BackButton(title: "Components", label: "Back") { model.open(page: nil) }
        } else {
            VStack(alignment: .leading, spacing: 0) {
                if model.area == .foundations { Text(model.style.name).tool(.caption, .faint).padding(.bottom, -2) }
                Text(model.area.title).tool(.title).lineLimit(1).minimumScaleFactor(0.7).accessibilityAddTraits(.isHeader)
            }
        }
    }

    @ViewBuilder private var page: some View {
        switch model.area {
        case .foundations: FoundationsPage()
        case .components: ComponentsArea()
        case .screens: ScreensPage()
        case .compare: ComparePage()
        }
    }
}

/// The list with the component pages over it. The system's swipe from the leading edge leads back.
private struct ComponentsArea: View {
    @Environment(PlaygroundModel.self) private var model

    /// All component pages are one step from the list: turning the page adds none.
    private enum Step { case component }

    var body: some View {
        NavigationStack(path: Binding { model.page == nil ? [] : [Step.component] } set: { if $0.isEmpty, model.page != nil { model.open(page: nil) } }) {
            ComponentsPage()
                .background { Rectangle().fill(ToolColor.page).ignoresSafeArea() }
                // The margin knows the sides.
                .ignoresSafeArea(.container, edges: .horizontal)
                .toolbar(.hidden, for: .navigationBar)
                .navigationDestination(for: Step.self) { _ in
                    OpenComponent().toolbar(.hidden, for: .navigationBar)
                }
        }
    }
}

private struct OpenComponent: View {
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        // The page that slides out on the way back is the one that was open.
        if let id = model.lastComponent {
            Group {
                if model.order.place(of: id) != nil { ComponentPager(current: id) } else { ComponentPage(id: id) }
            }
            .background { Rectangle().fill(ToolColor.page).ignoresSafeArea() }
            // The bars have one already.
            .ignoresSafeArea(.container)
        }
    }
}
