import SwiftUI

/// A picture with a placeholder while it loads or fails. It takes its parent's width; `free` keeps the
/// picture's own ratio. Hidden from VoiceOver unless it has a label.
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
        } else if case .loaded = phase {
            inside(phase).frame(maxWidth: .infinity)
        } else {
            inside(phase).frame(maxWidth: .infinity, minHeight: theme.size.row * 2)
        }
    }

    @ViewBuilder private func inside(_ phase: DSImagePhase) -> some View {
        switch phase {
        case let .loaded(image):
            // Clipping hides what `cover` cuts off but leaves it touchable, over whatever is beside the picture.
            image.resizable().aspectRatio(contentMode: fit == .cover && (aspect != nil || fillsFrame || rowPicture != nil) ? .fill : .fit).allowsHitTesting(false)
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
    /// Set by a Media Header, which decides itself how tall its picture is.
    @Entry var dsFillsFrame = false
}

public extension View {
    /// Every Image in here fills the place it is given, whatever its `ratio`: for a mosaic, or a picture as high as the row it is in.
    func dsImageFillsPlace() -> some View { environment(\.dsFillsFrame, true) }
}
