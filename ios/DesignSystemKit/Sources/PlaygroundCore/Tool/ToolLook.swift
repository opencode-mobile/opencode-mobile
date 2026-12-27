import DesignSystemKit
import SwiftUI

/// The playground's own colours, from `shared/design-system/playground.md`. They follow the mode and never the style.
public enum ToolColor: String, CaseIterable, ShapeStyle {
    case page, side, raised, text, muted, faint, line, edge, hover, fill, focus, danger

    /// `#RRGGBB`, with the opacity as two more digits.
    private var hex: (light: String, dark: String) {
        switch self {
        case .page: ("#FFFFFF", "#0C0C0D")
        case .side: ("#FAFAFA", "#0C0C0D")
        case .raised: ("#FFFFFF", "#38383D")
        case .text: ("#111113", "#EDEDEF")
        case .muted: ("#52525B", "#A1A1AA")
        case .faint: ("#6B6B74", "#85858F")
        case .line: ("#00000014", "#FFFFFF14")
        case .edge: ("#00000024", "#FFFFFF2E")
        case .hover: ("#0000000A", "#FFFFFF0D")
        case .fill: ("#00000012", "#FFFFFF17")
        case .focus: ("#7C3AED", "#A78BFA")
        case .danger: ("#B42318", "#FF9B93")
        }
    }

    public func value(isDark: Bool) -> DSColorValue {
        guard let value = DSColorValue(hex: isDark ? hex.dark : hex.light) else { preconditionFailure("not a colour: \(self)") }
        return value
    }

    public func resolve(in environment: EnvironmentValues) -> Color {
        let value = value(isDark: environment.colorScheme == .dark)
        return Color(.sRGB, red: value.red, green: value.green, blue: value.blue, opacity: value.alpha)
    }
}

/// The playground's own text: size, line height and weight in the system's font.
public enum ToolType: CaseIterable, Sendable {
    case display, title, heading, body, ui, strong, caption, label, code

    var size: CGFloat {
        switch self {
        case .display: 24
        case .title: 20
        case .heading: 16
        case .body: 14
        case .ui, .strong: 13
        case .caption, .label, .code: 12
        }
    }

    var line: CGFloat {
        switch self {
        case .display: 32
        case .title: 28
        case .heading: 24
        case .body, .ui, .strong: 20
        case .caption, .label, .code: 16
        }
    }

    var weight: Font.Weight {
        switch self {
        case .display, .title, .heading: .semibold
        case .strong, .label: .medium
        case .body, .ui, .caption, .code: .regular
        }
    }

    /// The system's text this one grows with.
    var reference: Font.TextStyle {
        switch self {
        case .display, .title: .title2
        case .caption, .label, .code: .caption
        default: .body
        }
    }
}

/// Sizes the playground draws itself with.
public enum ToolSize {
    public static let control: CGFloat = 6
    public static let track: CGFloat = 8
    public static let stage: CGFloat = 10
    /// What a finger can hit, whatever the control looks like.
    public static let touch: CGFloat = 44
    public static let glyph: CGFloat = 16
    public static let chevron: CGFloat = 12
}

public extension View {
    /// Draws text as the playground's own.
    func tool(_ type: ToolType, _ color: ToolColor = .text) -> some View { modifier(ToolText(type: type)).foregroundStyle(color) }
}

private struct ToolText: ViewModifier {
    let type: ToolType
    @ScaledMetric private var size: CGFloat

    /// The height the system gives a line of its font, as a part of its size.
    private static let natural: CGFloat = 1.193

    init(type: ToolType) {
        self.type = type
        _size = ScaledMetric(wrappedValue: type.size, relativeTo: type.reference)
    }

    func body(content: Content) -> some View {
        let extra = max(0, size * (type.line / type.size - Self.natural))
        content
            .font(.system(size: size, weight: type.weight, design: type == .code ? .monospaced : .default))
            .tracking(0)
            .textCase(nil)
            .lineSpacing(extra)
            .padding(.vertical, extra / 2)
    }
}

/// A glyph of the library with the playground's own line, in the current foreground style. It grows with the text beside it.
public struct ToolGlyph: View {
    private let glyph: DSGlyph
    @ScaledMetric private var side: CGFloat

    public init(_ glyph: DSGlyph, side: CGFloat = ToolSize.glyph) {
        self.glyph = glyph
        _side = ScaledMetric(wrappedValue: side, relativeTo: .body)
    }

    public var body: some View { DSPlainGlyph(glyph, side: side, line: 1.5 * side / ToolSize.glyph) }
}
