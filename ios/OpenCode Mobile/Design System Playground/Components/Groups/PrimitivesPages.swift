import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Pages of the `primitives` group, by catalogue id.
enum PrimitivesPages {
    static let pages: [String: SpecimenPage] = [
        "text": SpecimenPage { DSText("The quick brown fox", role: $0.variant("role"), tone: $0.variant("tone")) },
        "icon": icon,
        "surface": SpecimenPage(settings: [
            ExtraBlock("surface", setting: "fill", ["surface", "bg", "subtle"]) { DSSurface { DSText("Content") } },
            ExtraBlock("surface", setting: "outset", ["none", "sm", "lg"], isWide: true) { DSSurface { DSText("Content").frame(maxWidth: .infinity, alignment: .leading) } },
        ]) { props in
            DSSurface(level: props.variant("level"), corner: props.variant("corner"), action: props.state == "pressed" ? {} : nil) {
                DSText("Content")
            }
        },
        "divider": SpecimenPage(isWide: { $0["axis"] == "horizontal" }, settings: [ExtraBlock("divider", setting: "thickness", ["line", "band"], isWide: true) { DSDivider() }]) { DividerSample(axis: $0.variant("axis"), inset: $0.variant("inset")) },
        "image": image,
        "avatar": avatar,
        "avatarGroup": avatarGroup,
        "skeleton": SpecimenPage { props in
            DSSkeleton(props.variant("shape")).specimenWidth(rows: props["shape"] == "circle" ? 1 : 2.5)
        },
        "focusRing": focusRing,
    ]

    private static let icon = SpecimenPage(extra: [
        ExtraBlock("fill: solid", solid(.home), solid(.bell), solid(.pin), solid(.lock), solid(.play), solid(.seal)),
        ExtraBlock("a glyph of the app's own", ownGlyph(.small), ownGlyph(.medium), ownGlyph(.large)),
        ExtraBlock("made of filled areas", ExtraItem("app.compass") {
            HStack(spacing: 12) {
                ForEach(DSIcon.Size.allCases, id: \.self) { DSIcon(PlaygroundGlyphs.compass, size: $0) }
                DSIcon(PlaygroundGlyphs.compass, size: .large, tone: .accent)
            }
        }),
    ]) { DSIcon(.check, size: $0.variant("size"), tone: $0.variant("tone"), fill: $0.variant("fill")) }

    /// Beside one of the library's.
    private static func ownGlyph(_ size: DSIcon.Size) -> ExtraItem {
        ExtraItem(size.rawValue) {
            HStack(spacing: 12) {
                ForEach([DSGlyph.pin, PlaygroundGlyphs.scooter], id: \.self) { glyph in
                    DSIcon(glyph, size: size, tone: .muted)
                    DSIcon(glyph, size: size, tone: .accent, fill: .solid)
                }
            }
        }
    }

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
        ExtraBlock("size, icon", face(.small, .icon), face(.medium, .icon), face(.large, .icon), face(.tiny, .icon), face(.mini, .icon), face(.xl, .icon), face(.xxl, .icon)),
        ExtraBlock("size, image", face(.small, .image), face(.medium, .image), face(.large, .image), face(.tiny, .image), face(.mini, .image), face(.xl, .image), face(.xxl, .image)),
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
        ExtraBlock("badgePlace: top", marked(.top)),
        ExtraBlock("badgePlace: bottom", marked(.bottom)),
    ], settings: [
        ExtraBlock("avatar", setting: "sizeTiny", ["iconSm", "iconMd", "iconLg"]) {
            HStack(spacing: 12) { ForEach(DSAvatar.Content.allCases, id: \.self) { person(.tiny, $0) } }
        },
        ExtraBlock("avatar", setting: "outlineColor", ["strong", "faint"]) { person(.large, .initials).specimenSettings("avatar", ["fill": "outline", "stroke": "thin"]) },
    ]) { person($0.variant("size"), $0.variant("content"), badgePlace: $0.variant("badgePlace")) }

    private static func marked(_ place: DSBadgePlace) -> ExtraItem {
        ExtraItem("small, large, xxl") {
            VStack(alignment: .leading, spacing: 16) {
                ForEach([DSAvatar.Size.small, .large, .xxl], id: \.self) { size in
                    HStack(spacing: 24) {
                        ForEach(SampleBadges.all.indices, id: \.self) {
                            DSAvatar("MO", size: size, accessibilityLabel: "Sample person", badge: SampleBadges.all[$0], badgePlace: place)
                        }
                    }
                }
            }
        }
    }

    private static func face(_ size: DSAvatar.Size, _ content: DSAvatar.Content) -> ExtraItem {
        ExtraItem(size.rawValue) { person(size, content) }
    }

    private static func person(_ size: DSAvatar.Size, _ content: DSAvatar.Content, badgePlace: DSBadgePlace = .top) -> DSAvatar {
        DSAvatar("MO", size: size, content: content, source: .sample(.one), accessibilityLabel: "Sample person", badge: badgePlace == .bottom ? DSBadge(accessibilityLabel: "New") : nil, badgePlace: badgePlace)
    }

    private static let avatarGroup = SpecimenPage(extra: [
        ExtraBlock("pictures", ExtraItem {
            DSAvatarGroup(
                [DSSamplePicture.one, .five, .six].map { DSAvatarGroupItem("", name: "Sample person", content: .image, source: .sample($0)) },
                accessibilityLabel: "Three sample people"
            )
        }),
        ExtraBlock("how many", crowd(1), crowd(4), crowd(5), crowd(12)),
    ], settings: [
        ExtraBlock("avatarGroup", setting: "overlap", ["none", "xs", "sm"]) {
            VStack(alignment: .leading, spacing: 12) { ForEach([DSAvatarGroup.Size.small, .tiny], id: \.self) { people(5, $0) } }
        },
    ]) {
        DSAvatarGroup(
            [DSAvatarGroupItem("MO", name: "Mona"), DSAvatarGroupItem("TK", name: "Teo"), DSAvatarGroupItem("LB", name: "Liv")],
            size: $0.variant("size")
        )
    }

    private static func crowd(_ count: Int) -> ExtraItem {
        ExtraItem("\(count)") { people(count) }
    }

    private static func people(_ count: Int, _ size: DSAvatarGroup.Size = .small) -> some View {
        DSAvatarGroup((0 ..< count).map { DSAvatarGroupItem(["MO", "TK", "LB", "AR"][$0 % 4], name: "Person \($0 + 1)") }, size: size)
    }

    private static let focusRing = SpecimenPage(extra: [
        ExtraBlock(
            "follows the shape of",
            ExtraItem("button") { DSFocusRing { DSButton("Continue") {} } },
            ExtraItem("iconButton") { DSFocusRing { DSIconButton(.plus, accessibilityLabel: "Add", emphasis: .primary) {} } },
            ExtraItem("link") { DSFocusRing { DSLink("Read the guide") {} } },
            ExtraItem("surface") { DSFocusRing { DSSurface(action: {}) { DSText("Pressable surface") } } }
        ),
    ]) { _ in DSFocusRing { DSButton("Continue") {} } }
}

private struct DividerSample: View {
    let axis: DSDivider.Axis
    let inset: DSDivider.Inset
    @Environment(\.dsTheme) private var theme

    var body: some View { DSDivider(axis: axis, inset: inset).frame(height: axis == .vertical ? theme.size.row : nil) }
}
