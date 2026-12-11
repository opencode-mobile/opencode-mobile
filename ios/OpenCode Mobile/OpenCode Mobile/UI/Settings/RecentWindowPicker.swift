import SwiftUI

extension View {
    /// The Recent window picker (4 h, 12 h, 24 h, 3 days) as a bottom sheet. The Recents Home's
    /// empty Recent (#1217) opens it; Home's View options shows the same choices as a page of its
    /// own sheet (#1250). A choice updates the one shared preference and closes it.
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
            scrollTargetID: RecentWindowOptions.scrollTargetID(preferences.recentWindowHours)
        ) {
            RecentWindowOptions(
                screenId: ProductAnalytics.Screen.settingsRecentWindowPicker,
                onSelect: { isPresented = false }
            )
        }
    }
}

/// The Recent window message and choices, for a bottom sheet body. A choice updates the
/// shared preference, logs `recent_window_select_hours` under `screenId` (the presenting
/// screen), then calls `onSelect`.
struct RecentWindowOptions: View {
    let screenId: String
    let onSelect: () -> Void
    @State private var preferences = HomeDisplayPreferences.shared

    static func scrollTargetID(_ hours: Int) -> String { "hours-\(hours)" }

    var body: some View {
        Text("settings.recent_window.message")
            .font(OpenCodeTypography.caption)
            .foregroundStyle(OpenCodeColors.textBase)
            .frame(maxWidth: .infinity, alignment: .leading)
            .openCodeBottomSheetContentInset()
            .padding(.bottom, 8)

        ForEach(HomeSessionLadder.allowedWindowHours, id: \.self) { hours in
            OpenCodeBottomSheetEntry(
                title: RecentWindowLabel.long(hours),
                selected: hours == preferences.recentWindowHours,
                action: {
                    ProductAnalytics.logUserAction(
                        screenId: screenId,
                        actionId: ProductAnalytics.Action.recentWindowSelectHours,
                        parameters: [ProductAnalytics.Param.hours: String(hours)]
                    )
                    preferences.setRecentWindowHours(hours)
                    onSelect()
                }
            )
            .id(Self.scrollTargetID(hours))
        }
    }
}

enum RecentWindowLabel {
    /// "4 hours" or "3 days" for the Recent window row and picker.
    static func long(_ hours: Int) -> OpenCodeText {
        let sanitized = HomeSessionLadder.sanitizeWindowHours(hours)
        if sanitized > 24, sanitized % 24 == 0 {
            let days = sanitized / 24
            return OpenCodeText(LocalizedStringResource(
                "settings.recent_window.days",
                defaultValue: "\(days) days"
            ))
        }
        return OpenCodeText(LocalizedStringResource(
            "settings.recent_window.hours",
            defaultValue: "\(sanitized) hours"
        ))
    }

    /// The Recent window as shown in the Recents header (#1217): "4h", "24h", "3d", in the
    /// locale's own narrow units.
    static func short(_ hours: Int, locale: Locale = .current) -> String {
        let sanitized = HomeSessionLadder.sanitizeWindowHours(hours)
        let days = sanitized > 24 && sanitized % 24 == 0
        return Duration.seconds(sanitized * 3600)
            .formatted(.units(allowed: [days ? .days : .hours], width: .narrow).locale(locale))
    }
}
