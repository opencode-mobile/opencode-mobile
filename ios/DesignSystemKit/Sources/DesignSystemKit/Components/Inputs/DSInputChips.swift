import SwiftUI

/// One name in Input Chips.
public struct DSInputToken: Hashable, Identifiable, Sendable {
    public let label: String
    public let icon: DSGlyph?
    public var id: String { label }

    public init(_ label: String, icon: DSGlyph? = nil) {
        self.label = label
        self.icon = icon
    }
}

/// A text field that turns what is typed into chips that can be removed, such as recipients or tags.
///
/// Return, a comma or leaving the field makes a chip. With a keyboard, Backspace or the arrow towards the start goes from
/// the start of the text to the last chip; there Backspace or Delete removes it. The cursor stays in the field meanwhile,
/// as in the system's own fields for recipients, so typing goes on at any time.
public struct DSInputChips: View {
    @Binding private var tokens: [DSInputToken]
    private let outerValue: Binding<String>?
    private let placeholder: String
    private let isError: Bool
    private let look: DSChipsLook?
    private let label: String?
    private let removeLabel: (String) -> String
    @State private var ownValue = ""
    @State private var isFocused = false
    /// The chip the keyboard is on.
    @State private var held: Int?
    @DSFieldTheme private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsFormContext) private var form

    /// `value` is the text being typed; without a binding the field keeps it. `removeLabel` is what VoiceOver reads for the
    /// button of a chip, from its name. The label falls back to the Form Field's, then to the placeholder.
    public init(
        tokens: Binding<[DSInputToken]>,
        value: Binding<String>? = nil,
        placeholder: String = "",
        isError: Bool = false,
        look: DSChipsLook? = nil,
        accessibilityLabel: String? = nil,
        removeLabel: @escaping (_ name: String) -> String
    ) {
        _tokens = tokens
        outerValue = value
        self.placeholder = placeholder
        self.isError = isError
        self.look = look
        label = accessibilityLabel
        self.removeLabel = removeLabel
    }

    public var body: some View {
        let style = theme.component("inputChips", look: look)
        var field = DSFieldLook(input: theme.component("textInput"))
        let _ = field.ground = style.option("fieldFill", as: DSFieldLook.Ground.self)
        let padY = max(theme.space.xs, (field.height - style.size("height")) / 2)
        let padX = field.field == .underlined ? 0 : field.padX
        var look = field
        let _ = (look.padX, look.isGround) = (0, true)
        let isActive = isFocused || previewState == .focused
        DSTokenFlow(gap: style.space("gap"), lineGap: theme.space.xs, least: theme.size.touch * 2.5) {
            ForEach(Array(tokens.enumerated()), id: \.element.id) { index, token in chip(token, at: index, style) }
            text(field)
                .padding(.leading, tokens.isEmpty ? 0 : theme.space.xs)
                .frame(minHeight: style.size("height"))
                .layoutValue(key: DSTokenFlow.IsField.self, value: true)
        }
        .padding(.leading, tokens.isEmpty ? padX : min(max(theme.space.xs, min(padY, padX)), padX))
        .padding(.trailing, padX)
        .padding(.vertical, padY)
        .dsFieldFrame(look, DSFieldStatus(isActive: isActive, isError: isError || form?.isError == true))
        .dsFieldTap {
            held = nil
            isFocused = true
        }
        .dsDimsWhenDisabled()
        .accessibilityElement(children: .contain)
        .onChange(of: isFocused) { if !isFocused { finish() } }
        .onChange(of: tokens) { if let held, held >= tokens.count { self.held = nil } }
    }

    private var value: Binding<String> { outerValue ?? $ownValue }
    private var name: String { label ?? form?.label ?? placeholder }

    // MARK: Chips

    private func chip(_ token: DSInputToken, at index: Int, _ style: DSComponentStyle) -> some View {
        // A ghost has no shape to close.
        let word = style.option("fill") == "ghost" ? DSFill.tonal : style.fill("fill")
        let fill = theme.fill(word, stroke: style.stroke("stroke"))
        return HStack(spacing: theme.space.xs) {
            HStack(spacing: theme.space.xs) {
                if let icon = token.icon { DSIcon(icon, size: .small) }
                Text(token.label).dsTextStyle(style.text("text")).lineLimit(1)
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(token.label)
            Button { remove(index, isHeld: false) } label: {
                DSIcon(.close, size: .small)
                    .padding(.horizontal, theme.space.sm)
                    .frame(maxHeight: .infinity)
            }
            .buttonStyle(DSInsetPressableStyle(box: DSBox(.plain(fill.content), radius: style.radius("radius"))))
            .dsPreviewState(nil)
            .dsTouchGap(horizontal: 0)
            .accessibilityLabel(removeLabel(token.label))
        }
        .padding(.leading, theme.space.md)
        .frame(minHeight: style.size("height"))
        .fixedSize(horizontal: false, vertical: true)
        .dsBox(DSBox(fill, radius: style.radius("radius")))
        .dsFocusRing(radius: style.radius("radius"), isFocused: held == index)
        .environment(\.dsPreviewState, nil)
        .accessibilityElement(children: .contain)
        // VoiceOver hears the name of the list when it comes to the first of them.
        .accessibilityLabel(index == 0 ? name : "")
    }

    private func remove(_ index: Int, isHeld: Bool) {
        guard tokens.indices.contains(index) else { return }
        tokens.remove(at: index)
        // On to the next one, or to the field after the last.
        hold(isHeld && index < tokens.count ? index : nil)
        if !isHeld { isFocused = true }
    }

    private func hold(_ index: Int?) {
        held = index
        if let index { AccessibilityNotification.Announcement(removeLabel(tokens[index].label)).post() }
    }

    private func holdLast() -> Bool {
        guard !tokens.isEmpty else { return false }
        hold(tokens.count - 1)
        return true
    }

    // MARK: Text

    @ViewBuilder private func text(_ look: DSFieldLook) -> some View {
        #if os(iOS)
            DSNativeField(
                text: Binding { value.wrappedValue } set: { edit($0) }, isFocused: $isFocused, style: look.text, color: theme.colors.text,
                // Without a cursor while the keyboard is on a chip.
                tint: held == nil ? theme.colors.accentText : .clear, label: name,
                hint: [form?.requirement, form?.note].compactMap(\.self).filter { !$0.isEmpty }.joined(separator: ". "), keys: keys
            )
            .overlay(alignment: .leading) { prompt(look) }
        #else
            Text(value.wrappedValue).dsTextStyle(look.text).frame(maxWidth: .infinity, alignment: .leading).overlay(alignment: .leading) { prompt(look) }
        #endif
    }

    @ViewBuilder private func prompt(_ look: DSFieldLook) -> some View {
        if value.wrappedValue.isEmpty {
            theme.placeholder(placeholder, look).dsTextStyle(look.text).lineLimit(1).allowsHitTesting(false).accessibilityHidden(true)
        }
    }

    private var keys: DSNativeFieldKeys {
        var keys = DSNativeFieldKeys()
        keys.isHoldingKeys = held != nil
        keys.onReturn = {
            // An empty field has nothing to add, so Return puts the keyboard away.
            if value.wrappedValue.isEmpty { isFocused = false } else { finish() }
        }
        keys.onBackspaceAtStart = holdLast
        keys.onArrow = { direction in
            guard let held else { return direction < 0 && holdLast() }
            let next = held + direction
            hold(next >= tokens.count ? nil : max(0, next))
            return true
        }
        keys.onHeldKey = { key in
            guard let held else { return false }
            switch key {
            case .remove, .press: remove(held, isHeld: true)
            case .other: self.held = nil
            }
            return key != .other
        }
        return keys
    }

    private func edit(_ typed: String) {
        held = nil
        if typed.contains(",") { add(typed) } else { value.wrappedValue = typed }
    }

    private func finish() {
        held = nil
        if !value.wrappedValue.isEmpty { add(value.wrappedValue) }
    }

    private func add(_ typed: String) {
        value.wrappedValue = ""
        let new = Self.names(in: typed, besides: tokens.map(\.label))
        if !new.isEmpty { tokens += new.map { DSInputToken($0) } }
    }

    /// The names between commas, without the spaces round them and without those that are there already, in any case.
    static func names(in typed: String, besides known: [String]) -> [String] {
        var seen = Set(known.map { $0.lowercased() })
        return typed.split(whereSeparator: { $0 == "," || $0.isNewline }).map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty && seen.insert($0.lowercased()).inserted }
    }
}

/// Chips with a text field after the last one, which goes to a line of its own when less than `least` is left for it.
struct DSTokenFlow: Layout {
    struct IsField: LayoutValueKey { static let defaultValue = false }

    let gap: CGFloat
    let lineGap: CGFloat
    let least: CGFloat

    private func frames(_ subviews: Subviews, width: CGFloat) -> [CGRect] {
        var frames: [CGRect] = [], origin = CGPoint.zero, line = 0
        func endLine() {
            let height = frames[line...].map(\.height).max() ?? 0
            for index in frames.indices[line...] { frames[index].origin.y = origin.y + (height - frames[index].height) / 2 }
            origin = CGPoint(x: 0, y: origin.y + height + lineGap)
            line = frames.count
        }
        for view in subviews {
            let isField = view[IsField.self]
            var size = isField ? CGSize(width: min(least, width), height: 0) : view.sizeThatFits(.unspecified)
            size.width = min(size.width, width)
            if origin.x > 0, origin.x + size.width > width + 0.01 { endLine() }
            if isField { size.width = width - origin.x }
            size.height = view.sizeThatFits(ProposedViewSize(width: size.width, height: nil)).height
            frames.append(CGRect(origin: origin, size: size))
            origin.x += size.width + gap
        }
        if line < frames.count { endLine() }
        return frames
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.width.flatMap { $0.isFinite ? $0 : nil } ?? least * 2
        return CGSize(width: width, height: frames(subviews, width: width).map(\.maxY).max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for (view, frame) in zip(subviews, frames(subviews, width: bounds.width)) {
            view.place(at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY), proposal: ProposedViewSize(frame.size))
        }
    }
}
