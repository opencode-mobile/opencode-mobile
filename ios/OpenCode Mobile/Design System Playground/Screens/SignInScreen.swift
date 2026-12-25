import DesignSystemKit
import SwiftUI

struct SignInScreen: View {
    @State private var email = "sam@example.com"
    @State private var password = "sample-text"
    @State private var staysSignedIn = true
    @State private var isSigningIn = false
    @State private var notices = ScreenNotices()

    var body: some View {
        DSScreenScaffold {
            DSReadableColumn(width: .narrow) {
                ScreenColumn {
                    ScreenGroup {
                        DSIcon(.pin, size: .large, tone: .accent)
                        DSText("Trail", role: .display)
                        DSText("Plan a walk, bring a friend.", tone: .muted)
                    }
                    DSInlineNotice(title: "That password is not right", body: "Try again or reset it.", tone: .danger)
                    DSFormField("Email") {
                        DSTextInput(text: $email, kind: .email, adornment: .leadingIcon, leadingIcon: .mail)
                    }
                    DSFormField("Password", requirement: .required, requirementLabel: "Required", helper: "At least 10 characters") {
                        DSTextInput(text: $password, kind: .secure, adornment: .leadingIcon, leadingIcon: .lock, isError: true)
                    }
                    DSCheckbox("Keep me signed in", isChecked: $staysSignedIn)
                    DSButtonGroup([
                        DSButtonGroupItem("Sign in", isLoading: isSigningIn) { isSigningIn = true },
                        DSButtonGroupItem("Continue with a passkey", emphasis: .secondary, leadingIcon: .globe) {
                            notices.tap("Continue with a passkey")
                        },
                    ], axis: .stack, distribution: .fill)
                    DSLink("Forgot your password?") { notices.tap("Forgot your password?") }
                }
            }
        } floating: {
            DSSnackbarHost(notices.host)
        }
        .task(id: isSigningIn) {
            guard isSigningIn else { return }
            do { try await Task.sleep(for: .seconds(1.5)) } catch { return } // The screen is gone.
            isSigningIn = false
            notices.show("Signed in", tone: .success)
        }
    }
}
