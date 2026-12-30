import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension EnvironmentValues {
    /// How far the playground's words stay from the sides of the window.
    @Entry var toolMargin: CGFloat = 16
    /// The text of a page's title, which is larger on a wide window.
    @Entry var toolTitle = ToolType.title
    /// Whether a view already lies on a stage.
    @Entry var isOnStage = false
}

extension View {
    func toolMargins() -> some View { modifier(ToolMargins()) }

    /// A line of the playground's along one side.
    func toolLine(_ edge: VerticalEdge, _ color: ToolColor = .line) -> some View {
        overlay(alignment: edge == .top ? .top : .bottom) { ToolLine(color: color) }
    }

    /// Puts what is shown back in the selected style, inside the playground's own look.
    func inStyle() -> some View { modifier(InStyle()) }
}

struct ToolLine: View {
    var color = ToolColor.line

    var body: some View { Rectangle().fill(color).frame(height: 1).accessibilityHidden(true) }
}

private struct ToolMargins: ViewModifier {
    @Environment(\.toolMargin) private var margin

    func body(content: Content) -> some View { content.padding(.horizontal, margin) }
}

private struct InStyle: ViewModifier {
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        content.foregroundStyle(theme.colors.text).tint(theme.colors.accent).environment(\.isOnStage, true)
    }
}

/// The only place where a style shows: its own background from side to side, between two lines of the playground.
struct Stage<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme
    @Environment(\.toolMargin) private var margin

    var body: some View {
        content
            .frame(maxWidth: .infinity, alignment: .leading)
            .dsScreenInset(margin)
            .padding(.vertical, 24)
            .background(theme.colors.bg)
            .toolLine(.top, .edge)
            .toolLine(.bottom, .edge)
            .inStyle()
    }
}
