import SwiftUI

private struct SupportPromptBody: View {
    var body: some View {
        HStack(spacing: 14) {
            AppMark(size: 48)
            Text("support_us.body")
                .font(OpenCodeTypography.bodySecondary)
                .foregroundStyle(OpenCodeColors.textBase)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.vertical, 8)
        .openCodeBottomSheetContentInset()
        .accessibilityIdentifier("supportPromptBody")
    }
}

private struct SupportPromptFooter: View {
    let onSeeHow: () -> Void
    let onDismiss: () -> Void

    var body: some View {
        VStack(spacing: 8) {
            OpenCodeButton(variant: .fullWidthText(title: "support_prompt.see_how"), size: .large, action: onSeeHow)
                .accessibilityIdentifier("supportPromptSeeHow")
            OpenCodeButton(
                variant: .fullWidthText(title: "support_prompt.not_now"),
                size: .large,
                contrast: .text,
                action: onDismiss
            )
            .accessibilityIdentifier("supportPromptNotNow")
        }
    }
}

extension View {
    /// The one-time popup that leads to Support us, the day after an update (#1430). Swipe down
    /// and a tap outside count as Maybe next time. It must not mention reviews: App Store
    /// guideline 5.6.1 disallows custom review prompts.
    func supportPromptSheet(
        isPresented: Bool,
        onSeeHow: @escaping () -> Void,
        onDismiss: @escaping () -> Void
    ) -> some View {
        openCodeBottomSheet(
            isPresented: Binding(
                get: { isPresented },
                set: { visible in if !visible { onDismiss() } }
            ),
            title: "settings.support_us.title",
            height: .fitAllContent,
            pinnedTop: { EmptyView() },
            content: { SupportPromptBody() },
            pinnedBottom: { SupportPromptFooter(onSeeHow: onSeeHow, onDismiss: onDismiss) }
        )
    }
}
