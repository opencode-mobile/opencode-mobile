import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Pages of the `primitives` group, by catalogue id.
enum PrimitivesPages {
    static let pages: [String: SpecimenPage] = [
        "text": SpecimenPage { DSText("The quick brown fox", role: $0.variant("role"), tone: $0.variant("tone")) },
        "icon": icon,
        "surface": SpecimenPage { props in
            DSSurface(level: props.variant("level"), corner: props.variant("corner"), action: props.state == "pressed" ? {} : nil) {
                SurfaceSample(text: "Content")
            }
        },
        "divider": SpecimenPage(isWide: { $0["axis"] == "horizontal" }) { DividerSample(axis: $0.variant("axis"), inset: $0.variant("inset")) },
        "image": image,
        "avatar": avatar,
        "avatarGroup": avatarGroup,
        "skeleton": SpecimenPage { props in
            DSSkeleton(props.variant("shape")).specimenWidth(rows: props["shape"] == "circle" ? 1 : 2.5)
        },
        "focusRing": focusRing,
    ]

    private static let icon = SpecimenPage(extra: [
        ExtraBlock("fill: solid", solid(.home), solid(.bell), solid(.pin), solid(.lock), solid(.play)),
    ]) { DSIcon(.check, size: $0.variant("size"), tone: $0.variant("tone"), fill: $0.variant("fill")) }

    private static func solid(_ glyph: DSGlyph) -> ExtraItem {
        ExtraItem(glyph.rawValue) { DSIcon(glyph, size: .large, fill: .solid) }
    }

    private static let image = SpecimenPage(usualState: "loaded", extra: [
        ExtraBlock("ratio, contain", contained(.square), contained(.wide), contained(.tall), contained(.free)),
    ]) { props in
        let source: DSImageSource = switch props.state {
        case "loading": .loading
        case "failed": .failed
        default: .sample(.one)
        }
        picture(source, fit: props.variant("fit"), ratio: props.variant("ratio"))
    }

    private static func contained(_ ratio: DSImage.Ratio) -> ExtraItem {
        ExtraItem(ratio.rawValue) { picture(.sample(.one), fit: .contain, ratio: ratio) }
    }

    private static func picture(_ source: DSImageSource, fit: DSImage.Fit, ratio: DSImage.Ratio) -> some View {
        DSImage(source, fit: fit, ratio: ratio, accessibilityLabel: "Hills under a low sun").specimenWidth(rows: 2.5)
    }

    private static let avatar = SpecimenPage(extra: [
        ExtraBlock("size, icon", face(.small, .icon), face(.medium, .icon), face(.large, .icon)),
        ExtraBlock("size, image", face(.small, .image), face(.medium, .image), face(.large, .image)),
        ExtraBlock(
            "badge",
            ExtraItem("dot") { DSAvatar("MO", accessibilityLabel: "Sample person", badge: DSBadge()) },
            ExtraItem("count") { DSAvatar("MO", size: .large, accessibilityLabel: "Sample person", badge: DSBadge(kind: .count, count: 3)) },
            ExtraItem("picture") {
                DSAvatar(
                    "MO", size: .large, content: .image, source: .sample(.one), accessibilityLabel: "Sample person", badge: DSBadge(tone: .accent)
                )
            }
        ),
    ]) { person($0.variant("size"), $0.variant("content")) }

    private static func face(_ size: DSAvatar.Size, _ content: DSAvatar.Content) -> ExtraItem {
        ExtraItem(size.rawValue) { person(size, content) }
    }

    private static func person(_ size: DSAvatar.Size, _ content: DSAvatar.Content) -> DSAvatar {
        DSAvatar("MO", size: size, content: content, source: .sample(.one), accessibilityLabel: "Sample person")
    }

    private static let avatarGroup = SpecimenPage(extra: [
        ExtraBlock("pictures", ExtraItem {
            DSAvatarGroup(
                [DSSamplePicture.one, .five, .six].map { DSAvatarGroupItem("", name: "Sample person", content: .image, source: .sample($0)) },
                accessibilityLabel: "Three sample people"
            )
        }),
        ExtraBlock("how many", crowd(1), crowd(4), crowd(5), crowd(12)),
    ]) {
        DSAvatarGroup(
            [DSAvatarGroupItem("MO", name: "Mona"), DSAvatarGroupItem("TK", name: "Teo"), DSAvatarGroupItem("LB", name: "Liv")],
            size: $0.variant("size")
        )
    }

    private static func crowd(_ count: Int) -> ExtraItem {
        ExtraItem("\(count)") {
            DSAvatarGroup((0 ..< count).map { DSAvatarGroupItem(["MO", "TK", "LB", "AR"][$0 % 4], name: "Person \($0 + 1)") })
        }
    }

    private static let focusRing = SpecimenPage(extra: [
        ExtraBlock(
            "follows the shape of",
            ExtraItem("button") { DSFocusRing { DSButton("Continue") {} } },
            ExtraItem("iconButton") { DSFocusRing { DSIconButton(.plus, accessibilityLabel: "Add", emphasis: .primary) {} } },
            ExtraItem("link") { DSFocusRing { DSLink("Read the guide") {} } },
            ExtraItem("surface") { DSFocusRing { DSSurface(action: {}) { SurfaceSample(text: "Pressable surface") } } }
        ),
    ]) { _ in DSFocusRing { DSButton("Continue") {} } }
}

private struct SurfaceSample: View {
    let text: String
    @Environment(\.dsTheme) private var theme

    var body: some View { DSText(text).padding(theme.space.lg) }
}

private struct DividerSample: View {
    let axis: DSDivider.Axis
    let inset: DSDivider.Inset
    @Environment(\.dsTheme) private var theme

    var body: some View { DSDivider(axis: axis, inset: inset).frame(height: axis == .vertical ? theme.size.row : nil) }
}
