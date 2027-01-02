// Reads screens.json and turns the requested screens into the plan both device tests run.
//
// Usage: node scripts/evidence/screens.mjs list
//        node scripts/evidence/screens.mjs plan ios|android <server-url> <screen|all>...
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { AUTH_PASSWORD } from "../store-screenshots/fixture-server.mjs";

const PLATFORMS = ["ios", "android"];
const ACTIONS = ["tap", "scroll", "scrollUp", "wait"];

export function loadScreens(file = join(import.meta.dirname, "screens.json")) {
  return JSON.parse(readFileSync(file, "utf8"));
}

export function listScreens(screens) {
  const width = Math.max(...Object.keys(screens).map((name) => name.length));
  return Object.entries(screens)
    .map(([name, screen]) => `  ${name.padEnd(width)}  ${screen.about}`)
    .join("\n");
}

function targetFor(platform, value, where) {
  const target = typeof value === "object" && value !== null ? value[platform] : value;
  if (typeof target !== "string" || target === "") throw new Error(`${where}: no text for ${platform}`);
  return target;
}

function stepFor(platform, step, where) {
  const entries = Object.entries(step);
  const [action, value] = entries[0] ?? [];
  if (entries.length !== 1 || !ACTIONS.includes(action)) {
    throw new Error(`${where}: a step is one of ${ACTIONS.join(", ")}, got ${JSON.stringify(step)}`);
  }
  return { action, target: targetFor(platform, value, where) };
}

/** The names to capture, "all" expanded and duplicates dropped. Throws on an unknown one. */
export function selectScreens(screens, names) {
  const unknown = names.filter((name) => name !== "all" && !Object.hasOwn(screens, name));
  if (unknown.length > 0 || names.length === 0) {
    const problem = names.length === 0 ? "name a screen" : `unknown screen: ${unknown.join(", ")}`;
    throw new Error(`${problem}. Available (or "all"):\n${listScreens(screens)}`);
  }
  return names.includes("all") ? Object.keys(screens) : [...new Set(names)];
}

export function planFor(platform, screens, names, serverURL) {
  if (!PLATFORMS.includes(platform)) throw new Error(`unknown platform: ${platform}`);
  return {
    serverURL,
    password: AUTH_PASSWORD,
    screens: selectScreens(screens, names).map((name) => {
      const { steps, ready } = screens[name];
      return {
        name,
        steps: [
          ...steps.map((step, index) => stepFor(platform, step, `${name} step ${index + 1}`)),
          { action: "wait", target: targetFor(platform, ready, `${name} ready`) },
        ],
      };
    }),
  };
}

if (process.argv[1] === import.meta.filename) {
  const [command, platform, serverURL, ...names] = process.argv.slice(2);
  try {
    const screens = loadScreens();
    if (command === "list") console.log(listScreens(screens));
    else if (command === "plan") console.log(JSON.stringify(planFor(platform, screens, names, serverURL)));
    else throw new Error("usage: screens.mjs list | plan ios|android <server-url> <screen|all>...");
  } catch (error) {
    console.error(`evidence: ${error.message}`);
    process.exit(2);
  }
}
