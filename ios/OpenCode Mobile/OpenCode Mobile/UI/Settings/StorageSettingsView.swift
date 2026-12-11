import FactoryKit
import SwiftUI

/// Settings › Storage (#1250): the session cache size, Clear Session Cache and Clear All Data.
struct StorageSettingsView: View {
    /// Set when shown as the trailing root of the tablet Settings split view.
    var detailControl: OpenCodeSplitPaneDetailControl? = nil
    /// The new cache size label after a load or a clear, so the Settings row can follow it.
    var onSizeLabelChange: (String) -> Void = { _ in }
    @State private var sizeLabel = String(localized: "settings.session_cache.empty", defaultValue: "Empty")
    @State private var showClearSessionCacheConfirmation = false
    @State private var showClearConfirmation = false

    var body: some View {
        SettingsSubscreen(
            title: "settings.storage.title",
            detailControl: detailControl,
            contentIdentifier: "settingsStorageContent"
        ) {
            OpenCodeListItem(
                title: "settings.session_cache.size",
                // Already localized by SessionCacheSizeFormatter.
                subtitle: .localized(sizeLabel),
                style: .card,
                startDecorator: .icon(.archive, accessibilityLabel: "settings.session_cache.size_label")
            )
            .padding(.horizontal, 16)

            OpenCodeListItem(
                title: "settings.clear_session_cache.title",
                subtitle: "settings.clear_session_cache.subtitle",
                style: .card,
                startDecorator: .icon(.close, accessibilityLabel: "settings.clear_session_cache.title"),
                action: {
                    log(ProductAnalytics.Action.settingsClearSessionCache)
                    ProductAnalytics.logScreenView(
                        screenId: ProductAnalytics.Screen.settingsClearCacheConfirm,
                        presentation: ProductAnalytics.Presentation.dialog,
                        trigger: ProductAnalytics.Trigger.present
                    )
                    showClearSessionCacheConfirmation = true
                }
            )
            .padding(.horizontal, 16)

            OpenCodeListItem(
                title: "settings.clear_all_data.title",
                subtitle: "settings.clear_all_data.subtitle",
                style: .card,
                startDecorator: .icon(.close, accessibilityLabel: "settings.clear_all_data.title"),
                action: {
                    log(ProductAnalytics.Action.settingsClearAllData)
                    ProductAnalytics.logScreenView(
                        screenId: ProductAnalytics.Screen.settingsClearAllDataConfirm,
                        presentation: ProductAnalytics.Presentation.dialog,
                        trigger: ProductAnalytics.Trigger.present
                    )
                    showClearConfirmation = true
                }
            )
            .padding(.horizontal, 16)
        }
        .task {
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.settingsStorage,
                presentation: ProductAnalytics.Presentation.route
            )
            await refreshSizeLabel()
        }
        .openCodeDialog(
            isPresented: $showClearSessionCacheConfirmation,
            title: "settings.clear_session_cache.dialog_title",
            subtitle: "settings.clear_session_cache.dialog_message",
            primaryOption: OpenCodeDialogOption(title: "settings.clear") {
                ProductAnalytics.logUserAction(
                    screenId: ProductAnalytics.Screen.settingsClearCacheConfirm,
                    actionId: ProductAnalytics.Action.clearCacheConfirm
                )
                Task {
                    await Container.clearSessionCache()
                    await refreshSizeLabel()
                }
                showClearSessionCacheConfirmation = false
            },
            secondaryOption: OpenCodeDialogOption(title: "common.cancel") {
                ProductAnalytics.logUserAction(
                    screenId: ProductAnalytics.Screen.settingsClearCacheConfirm,
                    actionId: ProductAnalytics.Action.clearCacheCancel
                )
                showClearSessionCacheConfirmation = false
            }
        )
        .openCodeDialog(
            isPresented: $showClearConfirmation,
            title: "settings.clear_all_data.dialog_title",
            subtitle: "settings.clear_all_data.dialog_message",
            primaryOption: OpenCodeDialogOption(title: "settings.clear") {
                ProductAnalytics.logUserAction(
                    screenId: ProductAnalytics.Screen.settingsClearAllDataConfirm,
                    actionId: ProductAnalytics.Action.clearAllDataConfirm
                )
                Container.clearAllData()
                Task { await refreshSizeLabel() }
                showClearConfirmation = false
            },
            secondaryOption: OpenCodeDialogOption(title: "common.cancel") {
                ProductAnalytics.logUserAction(
                    screenId: ProductAnalytics.Screen.settingsClearAllDataConfirm,
                    actionId: ProductAnalytics.Action.clearAllDataCancel
                )
                showClearConfirmation = false
            }
        )
    }

    private func refreshSizeLabel() async {
        sizeLabel = await Container.refreshSessionCacheSizeLabel()
        onSizeLabelChange(sizeLabel)
    }

    private func log(_ actionId: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.settingsStorage,
            actionId: actionId
        )
    }
}

#Preview {
    NavigationStack {
        StorageSettingsView()
    }
    .openCodeTheme()
}
