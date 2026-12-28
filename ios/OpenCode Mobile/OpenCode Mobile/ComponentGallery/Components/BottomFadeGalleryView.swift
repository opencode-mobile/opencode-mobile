import SwiftUI

struct BottomFadeGalleryView: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            bottomFade
            Text("Content under a header")
                .font(OpenCodeTypography.body)
                .foregroundStyle(OpenCodeColors.textStrong)
                .frame(maxWidth: .infinity, alignment: .leading)
                .overlay(alignment: .top) { OpenCodeTopFade() }
        }
        .background(OpenCodeColors.backgroundBase)
    }

    private var bottomFade: some View {
        ZStack(alignment: .bottom) {
            VStack(alignment: .leading, spacing: 8) {
                Text("Content under the dock")
                    .font(OpenCodeTypography.body)
                    .foregroundStyle(OpenCodeColors.textStrong)
                Text("The fade covers the last lines without taking taps.")
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textBase)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .frame(height: 160)
            OpenCodeBottomFade(height: 72)
        }
    }
}

#Preview {
    BottomFadeGalleryView()
        .openCodeTheme()
}
