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

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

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

    private var track: some View {
        GeometryReader { proxy in
            ZStack(alignment: .leading) {
                Capsule().fill(OpenCodeColors.borderWeakBase)
                switch value {
                case let .percent(percent):
                    Capsule()
                        .fill(OpenCodeColors.textStrong)
                        .frame(width: proxy.size.width * CGFloat(Self.clamped(percent)) / 100)
                        .animation(reduceMotion ? nil : .easeOut(duration: 0.25), value: percent)
                case .indeterminate:
                    OpenCodeProgressBarSweep(width: proxy.size.width, still: reduceMotion)
                }
            }
        }
        .frame(height: Self.height)
        .clipShape(Capsule())
    }

    static let height: CGFloat = 4

    static func clamped(_ percent: Int) -> Int { min(100, max(0, percent)) }

    /// "26%" in the reader's locale.
    static func percentText(_ percent: Int) -> String {
        (Double(clamped(percent)) / 100).formatted(.percent.precision(.fractionLength(0)))
    }
}

/// A short segment that slides along the track; still, centred, under Reduce Motion.
private struct OpenCodeProgressBarSweep: View {
    let width: CGFloat
    let still: Bool

    var body: some View {
        if still {
            segment.offset(x: (width - segmentWidth) / 2)
        } else {
            TimelineView(.animation) { context in
                let cycle = context.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: Self.period) / Self.period
                segment.offset(x: -segmentWidth + (width + segmentWidth) * cycle)
            }
        }
    }

    private var segmentWidth: CGFloat { max(24, width * 0.3) }

    private var segment: some View {
        Capsule()
            .fill(OpenCodeColors.textStrong)
            .frame(width: segmentWidth)
    }

    private static let period = 1.4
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
