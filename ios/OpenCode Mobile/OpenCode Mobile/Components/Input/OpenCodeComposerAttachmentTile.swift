import SwiftUI
import UIKit

/// What a tile that is not a picture says inside itself.
enum ComposerAttachmentTileLabel {
    /// The kind over the file name, for the composer's own row.
    case name
    /// An icon and the kind, where the name stands under the tile.
    case kind
}

/// One pending attachment as a tile: a cropped picture, or a file's name and kind, with a remove
/// control in the corner. A picture opens with `onOpen`; other files have nothing to show.
/// Fills the size it is offered.
struct ComposerAttachmentTile: View {
    let attachment: OpenCodeAttachmentPresentation
    let label: ComposerAttachmentTileLabel
    let onOpen: (String) -> Void
    let onRemove: (String) -> Void

    private var accessibilityLabel: String {
        OpenCodeAttachmentChip.accessibilityLabel(filename: attachment.filename, detail: attachment.detailLabel)
    }

    var body: some View {
        Group {
            if attachment.opensInViewer {
                Button(action: { onOpen(attachment.id) }) { face }
                    .buttonStyle(.plain)
                    .accessibilityLabel(accessibilityLabel)
                    .openCodeKeyboardFocusable(
                        .roundedRectangle(cornerRadius: OpenCodeRadius.medium),
                        activate: { onOpen(attachment.id) }
                    )
            } else {
                face
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel(accessibilityLabel)
            }
        }
        .overlay(alignment: .topTrailing) { removeControl }
        .accessibilityElement(children: .contain)
    }

    private var face: some View {
        AttachmentTileFace {
            ZStack {
                if attachment.variant == .image {
                    AttachmentTileThumbnail(image: attachment.image)
                } else {
                    fileLabel
                }
                if let fraction = attachment.uploadFraction {
                    uploadCover(fraction: min(1, max(0, fraction)))
                }
            }
        }
    }

    @ViewBuilder
    private var fileLabel: some View {
        switch label {
        case .name:
            VStack(alignment: .leading, spacing: 0) {
                kindText
                Spacer(minLength: 0)
                Text(attachment.filename)
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textStrong)
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 10)
            .padding(.vertical, 8)
        case .kind:
            VStack(spacing: 2) {
                OpenCodeIconImage(icon: .description, size: 20)
                    .foregroundStyle(OpenCodeColors.iconBase)
                kindText
            }
        }
    }

    private var kindText: some View {
        Text(attachment.variant.label)
            .font(OpenCodeTypography.caption)
            .foregroundStyle(OpenCodeColors.textBase)
            .lineLimit(1)
    }

    /// An upload in flight: the tile dims under its percentage, with a hairline along the bottom.
    private func uploadCover(fraction: Double) -> some View {
        AttachmentTileFace<EmptyView>.scrim
            .overlay {
                Text(fraction.formatted(.percent.precision(.fractionLength(0)).rounded(rule: .down)))
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(Color.white)
                    .lineLimit(1)
            }
            .overlay(alignment: .bottomLeading) {
                GeometryReader { proxy in
                    Rectangle()
                        .fill(OpenCodeColors.interactive)
                        .frame(width: proxy.size.width * fraction, height: 3)
                        .frame(maxHeight: .infinity, alignment: .bottom)
                }
            }
    }

    private var removeControl: some View {
        Button(action: { onRemove(attachment.id) }) {
            OpenCodeIconImage(icon: .close, size: 14)
                .foregroundStyle(Color.white)
                .frame(width: 20, height: 20)
                .background(AttachmentTileFace<EmptyView>.scrim, in: Circle())
                .overlay(Circle().strokeBorder(Color.white.opacity(0.25), lineWidth: 1))
                .padding(4)
                .frame(width: 36, height: 36, alignment: .topTrailing)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(
            Text(attachment.uploadFraction == nil
                ? LocalizedStringResource("component.attachment.remove", defaultValue: "Remove \(attachment.filename)")
                : LocalizedStringResource(
                    "component.attachment.cancel_upload",
                    defaultValue: "Cancel upload of \(attachment.filename)"
                ))
        )
        .openCodeKeyboardFocusable(.circle, activate: { onRemove(attachment.id) })
    }
}

/// The last tile of a full row: the next attachment dimmed under "+N, Show all".
struct ComposerAttachmentOverflowTile: View {
    let next: OpenCodeAttachmentPresentation
    let hiddenCount: Int
    let totalCount: Int
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            AttachmentTileFace {
                ZStack {
                    if next.variant == .image {
                        AttachmentTileThumbnail(image: next.image)
                    }
                    AttachmentTileFace<EmptyView>.scrim
                    VStack(spacing: 0) {
                        Text(verbatim: "+\(hiddenCount.formatted())")
                            .font(OpenCodeTypography.heading)
                            .lineLimit(1)
                        Text("component.composer.attachments.show_all")
                            .font(OpenCodeTypography.caption)
                            .multilineTextAlignment(.center)
                            .lineLimit(2)
                            .minimumScaleFactor(0.7)
                    }
                    .foregroundStyle(Color.white)
                    .padding(.horizontal, 3)
                }
            }
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text(LocalizedStringResource(
            "component.composer.attachments.show_all_count",
            defaultValue: "Show all, \(totalCount) attachments"
        )))
        .openCodeKeyboardFocusable(.roundedRectangle(cornerRadius: OpenCodeRadius.medium), activate: action)
    }
}

extension OpenCodeAttachmentPresentation {
    /// Only pictures have something to show full screen.
    var opensInViewer: Bool { variant == .image && (image != nil || imageSource != nil) }
}

/// The tile's shape, ground and edge around `content`.
private struct AttachmentTileFace<Content: View>: View {
    @ViewBuilder let content: Content

    /// Sits on pictures, not on theme surfaces, so it stays dark in both themes.
    static var scrim: Color { Color.black.opacity(0.66) }

    var body: some View {
        // The picture fills the tile without giving the tile its own size.
        OpenCodeColors.backgroundBase
            .overlay { content }
            // The tile keeps its size, so its text stops growing before it no longer fits. The
            // sheet shows every name at the full text size.
            .dynamicTypeSize(...DynamicTypeSize.xLarge)
            .clipShape(shape)
            // Over the picture, so a white or black screenshot keeps an edge on the composer.
            .overlay(shape.strokeBorder(OpenCodeColors.borderWeakBase, lineWidth: 1))
            .contentShape(shape)
    }

    private var shape: RoundedRectangle { RoundedRectangle(cornerRadius: OpenCodeRadius.medium) }
}

private struct AttachmentTileThumbnail: View {
    let image: UIImage?

    var body: some View {
        if let image {
            Color.clear.overlay(alignment: .top) {
                Image(uiImage: image)
                    .resizable()
                    .scaledToFill()
            }
        } else {
            OpenCodeIconImage(icon: .description, size: 20)
                .foregroundStyle(OpenCodeColors.iconBase)
        }
    }
}
