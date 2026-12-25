import SwiftUI

/// The container shape other components sit on. With an action it is pressable. It adds no padding.
public struct DSSurface<Content: View>: View {
    public typealias Level = DSSurfaceLevel

    private let level: Level
    private let action: (() -> Void)?
    private let content: Content
    @Environment(\.dsTheme) private var theme

    public init(level: Level = .base, action: (() -> Void)? = nil, @ViewBuilder content: () -> Content) {
        self.level = level
        self.action = action
        self.content = content()
    }

    public var body: some View {
        if let action {
            Button(action: action) { content }.buttonStyle(.dsPressable(box))
        } else {
            content.dsBox(box)
        }
    }

    private var box: DSBox {
        let style = theme.component("surface")
        let fill: DSFill = switch level {
        case .base: .surface
        case .raised: .raised
        case .sunken: .sunken
        case .inverse: .inverse
        }
        return DSBox(
            theme.fill(fill, stroke: style.stroke("stroke")),
            radius: style.radius("radius"),
            elevation: level == .raised ? style.elevation("elevation") : .none
        )
    }
}

public enum DSSurfaceLevel: String, CaseIterable, Sendable { case base, raised, sunken, inverse }
