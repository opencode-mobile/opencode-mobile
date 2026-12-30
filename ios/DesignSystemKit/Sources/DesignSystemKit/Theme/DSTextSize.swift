import SwiftUI

/// How large the library draws text: "Text size and lines" in the spec. It is the app's to say, on the theme host.
public enum DSTextSize: Equatable, Sendable {
    /// Text follows Dynamic Type, without a limit.
    case system
    /// Every size, line height and tracking is multiplied by this, a number above 0, and Dynamic Type is not looked at again. For an
    /// app that keeps text at a fixed size or stops at a largest one: it passes the number it draws its own text with.
    case given(CGFloat)
}

/// How far given text may grow in a part that has room for no more, as `dynamicTypeSize(_:)` holds the system's.
struct DSTextBounds: Equatable {
    var least: CGFloat = 0
    var most = CGFloat.infinity

    func holding(_ scale: CGFloat) -> CGFloat { min(most, max(least, scale)) }
    func atMost(_ scale: CGFloat) -> DSTextBounds { DSTextBounds(least: min(least, scale), most: min(most, scale)) }
}

extension EnvironmentValues {
    @Entry var dsTextBounds = DSTextBounds()

    /// What text is multiplied by here. Nil where it follows the system.
    var dsGivenTextScale: CGFloat? {
        guard case let .given(scale) = dsTheme.textSize else { return nil }
        return dsTextBounds.holding(scale)
    }
}

/// `ScaledMetric` for everything that goes by the size of text: with the scale the host gives in place of the system's.
@propertyWrapper
struct DSScaledMetric: DynamicProperty {
    @ScaledMetric private var system: CGFloat
    @Environment(\.dsGivenTextScale) private var given
    private let usual: CGFloat

    init(wrappedValue: CGFloat, relativeTo style: Font.TextStyle = .body) {
        usual = wrappedValue
        _system = ScaledMetric(wrappedValue: wrappedValue, relativeTo: style)
    }

    var wrappedValue: CGFloat { given.map { usual * $0 } ?? system }
}

/// `dynamicTypeSize` for a layout that changes with the size of text: the one that text is drawn at.
@propertyWrapper
struct DSDrawnTextSize: DynamicProperty {
    @Environment(\.dynamicTypeSize) private var system
    @Environment(\.dsGivenTextScale) private var given

    var wrappedValue: DynamicTypeSize { given.map(DynamicTypeSize.init(dsScale:)) ?? system }
}

extension DynamicTypeSize {
    /// How much body text grows.
    var dsScale: CGFloat {
        let size: CGFloat = switch self {
        case .xSmall: 14
        case .small: 15
        case .medium: 16
        case .large: 17
        case .xLarge: 19
        case .xxLarge: 21
        case .xxxLarge: 23
        case .accessibility1: 28
        case .accessibility2: 33
        case .accessibility3: 40
        case .accessibility4: 47
        case .accessibility5: 53
        @unknown default: 17
        }
        return size / 17
    }

    /// The largest size at which text is no larger than `dsScale` makes it.
    init(dsScale scale: CGFloat) {
        self = Self.allCases.last { $0.dsScale <= scale + 0.01 } ?? .xSmall
    }
}

extension View {
    /// Text inside grows no further than at this size, whoever says how large it is.
    func dsTextSize(atMost size: DynamicTypeSize) -> some View {
        dynamicTypeSize(...size).transformEnvironment(\.dsTextBounds) { $0 = $0.atMost(size.dsScale) }
    }

    /// Nothing inside grows with the text.
    func dsUsualTextSize() -> some View {
        dynamicTypeSize(.large).environment(\.dsTextBounds, DSTextBounds(least: 1, most: 1))
    }

    /// For a control of the system, which knows Dynamic Type alone.
    func dsSystemTextSize() -> some View { modifier(DSSystemTextSize()) }
}

private struct DSSystemTextSize: ViewModifier {
    @DSDrawnTextSize private var size

    func body(content: Content) -> some View { content.dynamicTypeSize(size) }
}
