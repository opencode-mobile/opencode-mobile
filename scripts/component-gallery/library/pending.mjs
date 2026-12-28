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
    "carousel.indicator: below, over",
  ],
  content: [
  ],
  settings: [
    "sectionHeader.band",
  ],
  // Owed too, but the test cannot see it. Whoever draws it takes it off by hand.
  byHand: [],
};
