import SwiftUI

struct ModalGalleryView: View {
    @State private var isPresented = false

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text("Modal")
                .font(OpenCodeTypography.button)
                .foregroundStyle(OpenCodeColors.textStrong)
            Text("Centered card with a close button and custom content. Scrim tap and close dismiss.")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
            OpenCodeButton(
                variant: .fullWidthText(title: "Show modal"),
                action: { isPresented = true }
            )
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .openCodeModal(isPresented: $isPresented) {
            Self.promoContent(onDone: { isPresented = false })
        }
    }

    /// The promo the modal shows; captures reuse it.
    static func promoContent(onDone: @escaping () -> Void) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            OpenCodeSkeletonIllustration(topic: .timelineActivityCard)
                .frame(maxWidth: .infinity)
                .frame(height: 150)
                .background(OpenCodeColors.surfaceRaisedBase)
                .clipShape(RoundedRectangle(cornerRadius: 20))
            Text("See the work at a glance")
                .font(OpenCodeTypography.title)
                .foregroundStyle(OpenCodeColors.textStrong)
            Text("Running steps gather on one live card that folds into a summary.")
                .font(OpenCodeTypography.bodySecondary)
                .foregroundStyle(OpenCodeColors.textBase)
            OpenCodeButton(
                variant: .fullWidthText(title: "Got it"),
                action: onDone
            )
        }
    }
}

#Preview {
    ModalGalleryView()
        .padding()
        .openCodeTheme()
}
