import DesignSystemKit
import PlaygroundCore
import SwiftUI

struct VerifyScreen: View {
    /// Any six digits are right but these, so both ends can be seen.
    private static let wrong = "000000"

    @State private var code = ""
    @State private var isWrong = false
    @State private var isTyping = false
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        DSScreenScaffold {
            DSReadableColumn(width: .narrow) {
                ScreenColumn {
                    DSPageHeader("Check your email", glyph: .mail, subtitle: "Enter the six digits sent to sam@example.com.", size: .large)
                    DSFormField("Code", helper: "It is valid for ten minutes.", error: isWrong ? "That code is not right. Try again." : nil) {
                        DSCodeInput(value: $code, isFocused: $isTyping, onComplete: check)
                    }
                    DSButton("Continue", width: .fill) { if code.count < 6 { isTyping = true } else { check(code) } }
                    DSLink("Send a new code") { notices.tap("Send a new code") }
                }
            }
        } topBar: {
            DSTopBar(leading: .back, leadingLabel: "Back", onLeading: { model.open(page: nil) })
        } floating: {
            DSSnackbarHost(notices.host)
        }
        .onChange(of: code) { if code != Self.wrong { isWrong = false } }
    }

    private func check(_ code: String) {
        isWrong = code == Self.wrong
        if !isWrong { notices.show("Signed in", tone: .success) }
    }
}
