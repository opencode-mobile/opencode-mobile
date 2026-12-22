import SwiftUI

struct ProgressBarGalleryView: View {
    @State private var percent = 26.0

    var body: some View {
        VStack(alignment: .leading, spacing: 20) {
            Text("A download's share with its percent, and work without a known end. Reduce Motion stills the sweep and the ring.")
                .font(OpenCodeTypography.bodySecondary)
                .foregroundStyle(OpenCodeColors.textBase)
                .fixedSize(horizontal: false, vertical: true)

            Text("Bar")
                .font(OpenCodeTypography.heading)
                .foregroundStyle(OpenCodeColors.textStrong)
            OpenCodeProgressBar(value: .percent(Int(percent)), accessibilityLabel: .verbatim("Downloading Parakeet V2"))
            Slider(value: $percent, in: 0 ... 100, step: 1)
                .accessibilityLabel(Text(verbatim: "Percent"))
            OpenCodeProgressBar(value: .percent(0), accessibilityLabel: .verbatim("Downloading"))
            OpenCodeProgressBar(value: .percent(100), accessibilityLabel: .verbatim("Downloading"))
            OpenCodeProgressBar(value: .indeterminate(caption: .verbatim("Setting up…")), accessibilityLabel: .verbatim("Setting up…"))

            Text("Ring")
                .font(OpenCodeTypography.heading)
                .foregroundStyle(OpenCodeColors.textStrong)
            HStack(spacing: 24) {
                OpenCodeProgressRing(fraction: percent / 100, color: OpenCodeColors.textStrong)
                    .frame(width: 20, height: 20)
                OpenCodeProgressRing(fraction: nil, color: OpenCodeColors.textStrong)
                    .frame(width: 20, height: 20)
                OpenCodeProgressRing(fraction: percent / 100, color: OpenCodeColors.textStrong)
                    .frame(width: 40, height: 40)
            }
        }
    }
}
