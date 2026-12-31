import SwiftUI

/// A line between two pieces of content.
public struct DSDivider: View {
    public enum Axis: String, CaseIterable, Sendable { case horizontal, vertical }
    public enum Inset: String, CaseIterable, Sendable { case none, start, both }
    private enum Line: String, CaseIterable { case solid, dashed, dotted }
    private enum Thickness: String, CaseIterable { case line, band }

    private let axis: Axis
    private let inset: Inset
    private let look: DSDividerLook?
    /// In place of the style's colour, for a component that has a setting for its lines.
    private var color: DSColorRole?
    @Environment(\.dsTheme) private var theme

    public init(axis: Axis = .horizontal, inset: Inset = .none, look: DSDividerLook? = nil) {
        self.axis = axis
        self.inset = inset
        self.look = look
    }

    init(color: DSColorRole?) {
        self.init()
        self.color = color
    }

    public var body: some View {
        let style = theme.component("divider", look: look)
        let isBand = axis == .horizontal && style.option("thickness", as: Thickness.self) == .band
        let width = isBand ? theme.space.sm : style.stroke("stroke")
        let distance = style.space("inset")
        let isHorizontal = axis == .horizontal
        DSLine(isHorizontal: isHorizontal)
            .stroke(color.map { theme.colors[$0] } ?? style.color("color"), style: stroke(isBand ? .solid : style.option("line", as: Line.self), width: width))
            .frame(width: isHorizontal ? nil : width, height: isHorizontal ? width : nil)
            .padding(isHorizontal ? .leading : .top, inset == .none ? 0 : distance)
            .padding(isHorizontal ? .trailing : .bottom, inset == .both ? distance : 0)
            .accessibilityHidden(true)
    }

    private func stroke(_ line: Line, width: CGFloat) -> StrokeStyle {
        switch line {
        case .solid: StrokeStyle(lineWidth: width)
        case .dashed: StrokeStyle(lineWidth: width, dash: [width * 4, width * 3])
        case .dotted: StrokeStyle(lineWidth: width, lineCap: .round, dash: [0, width * 3])
        }
    }
}

/// A line through the middle of its frame.
private struct DSLine: Shape {
    let isHorizontal: Bool

    func path(in rect: CGRect) -> Path {
        Path { path in
            path.move(to: CGPoint(x: isHorizontal ? rect.minX : rect.midX, y: isHorizontal ? rect.midY : rect.minY))
            path.addLine(to: CGPoint(x: isHorizontal ? rect.maxX : rect.midX, y: isHorizontal ? rect.midY : rect.maxY))
        }
    }
}
