// The sample screens as data (shared/design-system/screens.json) against their contract in words (screens.md).
// `tool.mjs check` runs this; screens.test.mjs tries it.

const KEYS = ["id", "title", "group", "mode", "theme", "wide", "webOnly"];

/** What screens.md says of each screen: its title and, for one that follows an app, where to judge it. */
export function screensInWords(markdown) {
  const heads = [...markdown.matchAll(/^##+ `(\w+)`: (.*)$/gm)];
  return new Map(heads.map((head, i) => {
    const body = markdown.slice(head.index + head[0].length, heads[i + 1]?.index);
    const view = body.match(/^View in `(\w+)`, (?:theme (\w+), )?(light|dark)\./m);
    return [head[1], { title: head[2], group: view?.[1] ?? "generic", theme: view?.[2]?.toLowerCase(), mode: view?.[3], webOnly: body.includes("Drawn on the web only.") || undefined }];
  }));
}

/** The groups that have a screen, in the order they are shown: Generic, then the styles in the manifest's order. */
export const groupsOf = (screens, styles) => [{ id: "generic", name: "Generic" }, ...styles].map(({ id, name }) => ({ id, name, screens: screens.filter((s) => s.group === id) })).filter((g) => g.screens.length);

/** Where the two disagree, or the data is wrong, one message each. */
export function screenErrors(screens, markdown, styles) {
  const errors = [], words = screensInWords(markdown), seen = new Set();
  for (const screen of screens) {
    const at = (message) => errors.push(`screens.json: ${screen.id} ${message}`);
    if (seen.has(screen.id)) at("is listed twice");
    seen.add(screen.id);
    for (const key of Object.keys(screen)) if (!KEYS.includes(key)) at(`has an unknown key ${key}`);
    for (const key of ["wide", "webOnly"]) if (screen[key] !== undefined && screen[key] !== true) at(`${key} is true or left out`);
    const style = styles.find((s) => s.id === screen.group);
    if (!style && screen.group !== "generic") at(`is in the group ${screen.group}, which is neither generic nor a style`);
    if (style && screen.theme && !style.themes.some((t) => t.id === screen.theme)) at(`names the theme ${screen.theme}, which ${style.id} does not have`);
    const said = words.get(screen.id);
    if (!said) at("is not in screens.md");
    else for (const key of ["title", "group", "mode", "theme", "webOnly"]) if (screen[key] !== said[key]) at(`has the ${key} ${screen[key] ?? "nothing"}, and screens.md says ${said[key] ?? "nothing"}`);
  }
  for (const id of words.keys()) if (!seen.has(id)) errors.push(`screens.md: ${id} is not in screens.json`);
  return errors;
}
