// node --test scripts/check-external-launch.test.mjs
import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { dirname, join } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { LANGUAGES, problemsIn, staleAllowances, withoutComments } from "./check-external-launch.mjs";

const kotlin = LANGUAGES.kotlin;
const SCREEN = "android/app/src/main/java/dev/opencode/mobile/ui/example/ExampleScreen.kt";
const rulesHit = (source, path = SCREEN, language = kotlin) => problemsIn(path, source, language).map((p) => p.rule);

test("an unguarded link launch is a problem, with its line", () => {
  const source = [
    "package dev.opencode.mobile.ui.example",
    "",
    "fun open(context: Context) {",
    '    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")))',
    "}",
  ].join("\n");
  assert.deepEqual(problemsIn(SCREEN, source, kotlin), [
    { path: SCREEN, line: 4, rule: "startActivity", hint: "open it with the external opener" },
  ]);
});

test("every Kotlin rule matches its call", () => {
  assert.deepEqual(rulesHit("activity.startActivityForResult(intent, 1)"), ["startActivity"]);
  assert.deepEqual(rulesHit("context.startActivities(arrayOf(intent))"), ["startActivity"]);
  assert.deepEqual(rulesHit('val chooser = Intent.createChooser(send, "Share")'), ["createChooser"]);
  assert.deepEqual(rulesHit("val handler = LocalUriHandler.current"), ["LocalUriHandler"]);
  assert.deepEqual(rulesHit("handler.openUri(url)"), ["openUri"]);
  assert.deepEqual(rulesHit("} catch (_: ActivityNotFoundException) {"), ["ActivityNotFoundException"]);
  assert.deepEqual(rulesHit("import android.content.ActivityNotFoundException"), ["ActivityNotFoundException"]);
});

test("a plain activity-result launcher is a problem, a guarded one is not", () => {
  const picker = "val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> use(uri) }";
  assert.deepEqual(rulesHit(picker), ["rememberLauncherForActivityResult"]);
  assert.deepEqual(rulesHit("import androidx.activity.compose.rememberLauncherForActivityResult"), ["rememberLauncherForActivityResult"]);
  // Permission prompts go through the wrapper too: there is no allowlist of screens.
  const permission = "val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }";
  assert.deepEqual(rulesHit(permission), ["rememberLauncherForActivityResult"]);
  assert.deepEqual(rulesHit("val picker = rememberGuardedLauncher(ActivityResultContracts.PickVisualMedia()) { uri -> use(uri) }"), []);
  assert.deepEqual(rulesHit("val ask = rememberHexGuardedLauncher(ActivityResultContracts.RequestPermission()) { granted = it }"), []);
});

test("only the two guarded launcher files may call rememberLauncherForActivityResult", () => {
  const allowed = Object.entries(kotlin.allow).filter(([, ids]) => ids.includes("rememberLauncherForActivityResult"));
  assert.deepEqual(allowed.map(([path]) => path.split("/").pop()).sort(), ["GuardedLauncher.kt", "HexGuardedLauncher.kt"]);
  for (const [path] of allowed) assert.deepEqual(rulesHit("val l = rememberLauncherForActivityResult(contract, onResult)", path), []);
});

test("the guarded calls pass", () => {
  const source = [
    "val externalOpener = LocalExternalOpener.current",
    "externalOpener.open(ExternalTarget.Web(SourceCode.URL))",
    "externalOpener.open(ExternalTarget.Share(send, title))",
    "fun startActivityTransition() = Unit",
    "val pending = PendingIntent.getActivity(context, 0, intent, flags)",
  ].join("\n");
  assert.deepEqual(rulesHit(source), []);
});

test("comments are not checked, strings are", () => {
  const source = [
    "// context.startActivity(intent) crashed here (#1229)",
    "/** Replaces [LocalUriHandler]. /* nested */ still ActivityNotFoundException */",
    'val docs = "https://example.com/a" // startActivity(',
    "val x = 1 /* Intent.createChooser( */ + 2",
  ].join("\n");
  assert.deepEqual(rulesHit(source), []);
  assert.equal(withoutComments(source).split("\n").length, 4);
  assert.match(withoutComments(source), /"https:\/\/example\.com\/a"/);
});

test("a call after a URL string on the same line is still found", () => {
  assert.deepEqual(rulesHit('open("https://example.com"); context.startActivity(intent)'), ["startActivity"]);
  assert.deepEqual(rulesHit('val raw = """a // b"""; handler.openUri(raw)'), ["openUri"]);
});

test("an allowed file may break only the rules it is allowed", () => {
  const [launcher, allowed] = Object.entries(kotlin.allow)[0];
  assert.ok(allowed.includes("startActivity"));
  assert.deepEqual(rulesHit("context.startActivity(intent)", launcher), []);
  assert.deepEqual(rulesHit("val handler = LocalUriHandler.current", launcher), ["LocalUriHandler"]);
});

test("an allowance nothing uses any more is reported", () => {
  const language = { ...kotlin, allow: { [SCREEN]: ["startActivity", "createChooser"] } };
  const sources = new Map([[SCREEN, "context.startActivity(intent) // Intent.createChooser(send, title)"]]);
  assert.deepEqual(staleAllowances(sources, language), [{ path: SCREEN, rule: "createChooser" }]);
  assert.deepEqual(staleAllowances(new Map(), language), [
    { path: SCREEN, rule: "startActivity" },
    { path: SCREEN, rule: "createChooser" },
  ]);
});

test("each language has its own rules and allowances", () => {
  for (const [name, language] of Object.entries(LANGUAGES)) {
    assert.ok(language.extension.startsWith("."), name);
    assert.ok(language.roots.length > 0, name);
    for (const ids of Object.values(language.allow)) {
      for (const id of ids) assert.ok(language.rules.some((rule) => rule.id === id), `${name}: unknown rule ${id}`);
    }
  }
  // A language with no rules finds nothing.
  assert.deepEqual(problemsIn("ios/Example.swift", "UIApplication.shared.open(url)", { ...LANGUAGES.swift, rules: [] }), []);
});

const swift = LANGUAGES.swift;
const VIEW = "ios/OpenCode Mobile/OpenCode Mobile/UI/Example/ExampleView.swift";
const swiftRulesHit = (source, path = VIEW) => problemsIn(path, source, swift).map((p) => p.rule);

test("every Swift rule matches its call", () => {
  assert.deepEqual(swiftRulesHit("func a(url: URL) { UIApplication.shared.open(url) }"), ["UIApplicationOpen"]);
  assert.deepEqual(swiftRulesHit("let b = view.environment(\\.openURL, OpenURLAction { _ in .handled })"), ["OpenURLAction"]);
  assert.deepEqual(swiftRulesHit("let c = OpenURLAction(handler: { _ in .handled })"), ["OpenURLAction"]);
});

test("the Swift calls that are fine pass, and comments are skipped", () => {
  const source = [
    "/// Never call UIApplication.shared.open(url) here.",
    "// OpenURLAction { url in … } belongs to the opener.",
    "@Environment(\\.openURL) private var openURL",
    "@Environment(\\.externalOpener) private var externalOpener",
    "externalOpener.request(.web(url))",
    "let settings = UIApplication.openSettingsURLString",
    "var action: OpenURLAction",
    "UIApplication.shared.openSessions.count",
  ].join("\n");
  assert.deepEqual(swiftRulesHit(source), []);
});

test("Swift allowances cover only the rules they name", () => {
  const [host] = Object.keys(swift.allow);
  assert.deepEqual(swiftRulesHit("await UIApplication.shared.open(url)", host), []);
  const markdown = Object.entries(swift.allow).find(([, ids]) => !ids.includes("UIApplicationOpen"))[0];
  assert.deepEqual(swiftRulesHit("UIApplication.shared.open(url)", markdown), ["UIApplicationOpen"]);
});

test("the repository passes", () => {
  const script = join(dirname(fileURLToPath(import.meta.url)), "check-external-launch.mjs");
  const run = spawnSync(process.execPath, [script], { encoding: "utf8" });
  assert.equal(run.status, 0, run.stderr);
});
