import SwiftUI

/// What the composer shows over itself for its attachments: every one of them, or one picture.
struct ComposerAttachmentReviewState: Equatable {
    var allShown = false
    var viewedID: String?
    var confirmingRemoveAll = false

    /// The picture to show once `removedID` is gone: the one that takes its place, else the last.
    static func viewedID(afterRemoving removedID: String, from ids: [String]) -> String? {
        guard let index = ids.firstIndex(of: removedID) else { return ids.last }
        let left = ids.filter { $0 != removedID }
        return left.indices.contains(index) ? left[index] : left.last
    }
}

extension View {
    /// The "Show all" sheet, the full-screen viewer and the "Remove all" confirmation. Apply it to
    /// a view that outlives the last attachment, so the sheet can finish closing after it goes.
    func composerAttachmentReview(
        _ state: Binding<ComposerAttachmentReviewState>,
        attachments: [OpenCodeAttachmentPresentation],
        addEnabled: Bool,
        onAdd: @escaping () -> Void,
        onRemove: @escaping (String) -> Void,
        onRemoveAll: @escaping () -> Void
    ) -> some View {
        modifier(ComposerAttachmentReview(
            state: state,
            attachments: attachments,
            addEnabled: addEnabled,
            onAdd: onAdd,
            onRemove: onRemove,
            onRemoveAll: onRemoveAll
        ))
    }
}

private struct ComposerAttachmentReview: ViewModifier {
    @Binding var state: ComposerAttachmentReviewState
    let attachments: [OpenCodeAttachmentPresentation]
    let addEnabled: Bool
    let onAdd: () -> Void
    let onRemove: (String) -> Void
    let onRemoveAll: () -> Void

    private var pictures: [OpenCodeAttachmentPresentation] { attachments.filter(\.opensInViewer) }

    func body(content: Content) -> some View {
        content
            .onChange(of: attachments.isEmpty) { _, isEmpty in
                if isEmpty { state = ComposerAttachmentReviewState() }
            }
            .openCodeBottomSheet(
                isPresented: $state.allShown,
                title: OpenCodeText(LocalizedStringResource(
                    "component.composer.attachments.count",
                    defaultValue: "\(attachments.count) attachments"
                )),
                trailingAction: OpenCodeBottomSheetHeaderAction(
                    text: "component.composer.attachments.remove_all",
                    accessibilityIdentifier: "sessionComposerRemoveAllAttachments",
                    action: { state.confirmingRemoveAll = true }
                ),
                height: .fitAllContent,
                content: { grid },
                pinnedBottom: {
                    OpenCodeButton(
                        variant: .fullWidthText(title: "component.composer.add_attachment"),
                        enabled: addEnabled,
                        contrast: .low,
                        action: {
                            state.allShown = false
                            onAdd()
                        }
                    )
                }
            )
            .openCodeDialog(
                isPresented: $state.confirmingRemoveAll,
                title: "component.composer.attachments.remove_all_title",
                primaryOption: OpenCodeDialogOption(
                    title: "component.composer.attachments.remove_all",
                    destructive: true
                ) {
                    state = ComposerAttachmentReviewState()
                    onRemoveAll()
                },
                secondaryOption: OpenCodeDialogOption(title: "common.cancel") {
                    state.confirmingRemoveAll = false
                }
            )
            .fullScreenCover(isPresented: Binding(
                get: { pictures.contains { $0.id == state.viewedID } },
                set: { if !$0 { state.viewedID = nil } }
            )) {
                viewer
            }
    }

    private var grid: some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 76), spacing: 8, alignment: .top)], spacing: 12) {
            ForEach(attachments) { attachment in
                VStack(alignment: .leading, spacing: 4) {
                    ComposerAttachmentTile(
                        attachment: attachment,
                        label: .kind,
                        onOpen: { state.viewedID = $0 },
                        onRemove: onRemove
                    )
                    .aspectRatio(3 / 4, contentMode: .fit)
                    Text(attachment.filename)
                        .font(OpenCodeTypography.caption)
                        .foregroundStyle(OpenCodeColors.textBase)
                        .lineLimit(1)
                        .truncationMode(.middle)
                        // The tile above already says the name.
                        .accessibilityHidden(true)
                }
            }
        }
        .openCodeBottomSheetContentInset()
        .accessibilityIdentifier("sessionComposerAllAttachments")
    }

    private var viewer: some View {
        OpenCodeImageViewer(
            items: pictures.map { picture in
                OpenCodeImageGalleryItem(
                    id: picture.id,
                    filename: picture.filename,
                    preview: picture.image,
                    source: picture.imageSource
                )
            },
            index: pictures.firstIndex { $0.id == state.viewedID } ?? 0,
            onIndexChange: { index in
                if pictures.indices.contains(index) { state.viewedID = pictures[index].id }
            },
            onDismiss: { state.viewedID = nil },
            onRemove: { id in
                state.viewedID = ComposerAttachmentReviewState.viewedID(afterRemoving: id, from: pictures.map(\.id))
                onRemove(id)
            }
        )
    }
}
