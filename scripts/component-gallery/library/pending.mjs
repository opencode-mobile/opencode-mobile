// What the catalogue has and the web does not draw yet. check.mjs and library.test.mjs let these pass, and both fail
// on a name here that is drawn after all, so the list can only get shorter. Empty it with the round that draws them.
// Not found by either: `fill: fade` of the Tab Bar is drawn as `bg` until then.
export const PENDING = {
  options: ["avatar.size: medium, tiny"],
  content: ["topBar.below"],
  settings: [
    "tabBar.material", "floatingDock.material", "toolbar.material", "miniPlayer.material", "fab.material", "snackbar.material",
    "menu.material", "popover.material", "bottomSheet.material", "topBar.actionMaterial",
    "tabBar.inset", "tabBar.besideGap", "tabBar.glyphSize", "tabBar.restColor", "tabBar.restWeight", "tabBar.badgeTone",
    "topBar.searchFill", "iconButton.secondaryColor", "iconButton.tertiaryColor", "listItem.valueColor",
  ],
};
