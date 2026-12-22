import SwiftUI

/// Shows the dictation notice as a snackbar with Undo, and reads it out, since a snackbar
/// appearing is not announced by itself.
struct DictationNoticeHost: View {
    let notice: DictationNotice?
    let onUndo: () -> Void
    let onDismissed: (Int) -> Void
    var onHeightChange: (CGFloat) -> Void = { _ in }

    var body: some View {
        OpenCodeSnackbarHost(
            message: notice?.snackbarMessage,
            onDismissed: {
                if let notice { onDismissed(notice.id) }
            },
            onAction: { message in
                guard message.id == notice.map({ UInt64($0.id) }) else { return }
                onUndo()
            },
            onHeightChange: onHeightChange
        )
        .onChange(of: notice?.id) { _, _ in
            guard let notice else { return }
            let spoken = notice.detailText.map { "\(notice.title), \($0)" } ?? notice.title
            AccessibilityNotification.Announcement(spoken).post()
        }
    }
}
