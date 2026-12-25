import SwiftUI

/// Shows the focus ring on the component inside, with room around it, as if the keyboard were on it.
/// Every pressable component draws the ring by itself, so app code does not need this.
public struct DSFocusRing<Content: View>: View {
    private let content: Content
    @Environment(\.dsTheme) private var theme

    public init(@ViewBuilder content: () -> Content) { self.content = content() }

    public var body: some View {
        content
            .dsPreviewState(.focused)
            .padding(theme.state.focusWidth + theme.state.focusOffset)
    }
}
