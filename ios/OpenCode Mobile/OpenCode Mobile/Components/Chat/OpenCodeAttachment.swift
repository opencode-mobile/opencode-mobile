import SwiftUI
import UIKit

enum OpenCodeAttachmentVariant: String {
    case image
    case pdf
    case text
    /// Any other file; it only exists as a server upload.
    case file

    /// The kind as the chip shows it, in capitals.
    var label: String {
        let name = switch self {
        case .image: String(localized: "component.attachment.kind_image", defaultValue: "Image")
        case .pdf: String(localized: "component.attachment.kind_pdf", defaultValue: "PDF")
        case .text: String(localized: "component.attachment.kind_text", defaultValue: "Text")
        case .file: String(localized: "component.attachment.kind_file", defaultValue: "File")
        }
        return name.uppercased(with: .current)
    }
}

struct OpenCodeAttachmentPresentation: Identifiable {
    let id: String
    let filename: String
    let variant: OpenCodeAttachmentVariant
    let image: UIImage?
    /// Second line under the name; the variant label when nil.
    let detail: String?
    /// Fraction (0...1) of an upload in flight. The chip shows it as its detail line and a hairline.
    let uploadFraction: Double?
    /// Loads the full picture for the viewer; `image` is only a small preview.
    let imageSource: OpenCodeImageSource?

    init(
        id: String,
        filename: String,
        variant: OpenCodeAttachmentVariant,
        image: UIImage? = nil,
        detail: String? = nil,
        uploadFraction: Double? = nil,
        imageSource: OpenCodeImageSource? = nil
    ) {
        self.id = id
        self.filename = filename
        self.variant = variant
        self.image = image
        self.detail = detail
        self.uploadFraction = uploadFraction
        self.imageSource = imageSource
    }

    var detailLabel: String {
        if let uploadFraction {
            let percent = Int((uploadFraction * 100).rounded(.down))
            return String(localized: LocalizedStringResource(
                "component.attachment.uploading_percent",
                defaultValue: "Uploading \(percent)%"
            ))
        }
        return detail ?? variant.label
    }
}

struct OpenCodeAttachmentChip: View {
    let attachment: OpenCodeAttachmentPresentation
    /// When set, tapping the preview and name opens the attachment (for example
    /// to mark up a screenshot or preview a log).
    var onOpen: ((String) -> Void)?
    let onRemove: (String) -> Void

    /// "notes.txt, Text": the file name, then its kind or upload detail.
    static func accessibilityLabel(filename: String, detail: String) -> String {
        String(localized: "component.attachment.accessibility_label", defaultValue: "\(filename), \(detail)")
    }

    init(
        attachment: OpenCodeAttachmentPresentation,
        onOpen: ((String) -> Void)? = nil,
        onRemove: @escaping (String) -> Void
    ) {
        self.attachment = attachment
        self.onOpen = onOpen
        self.onRemove = onRemove
    }

    var body: some View {
        HStack(spacing: 8) {
            if let onOpen {
                Button(action: { onOpen(attachment.id) }) {
                    chipLabel
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityElement(children: .ignore)
                .accessibilityLabel(Self.accessibilityLabel(filename: attachment.filename, detail: attachment.detailLabel))
                .accessibilityAddTraits(.isButton)
                .openCodeKeyboardFocusable(.insetRoundedRectangle(cornerRadius: OpenCodeRadius.small), activate: { onOpen(attachment.id) })
            } else {
                chipLabel
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel(Self.accessibilityLabel(filename: attachment.filename, detail: attachment.detailLabel))
            }
            Button(action: { onRemove(attachment.id) }) {
                OpenCodeIconImage(icon: .close, size: 20)
                    .foregroundStyle(OpenCodeColors.iconStrongBase)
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
        .padding(.horizontal, 10)
        .padding(.vertical, 7)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(OpenCodeColors.surfaceRaisedBase, in: RoundedRectangle(cornerRadius: 8))
        .overlay(RoundedRectangle(cornerRadius: 8).stroke(OpenCodeColors.borderWeakerBase, lineWidth: 1))
        .overlay(alignment: .bottomLeading) { uploadHairline }
        .clipShape(RoundedRectangle(cornerRadius: 8))
        .accessibilityElement(children: .contain)
    }

    /// Upload progress as a hairline along the chip's bottom edge.
    @ViewBuilder
    private var uploadHairline: some View {
        if let fraction = attachment.uploadFraction {
            GeometryReader { proxy in
                Rectangle()
                    .fill(OpenCodeColors.interactive)
                    .frame(width: proxy.size.width * min(1, max(0, fraction)), height: 2)
                    .frame(maxHeight: .infinity, alignment: .bottom)
            }
            .allowsHitTesting(false)
        }
    }

    private var chipLabel: some View {
        HStack(spacing: 8) {
            attachmentPreview(size: 28)
            VStack(alignment: .leading, spacing: 2) {
                Text(attachment.filename)
                    .font(OpenCodeTypography.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textStrong)
                    .lineLimit(1)
                Text(attachment.detailLabel)
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textBase)
                    .lineLimit(1)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    @ViewBuilder
    private func attachmentPreview(size: CGFloat) -> some View {
        if let image = attachment.image, attachment.variant == .image {
            Image(uiImage: image)
                .resizable()
                .scaledToFill()
                .frame(width: size, height: size)
                .clipShape(RoundedRectangle(cornerRadius: 4))
        } else {
            OpenCodeIconImage(icon: .description, size: size)
                .foregroundStyle(OpenCodeColors.iconBase)
        }
    }
}

/// A sent attachment as a read-only card. Timeline images use `OpenCodeImageGallery` instead.
struct OpenCodeMessageAttachment: View {
    let attachment: OpenCodeAttachmentPresentation

    var body: some View {
        HStack(spacing: 10) {
            if let image = attachment.image, attachment.variant == .image {
                Image(uiImage: image)
                    .resizable()
                    .scaledToFill()
                    .frame(width: 52, height: 52)
                    .clipShape(RoundedRectangle(cornerRadius: 6))
            } else {
                OpenCodeIconImage(icon: .description, size: 32)
                    .foregroundStyle(OpenCodeColors.iconBase)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(attachment.filename)
                    .font(OpenCodeTypography.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textStrong)
                    .lineLimit(1)
                Text(attachment.variant.label)
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textBase)
            }
        }
        .padding(8)
        .background(OpenCodeColors.surfaceRaisedBase, in: RoundedRectangle(cornerRadius: 8))
        .overlay(RoundedRectangle(cornerRadius: 8).stroke(OpenCodeColors.borderWeakerBase, lineWidth: 1))
        .accessibilityElement(children: .combine)
        .accessibilityLabel(OpenCodeAttachmentChip.accessibilityLabel(filename: attachment.filename, detail: attachment.variant.label))
    }
}

#Preview("Attachment components") {
    VStack(alignment: .leading, spacing: 12) {
        OpenCodeAttachmentChip(
            attachment: .init(id: "text", filename: "implementation-notes-with-a-long-name.md", variant: .text),
            onRemove: { _ in }
        )
        OpenCodeAttachmentChip(
            attachment: .init(id: "logs", filename: "Logs · 15 min", variant: .text, detail: "Tap to preview"),
            onOpen: { _ in },
            onRemove: { _ in }
        )
        OpenCodeMessageAttachment(
            attachment: .init(id: "pdf", filename: "product-brief.pdf", variant: .pdf)
        )
    }
    .padding()
    .openCodeTheme()
}
