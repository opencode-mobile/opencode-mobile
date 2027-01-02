import SwiftUI

/// A picture and what stands on it: a Picture Overlay, and the picture of a Media Header.
///
/// The words are drawn on a shade at one edge, past the corners there, or under the picture in the page's own colours when
/// they are too many for it. With an `action` the picture and its words are one button, called `name`.
struct DSOverlaidPicture<Picture: View, Words: View>: View {
    var isDark = true
    var fades = true
    var wordsAtTop = false
    let padX: CGFloat
    let padTop: CGFloat
    let padBottom: CGFloat
    /// The height of something else that stands at the top, such as the buttons of a bar.
    var topRow: CGFloat = 0
    /// How far words under the picture stand in from its sides.
    var outside: CGFloat = 0
    /// The corners of a page that rises over the end of the picture by as much.
    var pageRadius: CGFloat = 0
    /// Whether the picture runs out into the page. The words are then in the page's own mode.
    var runsOut = false
    /// A colour that the picture runs out into, before that runs out into the page.
    var tint: Color?
    /// Top start, top end, bottom start and bottom end.
    var corners: [AnyView?] = []
    var hasWords = true
    var indicator: DSPageIndicator?
    var name: String?
    var action: (() -> Void)?
    @ViewBuilder let picture: Picture
    /// `isOn` is false for the ones under the picture.
    @ViewBuilder let words: (_ isOn: Bool) -> Words
    @State private var radius: CGFloat = 0
    @State private var height: CGFloat = 0
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let fade = fades ? theme.space.xxl : 0, isButton = action != nil
        DSOverlaidLayout(
            atTop: wordsAtTop, padX: padX, padTop: padTop, padBottom: padBottom, gap: theme.space.sm, fade: fade, page: pageRadius > 0 ? pageRadius : theme.space.xxl, topRow: topRow, outside: outside, tintReach: theme.size.touch * 3
        ) {
            if let tint, runsOut {
                // Behind what stands under the picture.
                LinearGradient(colors: [tint, tint.opacity(0)], startPoint: .top, endPoint: .bottom)
                    .allowsHitTesting(false).accessibilityHidden(true)
                    .layoutValue(key: DSOverlaidPart.self, value: .tint)
            }
            picture
                .onPreferenceChange(DSPictureRadius.self) { found in Task { @MainActor in radius = found } }
                .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
                .dsHidesContent(isButton)
                .accessibilitySortPriority(10)
                .layoutValue(key: DSOverlaidPart.self, value: .picture)
            if hasWords {
                DSPictureShade(atTop: wordsAtTop, fade: fade, radius: radius, picture: height, tint: runsOut ? tint : nil)
                    .modifier(DSOnPicture(isDark: isDark && !runsOut))
                    .layoutValue(key: DSOverlaidPart.self, value: .shade)
                // The first, or without any height the second.
                ViewThatFits(in: .vertical) {
                    words(true).fixedSize(horizontal: false, vertical: true).modifier(DSOnPicture(isDark: isDark && !runsOut))
                    words(false).fixedSize(horizontal: false, vertical: true)
                }
                .accessibilityElement(children: .contain)
                .accessibilityHidden(isButton)
                .accessibilitySortPriority(9)
                .layoutValue(key: DSOverlaidPart.self, value: .words)
            }
            if pageRadius > 0 || runsOut {
                DSRisingPage(radius: pageRadius, tint: tint).accessibilityHidden(true).allowsHitTesting(false).layoutValue(key: DSOverlaidPart.self, value: .page)
            }
            if let action {
                Button(action: action) { Color.clear }
                    .buttonStyle(.dsPressable(DSBox(theme.fill(.ghost), radius: radius)))
                    .accessibilityLabel(name ?? "")
                    .accessibilitySortPriority(10)
                    .layoutValue(key: DSOverlaidPart.self, value: .press)
            }
            ForEach(corners.indices, id: \.self) { index in
                if let corner = corners[index] {
                    DSFlow(gap: theme.space.xs, alignsToEnd: index % 2 == 1) { corner }
                        .dsTouchGap(horizontal: theme.space.xs, vertical: theme.space.xs)
                        .modifier(DSOnPicture(isDark: isDark))
                        .accessibilityElement(children: .contain)
                        .accessibilitySortPriority(Double(8 - index))
                        .layoutValue(key: DSOverlaidPart.self, value: .corner(index))
                }
            }
            if let indicator {
                // On the shade of the words, or without any height on a pill.
                ViewThatFits(in: .vertical) {
                    indicator.fixedSize()
                    indicator.fixedSize().dsPicturePill()
                }
                .allowsHitTesting(false)
                .modifier(DSOnPicture(isDark: isDark))
                .accessibilitySortPriority(4)
                .layoutValue(key: DSOverlaidPart.self, value: .indicator)
            }
        }
        .accessibilityElement(children: .contain)
    }
}

/// The page over the end of the picture: with round corners, or, without a radius, out of nothing.
private struct DSRisingPage: View {
    let radius: CGFloat
    let tint: Color?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsScreenColor) private var screenColor

    var body: some View {
        let color = tint ?? screenColor ?? theme.colors.bg
        if radius > 0 {
            UnevenRoundedRectangle(topLeadingRadius: radius, topTrailingRadius: radius, style: .continuous).fill(color)
        } else {
            LinearGradient(colors: [color.opacity(0), color], startPoint: .top, endPoint: .bottom)
        }
    }
}

/// The colours of what stands on a picture, and a fill under each part of it.
struct DSOnPicture: ViewModifier {
    let isDark: Bool
    /// False for something that has left its picture, without being another view.
    var isOn = true
    @Environment(\.dsTheme) private var around
    @Environment(\.colorScheme) private var scheme
    @Environment(\.dsContentColor) private var contentColor

    func body(content: Content) -> some View {
        let isDark = isDark && isOn || around.isDark
        let theme = !isOn ? around : isDark == around.isDark ? around.offGlass : DSTheme(style: around.style, themeID: around.colorTheme.id, dark: isDark, textSize: around.textSize, library: around.library)
        content
            .foregroundStyle(theme.colors.text)
            .tint(theme.colors.accent)
            .environment(\.dsTheme, theme)
            .environment(\.dsContentColor, isOn ? nil : contentColor)
            .environment(\.colorScheme, isDark ? .dark : scheme)
            .environment(\.dsOver, isOn ? .picture : nil)
    }
}

extension DSTheme {
    /// What lies under words on a picture: "Words on a picture" in the spec.
    var pictureShade: Color { offGlass.colors.bg.opacity(Self.shadeStrength) }
}

extension View {
    /// The ground of something small on a picture that has no fill of its own.
    func dsPicturePill() -> some View { modifier(DSPicturePill()) }
}

private struct DSPicturePill: ViewModifier {
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        content
            .padding(.vertical, theme.space.xs)
            .padding(.horizontal, theme.space.sm)
            .background { dsShape(theme.shape.full).fill(theme.pictureShade).accessibilityHidden(true) }
    }
}

/// The radius of the picture that something stands on. An Image says it.
struct DSPictureRadius: PreferenceKey {
    static var defaultValue: CGFloat { 0 }
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value = max(value, nextValue()) }
}

private struct DSPictureShade: View {
    let atTop: Bool
    let fade: CGFloat
    /// The corners and the height of the picture, whose shape it stays in.
    let radius, picture: CGFloat
    let tint: Color?
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let shade = tint?.opacity(DSTheme.shadeStrength) ?? theme.pictureShade
        VStack(spacing: 0) {
            if atTop { shade }
            LinearGradient(colors: [shade.opacity(0), shade], startPoint: atTop ? .bottom : .top, endPoint: atTop ? .top : .bottom)
                // Gone too when there is no room for it, under a picture whose words have left.
                .frame(maxHeight: fade)
                .layoutPriority(1)
            if !atTop { shade }
        }
        .clipShape(PartOfPicture(atTop: atTop, radius: radius, height: picture))
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    private struct PartOfPicture: Shape {
        let atTop: Bool
        let radius, height: CGFloat

        func path(in rect: CGRect) -> Path {
            let height = max(height, rect.height)
            return dsShape(radius).path(in: CGRect(x: rect.minX, y: atTop ? rect.minY : rect.maxY - height, width: rect.width, height: height))
        }
    }
}

// MARK: Places

private struct DSOverlaidPart: LayoutValueKey {
    enum Part: Equatable { case picture, tint, shade, words, page, press, corner(Int), indicator }
    static let defaultValue = Part.picture
}

/// Where the words of a picture go.
struct DSPicturePlaces: Equatable {
    /// They take more than 60% of it, or leave the corners no room.
    var areUnder: Bool
    /// Their top on the picture.
    var words: CGFloat
    /// How far from the edge the shade reaches, without its fade.
    var shade: CGFloat

    /// For words this tall. `own` is what the parts at their edge take, with the padding and the gap after them, and `other`
    /// what those at the other edge do.
    init(height: CGFloat, words: CGFloat, own: CGFloat, other: CGFloat, gap: CGFloat, atTop: Bool) {
        areUnder = words > height * 0.6 || own + words + other > height
        self.words = atTop ? own : height - own - words
        shade = min(height, own + words + gap)
    }

    /// The most that each of two corners may take. When they would touch, one that fits in its half stays whole and the other
    /// has the rest. Beside something `between` them each has its own side.
    static func cornerWidths(start: CGFloat, end: CGFloat, between: CGFloat = 0, room: CGFloat, gap: CGFloat) -> [CGFloat] {
        if between > 0 { return Array(repeating: max(0, (room - between) / 2 - gap), count: 2) }
        guard start > 0, end > 0, start + gap + end > room else { return [room, room] }
        let half = max(0, (room - gap) / 2)
        return start <= half ? [start, room - gap - start] : end <= half ? [room - gap - end, end] : [half, half]
    }
}

private struct DSOverlaidLayout: Layout {
    let atTop: Bool
    let padX, padTop, padBottom, gap, fade, page, topRow, outside: CGFloat
    /// How far a tint goes on under the picture.
    let tintReach: CGFloat

    private struct Plan {
        var picture = CGSize.zero
        var corners: [Int: CGSize] = [:]
        var places: DSPicturePlaces?
        /// The size of the words where they are, and whether the indicator is on a pill.
        var words = CGSize.zero
        var hasPill = true
        var size = CGSize.zero
    }

    private func part(_ part: DSOverlaidPart.Part, _ subviews: Subviews) -> LayoutSubview? { subviews.first { $0[DSOverlaidPart.self] == part } }

    private func plan(_ proposal: ProposedViewSize, _ subviews: Subviews) -> Plan {
        var plan = Plan()
        plan.picture = part(.picture, subviews)?.sizeThatFits(ProposedViewSize(width: proposal.width, height: nil)) ?? .zero
        let height = plan.picture.height, room = max(0, plan.picture.width - 2 * padX)
        let indicator = part(.indicator, subviews), dots = indicator?.sizeThatFits(.unspecified) ?? .zero, pill = indicator?.sizeThatFits(.zero) ?? .zero

        func row(_ first: Int, between: CGFloat) -> CGFloat {
            let pair = [first, first + 1].map { part(.corner($0), subviews) }, wide = pair.map { $0?.sizeThatFits(.unspecified).width ?? 0 }
            let most = DSPicturePlaces.cornerWidths(start: wide[0], end: wide[1], between: between, room: room, gap: gap)
            for (index, corner) in pair.enumerated() { plan.corners[first + index] = corner?.sizeThatFits(ProposedViewSize(width: most[index], height: nil)) }
            return max(plan.corners[first]?.height ?? 0, plan.corners[first + 1]?.height ?? 0)
        }
        func reach(_ row: CGFloat, _ pad: CGFloat) -> CGFloat { row > 0 ? pad + row + gap : 0 }
        let top = max(row(0, between: 0), topRow), corners = row(2, between: max(dots.width, pill.width))
        plan.size = plan.picture
        guard let words = part(.words, subviews) else { return plan }

        let bottom = max(corners, atTop ? pill.height : dots.height)
        let own = atTop ? reach(top, padTop) : reach(bottom, padBottom), other = atTop ? reach(bottom, padBottom) : reach(top, padTop)
        plan.words = words.sizeThatFits(ProposedViewSize(width: room, height: nil))
        let places = DSPicturePlaces(height: height, words: plan.words.height, own: own > 0 ? own : atTop ? padTop : padBottom, other: other, gap: gap, atTop: atTop)
        plan.places = places
        plan.hasPill = atTop || places.areUnder
        if places.areUnder {
            plan.words = words.sizeThatFits(ProposedViewSize(width: max(0, plan.picture.width - 2 * outside), height: 0))
            plan.size.height += gap + plan.words.height
        }
        return plan
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize { plan(proposal, subviews).size }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let plan = plan(ProposedViewSize(width: bounds.width, height: nil), subviews), width = plan.picture.width, height = plan.picture.height
        func place(_ which: DSOverlaidPart.Part, x: CGFloat, y: CGFloat, _ anchor: UnitPoint = .topLeading, width: CGFloat?, height: CGFloat?) {
            part(which, subviews)?.place(at: CGPoint(x: bounds.minX + x, y: bounds.minY + y), anchor: anchor, proposal: ProposedViewSize(width: width, height: height))
        }
        place(.picture, x: 0, y: 0, width: width, height: height)
        place(.tint, x: 0, y: height, width: width, height: tintReach)
        // Under words on the picture there is this much of it.
        let hasWords = plan.places.map { !$0.areUnder } ?? false
        place(.page, x: 0, y: height, .bottomLeading, width: width, height: hasWords ? min(page, padBottom) : page)
        place(.press, x: 0, y: 0, width: width, height: plan.size.height)
        for (index, size) in plan.corners {
            let isEnd = index % 2 == 1, isBottom = index > 1
            place(
                .corner(index), x: isEnd ? width - padX : padX, y: isBottom ? height - padBottom : padTop,
                UnitPoint(x: isEnd ? 1 : 0, y: isBottom ? 1 : 0), width: size.width, height: nil
            )
        }
        place(.indicator, x: width / 2, y: height - padBottom, .bottom, width: nil, height: plan.hasPill ? 0 : nil)
        guard let places = plan.places else { return }
        let shade = places.areUnder ? 0 : max(places.shade, min(height, places.shade + fade))
        place(.shade, x: 0, y: atTop ? 0 : height - shade, width: width, height: shade)
        if places.areUnder {
            place(.words, x: outside, y: height + gap, width: max(0, width - 2 * outside), height: 0)
        } else {
            place(.words, x: padX, y: places.words, width: max(0, width - 2 * padX), height: nil)
        }
    }
}
