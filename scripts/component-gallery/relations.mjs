// Reads the native sources to find which gallery components each component is built from.
// A page owns the files named after its type (OpenCodeBottomSheet*.kt, .swift). It is built from every
// other page whose type those files call, on either platform. Nothing here is a hand-written link.
import { execFileSync } from "node:child_process";
import { existsSync, readFileSync } from "node:fs";
import { basename, join } from "node:path";

const ROOTS = ["android/app/src/main/java/dev/opencode/mobile/ui", "ios/OpenCode Mobile/OpenCode Mobile/UI", "ios/OpenCode Mobile/OpenCode Mobile/Components"];
// Pages whose types are not called OpenCode<Title>. Patterns match whole type names.
const TYPES = {
  "attachment": "OpenCode\\w*Attachment\\w*",
  "charts": "OpenCode(Sparkline|BandChart|StatusStrip|ChartCard|StatTile|BarChart|ProportionRow)",
  "diff-stat": "OpenCodeDiffStat(\\.text)?|openCodeDiffStatAnnotatedString",
  "image-viewer": "OpenCodeImage(Gallery)?Viewer",
  "message-list": "MessageListTimeline|SessionChatTimelineView",
  "overflow-menu": "OpenCodeOverflowMenu(Entry)?",
  "progress-bar": "OpenCodeProgress(Bar|Ring)",
  "run-session-in-card": "RunSessionInCard|OpenCodePickerCard",
  "session-list": "SessionList|OpenCodeSessionList",
  "step-slider": "OpenCodeStepSlider|OpenCodeTextSizeSlider|AppTextSizeSlider",
  "working-indicator": "OpenCodeWorkingIndicator|OpenCodeTurnStatusPill",
};
// Files a page also covers, where the name does not say so.
const ALSO = {
  "background-work-pill": /^SessionChat(BackgroundWork\w*|SubagentsSheet)$/,
  "message-list": /^SessionChatChildSessionRow$/,
  "session-list-dock": /^SessionListProjectPicker$/,
  "speech-models": /^SpeechModel\w*$/,
};
// Holds the sheets the card opens, not the card itself.
const IGNORE = /\/sessionchat\/view\/RunSessionInCard\.kt$/;
// Used by nearly everything, so a link to them says nothing.
const SKIP = new Set(["colors", "typography", "icons"]);

/** { [page id]: ids of the pages it is built from, in page order } */
export function relations(root, pages) {
  const files = execFileSync("git", ["ls-files", "-co", "--exclude-standard", "--", ...ROOTS], { cwd: root, maxBuffer: 1e8 }).toString().split("\n")
    .filter((f) => /\.(kt|swift)$/.test(f) && !/componentgallery|snapshot|playground/i.test(f) && !IGNORE.test(f) && existsSync(join(root, f)));
  const wanted = pages.filter((p) => !SKIP.has(p.id)).map((p) => {
    const name = "OpenCode" + p.id.split("-").map((w) => w[0].toUpperCase() + w.slice(1)).join(""), types = TYPES[p.id] ?? name;
    // A call: Name(, Name {, Name<, or the SwiftUI modifier .openCodeName(.
    return { id: p.id, own: new RegExp(`^(?:${types}|${name})`), also: ALSO[p.id], call: new RegExp(`(?<!(?:fun|struct|class|enum|interface|object|extension) )(?<![\\w.])(?:${types})(?:Host)?\\s*[({<]|\\.${name.replace(/^O/, "o")}\\s*[({]`) };
  });
  const sources = new Map(wanted.map((p) => [p.id, []]));
  for (const f of files) {
    const stem = basename(f).replace(/\.\w+$/, "");
    // The longest matching name wins: OpenCodeSessionListDock.kt belongs to the dock, not to the list.
    const owner = wanted.filter((p) => p.also?.test(stem) || p.own.test(stem)).sort((a, b) => (b.also?.test(stem) ? 99 : stem.match(b.own)[0].length) - (a.also?.test(stem) ? 99 : stem.match(a.own)[0].length))[0];
    if (owner) sources.get(owner.id).push(readFileSync(join(root, f), "utf8").replace(/\/\*[\s\S]*?\*\//g, "").replace(/\/\/.*$/gm, "").replace(/\n(#Preview|@\w*Preview\b)[\s\S]*$/, ""));
  }
  const orphans = wanted.filter((p) => !sources.get(p.id).length).map((p) => p.id);
  if (orphans.length) throw new Error(`relations.mjs finds no native source for: ${orphans.join(", ")}. Add its type name to TYPES.`);
  return Object.fromEntries(pages.map((p) => [p.id, SKIP.has(p.id) ? [] : wanted.filter((x) => x.id !== p.id && sources.get(p.id).some((s) => x.call.test(s))).map((x) => x.id)]));
}
