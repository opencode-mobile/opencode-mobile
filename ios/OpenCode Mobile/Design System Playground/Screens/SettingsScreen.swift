import DesignSystemKit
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
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                DSListGroup {
                    DSListItem(
                        "Sam Rivera", subtitle: "sam@example.com", lines: .two, leading: .avatar, trailing: .chevron, action: {},
                        leadingContent: { DSAvatar("SR", size: .medium) }
                    )
                }
                walking
                choices
                form
                DSInlineNotice(
                    title: "Location is off", body: "Turn it on to record walks.", tone: .warning, action: .link, actionLabel: "Open settings"
                )
                DSButtonGroup([
                    DSButtonGroupItem("Sign out", emphasis: .secondary) {},
                    DSButtonGroupItem("Delete account", emphasis: .danger) {},
                ], axis: .stack, distribution: .fill)
            }
        } topBar: {
            DSTopBar("Settings", leading: .back, leadingLabel: "Back")
        }
    }

    @ViewBuilder private var walking: some View {
        ScreenGroup {
            DSSectionHeader("Walking")
            DSListGroup {
                DSListItem("Units", trailing: .value, trailingContent: { Text("Kilometres") })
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
