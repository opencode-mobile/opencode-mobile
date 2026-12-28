import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// How the playground draws one component. The specimens themselves come from the catalogue.
struct SpecimenPage {
    /// The state the variants are shown in when the first one would show nothing.
    let usualState: String?
    /// Whether a specimen fills the width, so it takes a line of its own.
    let isWide: (SpecimenProps) -> Bool
    /// States the drawing takes care of. The page sets the others from outside.
    let ownStates: Set<String>
    let extra: [ExtraBlock]
    /// Examples of other values than the style's, under Settings.
    let settings: [ExtraBlock]
    let draw: (SpecimenProps) -> AnyView

    init(
        usualState: String? = nil, isWide: @escaping (SpecimenProps) -> Bool = { _ in false }, ownStates: Set<String> = [],
        extra: [ExtraBlock] = [], settings: [ExtraBlock] = [], @ViewBuilder draw: @escaping (SpecimenProps) -> some View
    ) {
        self.usualState = usualState
        self.isWide = isWide
        self.ownStates = ownStates
        self.extra = extra
        self.settings = settings
        self.draw = { AnyView(draw($0)) }
    }

    /// For a component that always fills the width.
    static func wide(
        usualState: String? = nil, ownStates: Set<String> = [], extra: [ExtraBlock] = [], settings: [ExtraBlock] = [], @ViewBuilder draw: @escaping (SpecimenProps) -> some View
    ) -> SpecimenPage {
        SpecimenPage(usualState: usualState, isWide: { _ in true }, ownStates: ownStates, extra: extra, settings: settings, draw: draw)
    }
}

/// Examples a component needs beside its variants and states.
struct ExtraBlock {
    let title: String
    let items: [ExtraItem]

    init(_ title: String, _ items: ExtraItem...) { self.init(title, items) }

    init(_ title: String, _ items: [ExtraItem]) {
        self.title = title
        self.items = items
    }

    /// `draw` once with each of `values` for a style setting of a component.
    init(_ component: String, setting: String, _ values: [String], isWide: Bool = false, @ViewBuilder draw: @escaping () -> some View) {
        title = setting
        items = values.map { value in ExtraItem(value, isWide: isWide) { draw().specimenSettings(component, [setting: value]) } }
    }

    /// The component solid and as glass, with the other settings that glass works with.
    init(glass component: String, key: String = "material", needs: [String: String] = [:], isWide: Bool = false, @ViewBuilder draw: @escaping () -> some View) {
        title = ([key] + needs.sorted { $0.key < $1.key }.map { "\($0.key): \($0.value)" }).joined(separator: ", ")
        items = ["solid", "glass"].map { value in
            ExtraItem(value, isWide: isWide) { draw().specimenSettings(component, needs.merging([key: value]) { own, _ in own }) }
        }
    }
}

struct ExtraItem {
    let caption: String
    let isWide: Bool
    let content: () -> AnyView

    init(_ caption: String = "", isWide: Bool = false, @ViewBuilder content: @escaping () -> some View) {
        self.caption = caption
        self.isWide = isWide
        self.content = { AnyView(content()) }
    }
}

/// A component's Variants: a block per variant axis, then its extra examples.
struct VariantSpecimens: View {
    let component: DSCatalogComponent
    let page: SpecimenPage

    var body: some View {
        let blocks = SpecimenPlan(component, usualState: page.usualState).variants
        ForEach(blocks.indices, id: \.self) { index in
            SpecimenBlock(title: blocks[index].title) {
                PlannedSpecimens(name: "variants \(index)", items: blocks[index].items, page: page)
            }
        }
        ExtraSpecimens(name: "extra", blocks: page.extra)
    }
}

/// Blocks of examples, whose parts are told apart by `name`.
struct ExtraSpecimens: View {
    let name: String
    let blocks: [ExtraBlock]

    var body: some View {
        ForEach(blocks.indices, id: \.self) { index in
            SpecimenBlock(title: blocks[index].title) {
                let items = blocks[index].items
                ForEach(items.indices, id: \.self) { place in
                    Specimen(items[place].caption, isWide: items[place].isWide) { items[place].content() }
                        .pagePart("\(name) \(index) \(place)")
                }
            }
        }
    }
}

/// A component's States, on its default variant.
struct StateSpecimens: View {
    let component: DSCatalogComponent
    let page: SpecimenPage

    var body: some View {
        let states = SpecimenPlan(component, usualState: page.usualState).states
        if states.isEmpty {
            Text("No states.").tool(.body, .muted).toolMargins()
        } else {
            SpecimenBlock(title: nil) { PlannedSpecimens(name: "states", items: states, page: page) }
        }
    }
}

private struct PlannedSpecimens: View {
    let name: String
    let items: [SpecimenPlan.Item]
    let page: SpecimenPage

    var body: some View {
        ForEach(items.indices, id: \.self) { index in
            let props = items[index].props
            Specimen(items[index].caption, isWide: page.isWide(props), isInverse: props["tone"] == "inverse") {
                page.draw(props).modifier(SpecimenState(state: page.ownStates.contains(props.state) ? "" : props.state)).isPicture(SpecimenState.passing.contains(props.state))
            }
            .pagePart("\(name) \(index)")
        }
    }
}

/// The states every component shows the same way.
private struct SpecimenState: ViewModifier {
    let state: String

    private static let shown: [String: DSPreviewState] = [
        "pressed": .pressed, "dragging": .pressed, "focused": .focused, "committed": .committed, "pulling": .pulling, "armed": .armed,
        "refreshing": .refreshing,
    ]

    func body(content: Content) -> some View {
        content
            .dsPreviewState(Self.shown[state])
            .disabled(state == "disabled")
    }

    /// States that last only as long as a movement.
    static let passing: Set = ["dragging", "lifted", "pulling", "armed", "committed", "entering", "leaving"]
}

extension View {
    /// Shows a moment of a movement as a picture: nothing in it takes focus or taps.
    func isPicture(_ isPicture: Bool = true) -> some View { dsBusy(isPicture).allowsHitTesting(!isPicture) }
}

/// Specimens under the name of a variant, on a stage of their own. In Compare each side of the page is one.
struct SpecimenBlock<Content: View>: View {
    let title: String?
    @ViewBuilder let content: Content
    @Environment(\.compared) private var compared

    var body: some View {
        VStack(alignment: .leading, spacing: compared.isEmpty ? 8 : 16) {
            if compared.isEmpty {
                name.toolMargins()
                Stage { WrapLayout(spacing: 32, lines: 24) { content } }
            } else {
                ComparedRows { name }
                ComparedRows { content }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    @ViewBuilder private var name: some View {
        if let title { Text(title).tool(.code, compared.isEmpty ? .faint : .muted).accessibilityAddTraits(.isHeader) }
    }
}

/// One specimen with its caption under it.
struct Specimen<Content: View>: View {
    let caption: String
    let isWide: Bool
    let isInverse: Bool
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    init(_ caption: String, isWide: Bool = false, isInverse: Bool = false, @ViewBuilder content: () -> Content) {
        self.caption = caption
        self.isWide = isWide
        self.isInverse = isInverse
        self.content = content()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            content
                .padding(isInverse ? 8 : 0)
                .background { if isInverse { RoundedRectangle(cornerRadius: 8).fill(theme.colors.surfaceInverse) } }
            if !caption.isEmpty { Text(caption).tool(.caption, .muted) }
        }
        .frame(maxWidth: isWide ? .infinity : nil, alignment: .leading)
    }
}
