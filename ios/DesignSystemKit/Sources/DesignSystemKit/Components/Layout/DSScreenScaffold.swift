import SwiftUI

/// A screen's frame. The bars run edge to edge and bring their own padding; the content gets the page
/// margin. The system bars and the keyboard are kept clear.
///
/// The content scrolls. Set `scrolls` to false for content that scrolls by itself, such as a lazy list;
/// it then gets the space between the bars, with side margins only.
public struct DSScreenScaffold<Content: View, TopBar: View, BottomBar: View, Floating: View>: View {
    private let scrolls: Bool
    private let content: Content
    private let topBar: TopBar
    private let bottomBar: BottomBar
    private let floating: Floating
    @Environment(\.dsTheme) private var theme

    public init(
        scrolls: Bool = true,
        @ViewBuilder content: () -> Content,
        @ViewBuilder topBar: () -> TopBar = { EmptyView() },
        @ViewBuilder bottomBar: () -> BottomBar = { EmptyView() },
        @ViewBuilder floating: () -> Floating = { EmptyView() }
    ) {
        self.scrolls = scrolls
        self.content = content()
        self.topBar = topBar()
        self.bottomBar = bottomBar()
        self.floating = floating()
    }

    public var body: some View {
        let style = theme.component("screenScaffold")
        let color = style.color("fill")
        let padX = style.space("padX")
        VStack(spacing: 0) {
            topBar
            middle(padX: padX)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .overlay(alignment: .bottomTrailing) {
                    floating.padding(.trailing, padX).padding(.bottom, theme.space.lg)
                }
            bottomBar
        }
        .background { color.ignoresSafeArea() }
        .environment(\.dsScreenColor, color)
    }

    @ViewBuilder private func middle(padX: CGFloat) -> some View {
        let column = VStack(alignment: .leading, spacing: 0) { content }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, padX)
        if scrolls {
            ScrollView {
                column.padding(.top, theme.space.md).padding(.bottom, bottomSpace)
            }
            .scrollDismissesKeyboard(.interactively)
        } else {
            column
        }
    }

    /// The last item can scroll clear of a floating control.
    private var bottomSpace: CGFloat {
        Floating.self == EmptyView.self ? theme.space.xl : theme.size.controlLg + theme.space.xxl
    }
}
