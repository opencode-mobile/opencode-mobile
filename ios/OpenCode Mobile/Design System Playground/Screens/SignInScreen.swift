import DesignSystemKit
import SwiftUI

struct SignInScreen: View {
    @State private var email = "sam@example.com"
    @State private var password = "sample-text"
    @State private var staysSignedIn = true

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
                        DSButtonGroupItem("Sign in") {},
                        DSButtonGroupItem("Continue with a passkey", emphasis: .secondary, leadingIcon: .globe) {},
                    ], axis: .stack, distribution: .fill)
                    DSLink("Forgot your password?") {}
                }
            }
        }
    }
}
