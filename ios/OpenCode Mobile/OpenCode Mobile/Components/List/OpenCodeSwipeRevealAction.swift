import DesignSystemKit
import SwiftUI

/// Swiping a row toward its leading edge reveals one action button at its trailing edge, such as
/// Remove on a favorite model (#1278). Unlike ``OpenCodeSwipeAction`` nothing runs on release:
/// the row rests open until the button is tapped, it is swiped back, or the owner closes it
/// through `isRevealed` (another row opened, edit mode, the sheet closed). The row keeps its own
/// tap: the owner's row action closes an open row instead of acting (the model sheet does), so a
/// tap there never falls through to whatever lies behind the list. A vertical scroll is never taken over: the drag only counts once it is clearly
/// horizontal. VoiceOver and keyboard users get the same action as a named accessibility action.
///
/// Right-to-left layouts mirror the row: the button sits at the left and the row slides right
/// under a finger moving right. SwiftUI mirrors the offset but reports drags in screen
/// direction, so the drag is converted to the layout's direction.
struct OpenCodeSwipeRevealAction: ViewModifier {
    /// The revealed button's text, such as Remove.
    let title: OpenCodeText
    /// The accessibility action's name, such as "Remove Sonnet from favorites".
    let accessibilityLabel: OpenCodeText
    @Binding var isRevealed: Bool
    var accessibilityIdentifier: String?
    let action: () -> Void

    /// How far the row rests open: the button, which is as wide as its word, and its two gaps. It is measured.
    @State private var revealWidth: CGFloat = 82
    /// Past half the button, a release opens the row; short of it, the row closes.
    nonisolated static func opensOnRelease(travel: CGFloat, projected: CGFloat, revealWidth: CGFloat) -> Bool {
        travel >= revealWidth / 2 || projected >= revealWidth * 1.5
    }
    /// Where the row is when the finger asks for `proposed`: past the button it follows by an eighth, as on Android, and it
    /// never slides the other way.
    nonisolated static func offset(proposed: CGFloat, revealWidth: CGFloat) -> CGFloat {
        proposed < -revealWidth ? -revealWidth + (proposed + revealWidth) / 8 : min(0, proposed)
    }

    /// Row offset; negative while open or opening.
    @State private var offset: CGFloat = 0
    /// Offset and drag translation when the swipe took over.
    @State private var tracking: (offset: CGFloat, translation: CGFloat)?
    @GestureState private var dragActive = false
    @Environment(\.layoutDirection) private var layoutDirection

    /// A drag's horizontal travel in layout terms: negative toward the leading edge.
    private func layoutTravel(_ screenWidth: CGFloat) -> CGFloat {
        layoutDirection == .rightToLeft ? -screenWidth : screenWidth
    }
    /// From a swipe's start until just after it ends, the row's own buttons ignore touches: the
    /// finger lifting at the end of a swipe must not also count as a tap on the row.
    @State private var suppressesRowTaps = false
    @State private var suppressionGeneration = 0

    func body(content: Content) -> some View {
        content
            .disabled(suppressesRowTaps)
            .offset(x: offset)
            .overlay(alignment: .trailing) {
                // Only while the row is open or opening, so a closed row has no hidden button
                // to tap at its edge or for VoiceOver to find.
                if offset < 0 {
                    // It lies there at its full width, and the row uncovers it.
                    revealButton(.fill)
                        .frame(width: max(-offset, revealWidth))
                        .frame(width: -offset, alignment: .trailing)
                        .clipped()
                        .accessibilityHidden(!isRevealed)
                }
            }
            .clipped()
            .background {
                revealButton(.hug)
                    .fixedSize(horizontal: true, vertical: false)
                    .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { revealWidth = $0 }
                    .hidden()
                    .accessibilityHidden(true)
                    .allowsHitTesting(false)
            }
            .onChange(of: revealWidth) { _, width in
                if tracking == nil, isRevealed { offset = -width }
            }
            .simultaneousGesture(dragGesture)
            // The owner's `isRevealed` is the truth: a row rebuilt while open (a list that
            // re-renders on the change it caused) comes back open, without animating.
            .onAppear {
                if tracking == nil { offset = isRevealed ? -revealWidth : 0 }
            }
            .onChange(of: isRevealed) { _, revealed in
                guard tracking == nil else { return }
                animate(to: revealed ? -revealWidth : 0)
            }
            .onChange(of: dragActive) { _, active in
                // A drag the system cancelled (no onEnded) settles where the state says.
                guard !active, tracking != nil else { return }
                tracking = nil
                animate(to: isRevealed ? -revealWidth : 0)
                releaseRowTaps()
            }
            .accessibilityActions {
                Button(action: action) { Text(openCode: accessibilityLabel) }
            }
    }

    private func revealButton(_ width: DSSwipeActionButton.Width) -> some View {
        DSSwipeActionButton(
            DSSwipeAction(label: title.resolved, accessibilityLabel: accessibilityLabel.resolved, tone: .danger, action: action),
            width: width,
            look: .own("opencode.reveal")
        )
        .modifier(SwipeRevealIdentifier(identifier: width == .fill ? accessibilityIdentifier : nil))
    }

    private var dragGesture: some Gesture {
        DragGesture(minimumDistance: 20, coordinateSpace: .local)
            .updating($dragActive) { _, active, _ in active = true }
            .onChanged { value in
                if tracking == nil {
                    let horizontal = abs(value.translation.width) > abs(value.translation.height) * 1.5
                    guard horizontal else { return }
                    // Closed rows only open toward the leading edge; an open row moves either way.
                    guard isRevealed || layoutTravel(value.translation.width) < 0 else { return }
                    tracking = (offset, layoutTravel(value.translation.width))
                    suppressionGeneration += 1
                    suppressesRowTaps = true
                }
                guard let tracking else { return }
                let proposed = tracking.offset + layoutTravel(value.translation.width) - tracking.translation
                offset = Self.offset(proposed: proposed, revealWidth: revealWidth)
            }
            .onEnded { value in
                guard let start = tracking else { return }
                tracking = nil
                let projected = -(start.offset + layoutTravel(value.predictedEndTranslation.width) - start.translation)
                let opens = Self.opensOnRelease(travel: -offset, projected: projected, revealWidth: revealWidth)
                if opens != isRevealed {
                    isRevealed = opens
                }
                animate(to: opens ? -revealWidth : 0)
                releaseRowTaps()
            }
    }

    /// Lets row taps through again once the lifting finger's touch has been delivered.
    private func releaseRowTaps() {
        let generation = suppressionGeneration
        Task { @MainActor in
            try? await Task.sleep(for: .milliseconds(300))
            if generation == suppressionGeneration { suppressesRowTaps = false }
        }
    }

    private func setRevealed(_ revealed: Bool) {
        isRevealed = revealed
        animate(to: revealed ? -revealWidth : 0)
    }

    private func animate(to target: CGFloat) {
        withAnimation(.spring(duration: 0.3, bounce: 0.1)) { offset = target }
    }
}

private struct SwipeRevealIdentifier: ViewModifier {
    let identifier: String?

    func body(content: Content) -> some View {
        if let identifier { content.accessibilityIdentifier(identifier) } else { content }
    }
}

extension View {
    /// Swipe toward the leading edge to reveal `title` as a button that runs `action` when
    /// tapped. `isRevealed` lets the owner keep one row open at a time and close it.
    func openCodeSwipeReveal(
        _ title: OpenCodeText,
        accessibilityLabel: OpenCodeText,
        isRevealed: Binding<Bool>,
        accessibilityIdentifier: String? = nil,
        action: @escaping () -> Void
    ) -> some View {
        modifier(OpenCodeSwipeRevealAction(
            title: title,
            accessibilityLabel: accessibilityLabel,
            isRevealed: isRevealed,
            accessibilityIdentifier: accessibilityIdentifier,
            action: action
        ))
    }
}
