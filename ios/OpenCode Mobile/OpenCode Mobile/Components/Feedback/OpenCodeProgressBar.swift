import DesignSystemKit
import SwiftUI

/// What an `OpenCodeProgressBar` shows.
enum OpenCodeProgressBarValue: Equatable {
    /// A known share, 0 to 100, with its percent beside the bar.
    case percent(Int)
    /// Work without a known end, such as a model compiling; a caption says what runs.
    case indeterminate(caption: OpenCodeText)
}

/// A thin monochrome bar for a download or setup, with its amount in a caption beside it. The bar reads as one
/// progress element to VoiceOver, named by `accessibilityLabel`.
struct OpenCodeProgressBar: View {
    let value: OpenCodeProgressBarValue
    let accessibilityLabel: OpenCodeText

    var body: some View {
        HStack(spacing: 12) {
            track
            Text(openCode: caption)
                .openCodeFont(.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
                .monospacedDigit()
                .lineLimit(1)
                .fixedSize()
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(openCode: accessibilityLabel))
        .accessibilityValue(Text(openCode: caption))
        .accessibilityAddTraits(.updatesFrequently)
    }

    private var caption: OpenCodeText {
        switch value {
        case let .percent(percent): .verbatim(Self.percentText(percent))
        case let .indeterminate(caption): caption
        }
    }

    /// Its name and amount are read from the whole row.
    @ViewBuilder private var track: some View {
        switch value {
        case let .percent(percent): DSProgressBar(value: Double(Self.clamped(percent)) / 100, accessibilityLabel: "")
        case .indeterminate: DSProgressBar(kind: .indeterminate, accessibilityLabel: "")
        }
    }

    static func clamped(_ percent: Int) -> Int { min(100, max(0, percent)) }

    /// "26%" in the reader's locale.
    static func percentText(_ percent: Int) -> String {
        (Double(clamped(percent)) / 100).formatted(.percent.precision(.fractionLength(0)))
    }
}

#if DEBUG
#Preview("Progress bar") {
    VStack(spacing: 24) {
        OpenCodeProgressBar(value: .percent(0), accessibilityLabel: .verbatim("Downloading"))
        OpenCodeProgressBar(value: .percent(26), accessibilityLabel: .verbatim("Downloading"))
        OpenCodeProgressBar(value: .percent(100), accessibilityLabel: .verbatim("Downloading"))
        OpenCodeProgressBar(value: .indeterminate(caption: "speech_models.setting_up"), accessibilityLabel: "speech_models.setting_up")
    }
    .padding()
    .openCodeTheme()
}
#endif
