import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// What an Inline Notice says by itself when it appears.
@MainActor struct AnnouncementTests {
    private func heard(_ tone: DSMessageTone, announces: Bool? = nil) async -> [String] {
        var heard: [String] = []
        let window = NSWindow(contentRect: CGRect(x: -4000, y: -4000, width: 320, height: 200), styleMask: .borderless, backing: .buffered, defer: false)
        window.isReleasedWhenClosed = false
        defer { window.close() }
        // The page appears after what stands on it, so by then the notice has said what it has to say.
        await withCheckedContinuation { appeared in
            var isWaiting = true
            let notice = DSInlineNotice(body: "Refresh failed", tone: tone)
            let page = VStack {
                if let announces { notice.environment(\.dsAnnouncesMessages, announces) } else { notice }
            }
            .environment(\.dsAnnouncementHeard) { heard.append($0) }
            .onAppear {
                Task { @MainActor in
                    if isWaiting { appeared.resume() }
                    isWaiting = false
                }
            }
            window.contentView = NSHostingView(rootView: page)
            window.orderFront(nil)
            window.contentView?.layoutSubtreeIfNeeded()
        }
        return heard
    }

    @Test func aDangerNoticeIsReadOutWhenItAppears() async { #expect(await heard(.danger) == ["Refresh failed"]) }
    @Test func anAppCanKeepItSilent() async { #expect(await heard(.danger, announces: false).isEmpty) }
    @Test func anyOtherNoticeIsSilent() async { #expect(await heard(.neutral).isEmpty) }
}
