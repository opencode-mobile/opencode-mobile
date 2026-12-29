import SwiftUI

/// A picture with a placeholder while it loads or fails. It takes its parent's width. `free` is as
/// tall as the picture itself at that width; where its place has a height too, such as a frame or a cell of a mosaic, it fills
/// the place and `fit` says how. A stack that does not scroll offers its free room as such a height; `fixedSize` keeps the
/// picture's own there. Hidden from VoiceOver unless it has a label.
public struct DSImage: View {
    public enum Fit: String, CaseIterable, Sendable { case cover, contain }
    public enum Ratio: String, CaseIterable, Sendable { case square, wide, tall, free }

    private let source: DSImageSource
    private let fit: Fit
    private let ratio: Ratio
    private let placeholder: DSGlyph
    private let look: DSImageLook?
    private let label: String?
    /// Set by a component that has corners of its own for its picture.
    var corners: CGFloat?
    /// Set by one that shows the whole picture at this height, as wide as its place, with nothing drawn behind it.
    var height: CGFloat?
    private let cornerCap: DSRadiusStep?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsIsCardMedia) private var isCardMedia
    @Environment(\.dsLeadsRow) private var leadsRow
    @Environment(\.dsFillsFrame) private var fillsFrame
    @Environment(\.dsRowPicture) private var rowPicture

    /// `cornerCap` keeps a small picture from looking round: its corners are the style's, up to that step.
    public init(
        _ source: DSImageSource,
        fit: Fit = .cover,
        ratio: Ratio = .square,
        placeholder: DSGlyph = .image,
        cornerCap: DSRadiusStep? = nil,
        look: DSImageLook? = nil,
        accessibilityLabel: String? = nil
    ) {
        self.source = source
        self.fit = fit
        self.ratio = ratio
        self.placeholder = placeholder
        self.cornerCap = cornerCap
        self.look = look
        label = accessibilityLabel
    }

    public var body: some View {
        let style = theme.component("image", look: look)
        DSImageLoader(source: source) { framed($0) }
            // The card already draws the outline around its picture.
            .dsBox(DSBox(
                height != nil || rowPicture?.isWide == true && fit == .contain ? .plain(theme.colors.text) : theme.fill(.sunken, stroke: isCardMedia ? 0 : style.stroke("stroke")),
                radius: isCardMedia ? 0 : radius(style),
                clipsContent: true
            ))
            .preference(key: DSPictureRadius.self, value: isCardMedia ? 0 : radius(style))
            .frame(width: rowPicture?.size.width ?? (leadsRow ? theme.size.controlLg : nil))
            // VoiceOver outlines what shows, not what `cover` cuts off.
            .contentShape(.accessibility, Rectangle())
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(label ?? "")
            .accessibilityAddTraits(.isImage)
            .accessibilityHidden(label == nil)
    }

    /// A large radius would make a circle of a row's small picture.
    private func radius(_ style: DSComponentStyle) -> CGFloat {
        if let corners { return corners }
        let cap = cornerCap ?? (leadsRow || rowPicture != nil ? .sm : nil)
        return cap.map { min(style.radius("radius"), theme.shape[$0]) } ?? style.radius("radius")
    }

    @ViewBuilder private func framed(_ phase: DSImagePhase) -> some View {
        if fillsFrame {
            Color.clear.overlay { inside(phase) }
        } else if let rowPicture {
            Color.clear.frame(width: rowPicture.size.width, height: rowPicture.size.height).overlay { inside(phase) }
        } else if let height {
            Color.clear.frame(height: height).overlay { inside(phase) }
        } else if let aspect {
            Color.clear.aspectRatio(aspect, contentMode: .fit).overlay { inside(phase) }
        } else {
            // A Card that is made taller keeps its content at the top, so its picture does not grow with it.
            DSFreePicture(emptyHeight: phase.isLoaded ? nil : theme.size.row * 2) { inside(phase) }.fixedSize(horizontal: false, vertical: isCardMedia)
        }
    }

    @ViewBuilder private func inside(_ phase: DSImagePhase) -> some View {
        switch phase {
        case let .loaded(image):
            // Clipping hides what `cover` cuts off but leaves it touchable, over whatever is beside the picture.
            image.resizable().aspectRatio(contentMode: fit == .cover && (height == nil || aspect != nil) ? .fill : .fit).allowsHitTesting(false)
        case .loading: DSPulse { DSIcon(placeholder, size: .large, tone: .muted) }
        case .failed: DSIcon(.warning, size: .large, tone: .danger)
        }
    }

    private var aspect: CGFloat? {
        switch ratio {
        case .square: 1
        case .wide: 16 / 9
        case .tall: 3 / 4
        case .free: nil
        }
    }
}

private extension DSImagePhase {
    var isLoaded: Bool { if case .loaded = self { true } else { false } }
}

/// As wide as its place, and as tall as the place says or else as the picture is at that width. The picture stands in the middle.
private struct DSFreePicture: Layout {
    /// The height without a picture, while it loads or when it failed.
    let emptyHeight: CGFloat?

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let own = subviews.first?.sizeThatFits(ProposedViewSize(width: proposal.width, height: nil)) ?? .zero
        return CGSize(width: proposal.width ?? own.width, height: proposal.height ?? emptyHeight ?? own.height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews.first?.place(at: CGPoint(x: bounds.midX, y: bounds.midY), anchor: .center, proposal: ProposedViewSize(bounds.size))
    }
}

/// The size of a picture that a List Item decides.
struct DSRowPicture {
    let size: CGSize
    /// Wider than it is high.
    var isWide = false
    /// At the start of the row, where an Avatar follows it as well.
    var leads = false
}

extension EnvironmentValues {
    @Entry var dsRowPicture: DSRowPicture?
    /// Set by a Card on the picture at its top.
    @Entry var dsIsCardMedia = false
    /// Set by a Media Header, whose picture fills it whatever its `ratio`.
    @Entry var dsFillsFrame = false
}
