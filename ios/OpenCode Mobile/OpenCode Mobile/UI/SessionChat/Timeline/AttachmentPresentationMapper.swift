import UIKit

enum AttachmentPresentationMapper {
    private static let maxPreviewDimension: CGFloat = 256
    private static let maxPreviewBytes = 128 * 1024

    /// `loader` reads a picture that is no longer on this device: one that came back into the
    /// composer from a sent message.
    static func presentation(
        from attachment: Attachment,
        loader: (any AttachmentImageLoading)? = nil,
        directory: String? = nil
    ) -> OpenCodeAttachmentPresentation {
        OpenCodeAttachmentPresentation(
            id: attachment.id,
            filename: attachment.filename,
            variant: variant(for: attachment.kind),
            image: previewImage(previewData: attachment.previewData, dataURL: attachment.dataURL, mime: attachment.mime, kind: attachment.kind),
            uploadFraction: uploadFraction(attachment.upload),
            imageSource: imageSource(attachment, loader: loader, directory: directory)
        )
    }

    /// The full picture: the copy on this device, else wherever its bytes are.
    private static func imageSource(
        _ attachment: Attachment,
        loader: (any AttachmentImageLoading)?,
        directory: String?
    ) -> OpenCodeImageSource? {
        guard attachment.kind == .image else { return nil }
        return OpenCodeImageSource {
            if let fileURL = attachment.fileURL, let image = await localImage(fileURL) { return image }
            let file = FilePart(
                id: attachment.id,
                filename: attachment.filename,
                mime: attachment.mime,
                kind: attachment.kind,
                dataURL: attachment.dataURL,
                serverPath: attachment.uploadedServerPath
            )
            return await loader?.image(for: file, directory: directory)
        }
    }

    @concurrent
    nonisolated private static func localImage(_ fileURL: URL) async -> UIImage? {
        // The file is gone once it is sent, removed, or cleared with the cache.
        guard let data = try? Data(contentsOf: fileURL, options: .mappedIfSafe) else { return nil }
        return AttachmentImageLoader.downsampled(data)
    }

    static func presentation(from file: FilePart) -> OpenCodeAttachmentPresentation {
        OpenCodeAttachmentPresentation(
            id: file.id,
            filename: file.filename,
            variant: variant(for: file.kind),
            image: previewImage(previewData: file.previewData, dataURL: file.dataURL, mime: file.mime, kind: file.kind)
        )
    }

    private static func uploadFraction(_ state: AttachmentUploadState) -> Double? {
        if case let .uploading(fraction) = state { return fraction }
        return nil
    }

    private static func variant(for kind: AttachmentKind) -> OpenCodeAttachmentVariant {
        switch kind {
        case .image: .image
        case .pdf: .pdf
        case .text: .text
        case .file: .file
        }
    }

    private static func previewImage(previewData: Data?, dataURL: String, mime: String, kind: AttachmentKind) -> UIImage? {
        guard kind == .image else { return nil }
        if let previewData, let image = UIImage(data: previewData) {
            return image
        }
        guard dataURL.count <= maxPreviewBytes * 4,
              let data = AttachmentDataURL.decodedData(from: dataURL, expectedMime: mime),
              let image = UIImage(data: data)
        else { return nil }
        return downsampled(image)
    }

    private static func downsampled(_ image: UIImage) -> UIImage? {
        let longest = max(image.size.width, image.size.height)
        guard longest > 0 else { return nil }
        let scale = min(1, maxPreviewDimension / longest)
        let target = CGSize(
            width: max(1, (image.size.width * scale).rounded(.down)),
            height: max(1, (image.size.height * scale).rounded(.down))
        )
        let format = UIGraphicsImageRendererFormat.default()
        format.scale = 1
        let renderer = UIGraphicsImageRenderer(size: target, format: format)
        let rendered = renderer.image { _ in
            image.draw(in: CGRect(origin: .zero, size: target))
        }
        guard let jpeg = rendered.jpegData(compressionQuality: 0.82),
              jpeg.count <= maxPreviewBytes
        else { return rendered }
        return UIImage(data: jpeg) ?? rendered
    }
}
