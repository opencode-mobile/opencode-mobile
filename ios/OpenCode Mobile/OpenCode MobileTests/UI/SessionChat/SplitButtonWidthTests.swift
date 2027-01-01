@testable import OpenCode_Mobile
import SwiftUI
import Testing
import UIKit

/// The permission prompt's row: Deny with its menu, the spinner while an answer is sent, Always and Allow once.
@MainActor
struct SplitButtonWidthTests {
    private final class Widths { var deny: CGFloat = 0 }

    private struct Row: View {
        let words: [String]
        let isSending: Bool
        let widths: Widths

        var body: some View {
            HStack(spacing: 8) {
                OpenCodeSplitButton(
                    title: .verbatim(words[0]), menuAccessibilityLabel: "More", enabled: !isSending, contrast: .low, action: {}, menuAction: {}
                )
                .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { widths.deny = $0 }
                Spacer(minLength: 0)
                if isSending { ProgressView().controlSize(.small) }
                OpenCodeButton(variant: .compactText(title: .verbatim(words[1])), enabled: !isSending, contrast: .low, action: {})
                OpenCodeButton(variant: .compactText(title: .verbatim(words[2])), enabled: !isSending, action: {})
            }
        }
    }

    private func denyWidth(_ words: [String], isSending: Bool, room: CGFloat) -> CGFloat {
        let widths = Widths()
        let host = UIHostingController(rootView: Row(words: words, isSending: isSending, widths: widths).frame(width: room).openCodeTheme())
        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: 900, height: 200))
        window.rootViewController = host
        window.isHidden = false
        window.layoutIfNeeded()
        defer { window.isHidden = true }
        return widths.deny
    }

    /// On iPhones 375 and 402 wide the row has 327 and 354.
    @Test(arguments: [["Deny", "Always", "Allow once"], ["Ablehnen", "Immer", "Einmal erlauben"]], [CGFloat(327), 354])
    func denyIsNeverCut(words: [String], room: CGFloat) {
        for isSending in [false, true] {
            let whole = denyWidth(words, isSending: isSending, room: 800)
            #expect(whole > 90)
            #expect(denyWidth(words, isSending: isSending, room: room) == whole, "sending: \(isSending)")
        }
    }
}
