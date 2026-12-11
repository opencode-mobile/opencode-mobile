import SwiftUI

/// A text region's size as a labelled step slider: the label and the current size name on top,
/// the slider below. Appearance shows the Code region; the View options sheets show Home list and
/// Session Chat (#1250). Logs `settings_text_size` on `screenId`.
struct AppTextSizeSlider: View {
    let region: AppTextRegion
    let label: OpenCodeText
    let screenId: String
    @State private var appearance = AppearancePreferences.shared

    var body: some View {
        let size = appearance.textSize(for: region)
        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .firstTextBaseline) {
                Text(openCode: label)
                    .font(OpenCodeTypography.body)
                    .foregroundStyle(OpenCodeColors.textStrong)
                Spacer(minLength: 8)
                Text(openCode: size.title)
                    .font(OpenCodeTypography.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textBase)
            }
            .accessibilityHidden(true)
            OpenCodeStepSlider(
                stepCount: AppTextSize.allCases.count,
                selectedIndex: size.stepIndex,
                defaultIndex: AppTextSize.defaultSize.stepIndex,
                accessibilityLabel: region.sliderAccessibilityLabel,
                accessibilityValue: { AppTextSize.fromStepIndex($0).title },
                onSelect: { index in
                    let next = AppTextSize.fromStepIndex(index)
                    ProductAnalytics.logUserAction(
                        screenId: screenId,
                        actionId: ProductAnalytics.Action.settingsAppearanceTextSize,
                        parameters: [
                            ProductAnalytics.Param.textRegion: region.rawValue,
                            ProductAnalytics.Param.textSize: next.wireValue,
                        ]
                    )
                    appearance.setTextSize(next, for: region)
                }
            )
            .accessibilityIdentifier("appearanceTextSize:\(region.rawValue)")
        }
    }
}
