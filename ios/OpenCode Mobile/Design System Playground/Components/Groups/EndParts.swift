import DesignSystemKit
import SwiftUI

/// Examples of `trailing` of a field: buttons and an Icon, empty and filled, with little room, and in a disabled field.
@MainActor
enum EndParts {
    static func camera(_ emphasis: DSIconButton.Emphasis) -> DSIconButton {
        DSIconButton(.camera, accessibilityLabel: "Read it from a photo", emphasis: emphasis, size: .compact) {}
    }

    /// `field` draws the field with or without a value, on or off, around a part.
    static func blocks(
        button: String, icon: DSGlyph, @ViewBuilder field: @escaping (_ hasText: Bool, _ isOff: Bool, _ part: AnyView) -> some View
    ) -> [ExtraBlock] {
        func item(_ caption: String, hasText: Bool = false, isOff: Bool = false, width: CGFloat? = nil, _ part: some View) -> ExtraItem {
            let part = AnyView(part)
            return ExtraItem(caption, isWide: true) { field(hasText, isOff, part).frame(maxWidth: width) }
        }
        func parts(_ hasText: Bool) -> ExtraBlock {
            ExtraBlock(
                "trailing, \(hasText ? "filled" : "empty")",
                item("Icon Button, tertiary", hasText: hasText, camera(.tertiary)), item("Icon Button, secondary", hasText: hasText, camera(.secondary)),
                item("Button, mini", hasText: hasText, DSButton(button, emphasis: .secondary, size: .mini) {}), item("Icon", hasText: hasText, DSIcon(.lock, size: .small, tone: .muted))
            )
        }
        return [
            parts(false), parts(true),
            ExtraBlock(
                "trailing, with little room",
                item("the label goes", width: 200, DSButton(button, emphasis: .secondary, size: .compact, leadingIcon: icon) {}),
                item("no glyph: a line of its own", width: 200, DSButton(button, emphasis: .secondary, size: .compact) {})
            ),
            ExtraBlock("the field is disabled and trailing is not", item("", isOff: true, camera(.secondary))),
        ]
    }
}
