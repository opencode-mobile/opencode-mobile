import SwiftUI

/// The one-time sheet inviting the day-by-day Home to try Recents (#1238).
private struct RecentsPromoBody: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            OpenCodeSkeletonIllustration(topic: .recentsHome)
                .padding(.top, 20)
                .frame(maxWidth: .infinity)
                .frame(height: 184)
                .background(OpenCodeColors.surfaceRaisedBase)
                .clipShape(RoundedRectangle(cornerRadius: 20))
            Text("recents_promo.body")
                .font(OpenCodeTypography.bodySecondary)
                .foregroundStyle(OpenCodeColors.textBase)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .openCodeBottomSheetContentInset()
        .accessibilityIdentifier("recentsPromoBody")
    }
}

/// Try Recents, Not now, and where to switch back.
private struct RecentsPromoFooter: View {
    let onTry: () -> Void
    let onDismiss: () -> Void

    var body: some View {
        VStack(spacing: 8) {
            OpenCodeButton(variant: .fullWidthText(title: "recents_promo.try"), size: .large, action: onTry)
                .accessibilityIdentifier("recentsPromoTry")
            OpenCodeButton(
                variant: .fullWidthText(title: "recents_promo.not_now"),
                size: .large,
                contrast: .text,
                action: onDismiss
            )
            .accessibilityIdentifier("recentsPromoNotNow")
            Text("recents_promo.switch_back")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity)
        }
    }
}

extension View {
    /// The Recents promo sheet while `isPresented`; swipe down and a tap outside count as Not now.
    func recentsPromoSheet(
        isPresented: Bool,
        onTry: @escaping () -> Void,
        onDismiss: @escaping () -> Void
    ) -> some View {
        openCodeBottomSheet(
            isPresented: Binding(
                get: { isPresented },
                set: { visible in if !visible { onDismiss() } }
            ),
            title: "recents_promo.title",
            // Every line in view: the illustration, the body and the footer.
            height: .fitAllContent,
            pinnedTop: { EmptyView() },
            content: { RecentsPromoBody() },
            pinnedBottom: { RecentsPromoFooter(onTry: onTry, onDismiss: onDismiss) }
        )
    }
}
