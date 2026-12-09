import SwiftUI

extension View {
    /// The Recent window picker (4 h, 12 h, 24 h, 3 days) as a bottom sheet. Settings and the
    /// Recents Home's empty Recent (#1217) open the same sheet; a choice updates the one shared
    /// preference and closes it.
    func openCodeRecentWindowPicker(isPresented: Binding<Bool>) -> some View {
        modifier(RecentWindowPickerSheet(isPresented: isPresented))
    }
}

private struct RecentWindowPickerSheet: ViewModifier {
    @Binding var isPresented: Bool
    @State private var preferences = HomeDisplayPreferences.shared

    func body(content: Content) -> some View {
        content.openCodeBottomSheet(
            isPresented: $isPresented,
            title: "settings.recent_window.title",
            scrollTargetID: "hours-\(preferences.recentWindowHours)"
        ) {
            Text("settings.recent_window.message")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textBase)
                .frame(maxWidth: .infinity, alignment: .leading)
                .openCodeBottomSheetContentInset()
                .padding(.bottom, 8)

            ForEach(HomeSessionLadder.allowedWindowHours, id: \.self) { hours in
                OpenCodeBottomSheetEntry(
                    title: SettingsView.recentWindowHoursLabel(hours),
                    selected: hours == preferences.recentWindowHours,
                    action: {
                        ProductAnalytics.logUserAction(
                            screenId: ProductAnalytics.Screen.settingsRecentWindowPicker,
                            actionId: ProductAnalytics.Action.recentWindowSelectHours,
                            parameters: [ProductAnalytics.Param.hours: String(hours)]
                        )
                        preferences.setRecentWindowHours(hours)
                        isPresented = false
                    }
                )
                .id("hours-\(hours)")
            }
        }
    }
}

/// The Recent window as shown in the Recents header (#1217): "4h", "24h", "3d", in the locale's
/// own narrow units.
enum RecentWindowLabel {
    static func short(_ hours: Int, locale: Locale = .current) -> String {
        let sanitized = HomeSessionLadder.sanitizeWindowHours(hours)
        let days = sanitized > 24 && sanitized % 24 == 0
        return Duration.seconds(sanitized * 3600)
            .formatted(.units(allowed: [days ? .days : .hours], width: .narrow).locale(locale))
    }
}
