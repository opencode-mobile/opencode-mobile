import SwiftUI

/// One step of a Step List.
public struct DSStep: Sendable {
    public enum State: String, CaseIterable, Sendable { case done, current, upcoming, failed }

    let title: String
    let text: String?
    let state: State

    /// `body` shows in a vertical list only.
    public init(_ title: String, body: String? = nil, state: State) {
        self.title = title
        text = body
        self.state = state
    }
}

/// Steps in order, each done, current or still to do.
public struct DSStepList: View {
    public enum Axis: String, CaseIterable, Sendable { case vertical, horizontal }

    private let steps: [DSStep]
    private let axis: Axis
    private let stateLabel: (DSStep.State) -> String
    @Environment(\.dsTheme) private var theme
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    /// VoiceOver reads what `stateLabel` gives for a step's state after its number.
    public init(_ steps: [DSStep], axis: Axis = .vertical, stateLabel: @escaping (DSStep.State) -> String) {
        self.steps = steps
        self.stateLabel = stateLabel
        self.axis = axis
    }

    public var body: some View {
        let style = theme.component("stepList")
        // Side by side, the accessibility text sizes would leave a few letters per step.
        if axis == .vertical || dynamicTypeSize.isAccessibilitySize {
            VStack(alignment: .leading, spacing: 0) {
                ForEach(steps.indices, id: \.self) { vertical($0, style) }
            }
            .accessibilityElement(children: .contain)
        } else {
            HStack(alignment: .top, spacing: theme.space.xs) {
                ForEach(steps.indices, id: \.self) { horizontal($0, style) }
            }
            .accessibilityElement(children: .contain)
        }
    }

    private func vertical(_ index: Int, _ style: DSComponentStyle) -> some View {
        let step = steps[index]
        let isLast = index == steps.count - 1
        let marker = style.option("marker", as: DSStepMarker.Kind.self)
        return HStack(alignment: .top, spacing: theme.space.md) {
            VStack(spacing: theme.space.xs) {
                DSStepMarker(kind: marker, number: index + 1, state: step.state, stroke: style.stroke("stroke"))
                if !isLast { DSStepConnector(axis: .vertical, isDone: step.state == .done) }
            }
            // A dot is shorter than its title's first line, so centre it on that line.
            .padding(.top, marker == .dot ? theme.space.xs : 0)
            VStack(alignment: .leading, spacing: 0) {
                title(step, theme.type.bodyStrong)
                if let text = step.text { DSText(text, role: .caption, tone: .muted) }
            }
            .multilineTextAlignment(.leading)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.bottom, isLast ? 0 : theme.space.lg)
        }
        // Lets the connector take the height of the text and no more.
        .fixedSize(horizontal: false, vertical: true)
        .modifier(DSStepAccessibility(words: [step.title, step.text], number: index + 1, stateLabel: stateLabel(step.state)))
    }

    private func horizontal(_ index: Int, _ style: DSComponentStyle) -> some View {
        let step = steps[index]
        let marker = style.option("marker", as: DSStepMarker.Kind.self)
        return VStack(alignment: .leading, spacing: theme.space.sm) {
            HStack(spacing: theme.space.xs) {
                DSStepMarker(kind: marker, number: index + 1, state: step.state, stroke: style.stroke("stroke"))
                if index < steps.count - 1 { DSStepConnector(axis: .horizontal, isDone: step.state == .done) }
            }
            title(step, theme.type.label).multilineTextAlignment(.leading)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .modifier(DSStepAccessibility(words: [step.title], number: index + 1, stateLabel: stateLabel(step.state)))
    }

    private func title(_ step: DSStep, _ style: DSTextStyle) -> some View {
        let color = switch step.state {
        case .done, .current: theme.colors.text
        case .upcoming: theme.colors.textMuted
        case .failed: theme.content(.dangerText, .word)
        }
        return DSWords(step.title, style).foregroundStyle(color)
    }
}

/// Reads one step as the words it shows, then its number and state.
private struct DSStepAccessibility: ViewModifier {
    let words: [String?]
    let number: Int
    let stateLabel: String

    func body(content: Content) -> some View {
        content
            .accessibilityElement(children: .ignore)
            .accessibilityAddTraits(.isStaticText)
            .accessibilityLabel(words.compactMap(\.self).joined(separator: ", "))
            .accessibilityValue("\(number), \(stateLabel)")
    }
}

private struct DSStepMarker: View {
    enum Kind: String, CaseIterable { case dot, number, icon }

    let kind: Kind
    let number: Int
    let state: DSStep.State
    let stroke: CGFloat
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let side = kind == .dot ? theme.space.md : theme.size.iconMd + theme.space.sm
        inside
            .modifier(DSStepMarkerFrame(side: side, isDot: kind == .dot))
            .dsBox(DSBox(fill, radius: theme.shape.full))
    }

    @ViewBuilder private var inside: some View {
        switch kind {
        case .dot: Color.clear.frame(width: 0, height: 0)
        case .number: Text(number, format: .number).dsTextStyle(theme.type.labelSmall)
        case .icon:
            switch state {
            case .done: DSIcon(.check, size: .small)
            case .failed: DSIcon(.close, size: .small)
            case .current: dsShape(theme.shape.full).frame(width: theme.space.sm, height: theme.space.sm)
            case .upcoming: Color.clear.frame(width: 0, height: 0)
            }
        }
    }

    private var fill: DSFillStyle {
        switch state {
        case .done:
            // Inverse and not primary: a theme may use one colour for primary and accent.
            return theme.fill(.inverse)
        case .current: return theme.fill(.solid, tone: .accent, stroke: stroke)
        case .failed: return theme.fill(.solid, tone: .danger, stroke: stroke)
        case .upcoming:
            var fill = theme.fill(.outline, stroke: stroke)
            fill.content = theme.colors.textMuted
            return fill
        }
    }
}

/// The line from one marker to the next.
private struct DSStepConnector: View {
    private enum Connector: String, CaseIterable { case line, dashed, none }

    let axis: DSStepList.Axis
    let isDone: Bool
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("stepList")
        let width = style.stroke("stroke")
        let connector = style.option("connector", as: Connector.self)
        if connector != .none, width > 0 {
            DSStepLine(axis: axis)
                .stroke(
                    isDone ? theme.colors.surfaceInverse : theme.colors.borderStrong,
                    style: StrokeStyle(lineWidth: width, dash: connector == .dashed ? [width * 2, width * 1.5] : [])
                )
                // Takes the room that is left. A shape's own ideal length would push the steps apart.
                .frame(idealWidth: 0, idealHeight: 0)
                .frame(width: axis == .vertical ? width : nil, height: axis == .vertical ? nil : width)
        }
    }
}

private struct DSStepLine: Shape {
    let axis: DSStepList.Axis

    func path(in rect: CGRect) -> Path {
        Path { path in
            path.move(to: axis == .vertical ? CGPoint(x: rect.midX, y: rect.minY) : CGPoint(x: rect.minX, y: rect.midY))
            path.addLine(to: axis == .vertical ? CGPoint(x: rect.midX, y: rect.maxY) : CGPoint(x: rect.maxX, y: rect.midY))
        }
    }
}

/// A dot is a mark of one size; a marker with something inside grows with it.
private struct DSStepMarkerFrame: ViewModifier {
    let side: CGFloat
    let isDot: Bool

    func body(content: Content) -> some View {
        if isDot { content.frame(width: side, height: side) } else { content.dsIconFrame(side) }
    }
}
