import SwiftUI

/// A short code, one digit per cell. It is one text field: a pasted code, one the keyboard offers from a message and a
/// password manager fill it at once. The cells only draw it.
public struct DSCodeInput: View {
    public enum Length: String, CaseIterable, Sendable {
        case six, four

        var count: Int { self == .six ? 6 : 4 }
    }

    public enum Kind: String, CaseIterable, Sendable { case digits, secure }
    private enum Split: String, CaseIterable { case none, middle }
    private enum DotColor: String, CaseIterable { case text, success }

    @Binding private var value: String
    private let length: Length
    private let kind: Kind
    private let isError: Bool
    private let label: String?
    private let outerFocus: Binding<Bool>?
    private let onComplete: (String) -> Void
    @State private var ownFocus = false
    /// The value the error was about. The first change clears it.
    @State private var wrongValue: String?
    @DSFieldTheme private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsFormContext) private var form

    /// - Parameters:
    ///   - isError: Whether this value is wrong. A Form Field with an error says so too. The first change clears the look.
    ///   - isFocused: Lets the screen put the cursor here.
    ///   - onComplete: Runs once when a person fills the last cell.
    public init(
        value: Binding<String>,
        length: Length = .six,
        kind: Kind = .digits,
        isError: Bool = false,
        isFocused: Binding<Bool>? = nil,
        accessibilityLabel: String? = nil,
        onComplete: @escaping (String) -> Void = { _ in }
    ) {
        _value = value
        self.length = length
        self.kind = kind
        self.isError = isError
        outerFocus = isFocused
        label = accessibilityLabel
        self.onComplete = onComplete
    }

    public var body: some View {
        let style = theme.component("codeInput")
        Group {
            if style.option("field") == "dots" { dots(style) } else { cells(style, DSFieldLook(cell: style)) }
        }
            .accessibilityHidden(true)
            .overlay { field(style.text("text")) }
            .dsDimsWhenDisabled()
            .dsHaptic(.rejected, isWrong) { !$0 && $1 }
            .onChange(of: isWrong, initial: true) { wrongValue = isWrong ? digits : nil }
    }

    /// The digits of the value, no more than there are cells.
    private var digits: String { Self.digits(in: value, atMost: length.count) }
    private var isWrong: Bool { isError || form?.isError == true }
    private var showsError: Bool { isWrong && (wrongValue == nil || wrongValue == digits) }
    private var isActive: Bool { (outerFocus?.wrappedValue ?? ownFocus) || previewState == .focused }

    static func digits(in text: String, atMost count: Int) -> String {
        String(text.compactMap { $0.wholeNumberValue.flatMap { (0 ... 9).contains($0) ? Character(String($0)) : nil } }.prefix(count))
    }

    private func cells(_ style: DSComponentStyle, _ look: DSFieldLook) -> some View {
        let digits = Array(digits), count = length.count
        let current = isActive ? min(digits.count, count - 1) : nil
        let isSplit = style.option("split", as: Split.self) == .middle
        return DSCodeCells(gap: style.space("gap"), split: isSplit ? theme.space.md : 0, widest: look.height * 1.2) {
            ForEach(0 ..< count, id: \.self) { index in
                let digit = index < digits.count ? digits[index] : nil
                Text(verbatim: digit.map { kind == .secure ? "\u{2022}" : String($0) } ?? " ")
                    .monospacedDigit()
                    .dsTextStyle(look.text)
                    .lineLimit(1)
                    // Narrow cells cut nothing: at the largest text the digit gets as small as the cell needs.
                    .minimumScaleFactor(0.5)
                    .overlay { if index == current, digit == nil { DSCaret() } }
                    .padding(.vertical, theme.space.xs)
                    .dsFieldFrame(look, DSFieldStatus(isActive: index == current, isError: showsError))
            }
        }
        .environment(\.layoutDirection, .leftToRight)
        // The cells stand at the start of the line, in either direction.
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    /// No cells and no digits: how many there are, and never which. The next one has the focus line.
    private func dots(_ style: DSComponentStyle) -> some View {
        let typed = digits.count, count = length.count, current = isActive ? min(typed, count - 1) : nil
        let isSplit = style.option("split", as: Split.self) == .middle
        let ink = showsError ? theme.colors.danger : style.option("dotColor", as: DotColor.self) == .success ? theme.colors.success : theme.colors.text
        let line = max(style.stroke("stroke"), theme.stroke.thin), focus = style.stroke("focusStroke")
        return HStack(spacing: style.space("gap")) {
            ForEach(0 ..< count, id: \.self) { index in
                Group {
                    if index < typed {
                        Circle().fill(ink)
                    } else {
                        let color = showsError ? theme.colors.danger : index == current ? theme.colors.focus : theme.colors.borderControl
                        Circle().strokeBorder(color, lineWidth: index == current ? max(line, focus) : line)
                    }
                }
                .dsIconFrame(theme.size.iconSm)
                .padding(.leading, isSplit && index == count / 2 ? theme.space.md : 0)
            }
        }
        .environment(\.layoutDirection, .leftToRight)
        .frame(maxWidth: .infinity, minHeight: theme.size.touch)
    }

    @ViewBuilder private func field(_ text: DSTextStyle) -> some View {
        #if os(iOS)
            DSNativeField(
                text: Binding { digits } set: { edit($0) }, isFocused: outerFocus ?? $ownFocus, kind: .code(isSecure: kind == .secure), style: text,
                color: .clear, label: label ?? form?.label ?? "", hint: [form?.requirement, form?.note].compactMap(\.self).joined(separator: ". ")
            )
        #endif
    }

    private func edit(_ typed: String) {
        let old = digits, new = Self.digits(in: typed, atMost: length.count)
        guard new != old else { return }
        wrongValue = ""
        value = new
        if new.count == length.count, old.count < new.count || old != new { onComplete(new) }
    }
}

/// Where the next digit goes.
private struct DSCaret: View {
    @DSFieldTheme private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    @Environment(\.dsHoldsStill) private var holdsStill

    var body: some View {
        let isStill = reducesMotion || holdsStill
        TimelineView(.periodic(from: .now, by: isStill ? 3600 : theme.motion.seconds(.slow) * 1.5)) { timeline in
            let isOn = isStill || Int(timeline.date.timeIntervalSinceReferenceDate / (theme.motion.seconds(.slow) * 1.5)).isMultiple(of: 2)
            Rectangle().fill(theme.colors.focus).frame(width: theme.stroke.thick).opacity(isOn ? 1 : 0)
        }
    }
}

/// Cells that share the width and stay narrower than `widest`, with some more room in the middle.
private struct DSCodeCells: Layout {
    let gap: CGFloat
    let split: CGFloat
    let widest: CGFloat

    private func side(_ width: CGFloat?, _ count: Int) -> CGFloat {
        guard let width, width.isFinite, count > 0 else { return widest }
        return max(0, min(widest, (width - gap * CGFloat(count - 1) - split) / CGFloat(count)))
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let side = side(proposal.width, subviews.count)
        let height = subviews.map { $0.sizeThatFits(ProposedViewSize(width: side, height: nil)).height }.max() ?? 0
        return CGSize(width: side * CGFloat(subviews.count) + gap * CGFloat(max(0, subviews.count - 1)) + split, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let side = side(bounds.width, subviews.count)
        for index in subviews.indices {
            let x = CGFloat(index) * (side + gap) + (index >= subviews.count / 2 ? split : 0)
            subviews[index].place(at: CGPoint(x: bounds.minX + x, y: bounds.minY), proposal: ProposedViewSize(width: side, height: bounds.height))
        }
    }
}
