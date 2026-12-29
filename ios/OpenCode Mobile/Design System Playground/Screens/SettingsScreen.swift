import DesignSystemKit
import PlaygroundCore
import SwiftUI

struct SettingsScreen: View {
    @State private var hasVoice = true
    @State private var pauses = false
    @State private var pace = 3.0
    @State private var restStops = 4
    @State private var map: String? = "Standard"
    @State private var summary = DSCheckbox.Value.checked
    @State private var friends = DSCheckbox.Value.unchecked
    @State private var routes = DSCheckbox.Value.indeterminate
    @State private var home: String? = "Riverside"
    @State private var about = ""
    @State private var usesMiles = false
    @State private var asksToDelete = false
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                DSListGroup {
                    DSListItem(
                        "Sam Rivera", subtitle: "sam@example.com", lines: .two, leading: .avatar, trailing: .chevron,
                        action: { notices.tap("Sam Rivera") },
                        leadingContent: { DSAvatar("SR", size: .medium) }
                    )
                }
                walking
                choices
                form
                DSInlineNotice(
                    title: "Location is off", body: "Turn it on to record walks.", tone: .warning, action: .link, actionLabel: "Open settings"
                ) { notices.tap("Open settings") }
                DSButtonGroup([
                    DSButtonGroupItem("Sign out", emphasis: .secondary) { notices.tap("Sign out") },
                    DSButtonGroupItem("Delete account", emphasis: .danger) { asksToDelete = true },
                ], axis: .stack, distribution: .fill)
            }
        } topBar: {
            DSTopBar("Settings", leading: .back, leadingLabel: "Back") { model.open(page: nil) }
        } floating: {
            DSSnackbarHost(notices.host)
        }
        .dsDialog(
            isPresented: $asksToDelete, title: "Delete your account?", message: "This cannot be undone.",
            kind: .destructive, actions: [DSOverlayAction("Cancel"), DSOverlayAction("Delete") { notices.tap("Delete") }]
        )
    }

    @ViewBuilder private var walking: some View {
        ScreenGroup {
            DSSectionHeader("Walking")
            DSListGroup {
                DSListItem("Units", trailing: .value, action: { usesMiles.toggle() }, trailingContent: {
                    DSRowValue(usesMiles ? "Miles" : "Kilometres")
                })
                toggle("Voice guidance", $hasVoice)
                toggle("Pause at crossings", $pauses)
            }
        }
        ScreenGroup {
            DSSectionHeader("Pace")
            DSSlider(value: $pace, in: 1 ... 5, kind: .stepped, steps: 5, accessibilityLabel: "Pace")
            HStack(spacing: theme.space.md) {
                DSStepper(value: $restStops, in: 0 ... 9, accessibilityLabel: "Rest stops")
                DSText("Rest stops", role: .caption, tone: .muted)
            }
        }
    }

    @ViewBuilder private var choices: some View {
        ScreenGroup {
            DSSectionHeader("Map style")
            DSRadioGroup(options("Standard", "Satellite", "Terrain"), selection: $map, accessibilityLabel: "Map style")
        }
        ScreenGroup {
            DSSectionHeader("Notifications")
            VStack(alignment: .leading, spacing: 0) {
                DSCheckbox("Weekly summary", value: $summary)
                DSCheckbox("Friend activity", value: $friends)
                DSCheckbox("Route updates", value: $routes)
            }
        }
    }

    @ViewBuilder private var form: some View {
        DSFormField("Home area") {
            DSSelect(options("Riverside", "Old town", "Hillside"), selection: $home, placeholder: "Pick an area")
        }
        DSFormField("About you", requirement: .optional, requirementLabel: "Optional") {
            DSTextArea(text: $about, placeholder: "Tell friends what you like to walk")
        }
    }

    private func toggle(_ title: String, _ isOn: Binding<Bool>) -> some View {
        DSListItem(title, trailing: .control, action: { isOn.wrappedValue.toggle() }, trailingContent: {
            DSSwitch(isOn: isOn, accessibilityLabel: title)
        })
    }

    private func options(_ labels: String...) -> [DSInputOption<String>] { labels.map { DSInputOption($0, label: $0) } }
}
