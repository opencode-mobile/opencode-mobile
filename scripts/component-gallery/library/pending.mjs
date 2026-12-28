// What the catalogue has and the web does not draw yet. check.mjs and library.test.mjs let these pass, and both fail
// on a name here that is drawn after all, so the list can only get shorter. A round that adds to the catalogue first
// names here what the web still owes: "avatar.size: medium, tiny", "topBar.below", "tabBar.material", and a component by its id.
// The options that still draw alike are named together, as the test prints them: a lane that draws one of them shortens the line.
export const PENDING = {
  components: [
    "chatMessage",
    "chatThread",
    "clampedContent",
    "pictureOverlay",
    "mediaHeader",
    "pageSection",
  ],
  options: [
    "listItem.leadingSize: regular, large, wide",
    "listItem.toneOf: title, row",
    "carousel.indicator: below, over",
    "bottomSheet.edge: attached, floating, aboveBar",
    "screenScaffold.floatingEdge: inset, attached",
  ],
  content: [
    "actionTile.trailing",
    "textInput.trailing",
    "searchField.trailing",
    "bottomSheet.headStart",
    "bottomSheet.headEnd",
    "bottomSheet.foot",
    "modal.headEnd",
    "modal.foot",
    "screenScaffold.floatingStart",
    "screenScaffold.floatingCenter",
    "screenScaffold.floatingBar",
    "screenScaffold.floatingTop",
  ],
  settings: [
    "textInput.trailingRule",
    "searchField.trailingRule",
    "listItem.iconRadius",
    "listItem.leadingColumn",
    "listItem.leadingGlyph",
    "listItem.leadingColor",
    "listItem.trailingAlign",
    "listItem.trailingPicture",
    "listItem.chevronSize",
    "listItem.chevronColor",
    "sectionHeader.band",
    "topBar.subtitlePlace",
    "topBar.subtitleText",
    "topBar.ruleAbove",
    "bottomSheet.padX",
    "bottomSheet.inset",
    "modal.padX",
  ],
  // Owed too, but the test cannot see it. Whoever draws it takes it off by hand.
  byHand: ["listItem.tone"],
};
