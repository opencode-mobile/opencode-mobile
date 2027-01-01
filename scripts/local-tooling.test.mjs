// Tests for build-slot.sh, lib/machine-lock.sh, wt.sh and the CI unit test runner. They use throwaway
// lock folders and repositories, no Xcode, Gradle, device or network.
import assert from "node:assert/strict";
import { execFileSync, spawn, spawnSync } from "node:child_process";
import { chmodSync, existsSync, mkdirSync, mkdtempSync, readFileSync, realpathSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { once } from "node:events";
import { test } from "node:test";

const scripts = import.meta.dirname;
const slot = join(scripts, "build-slot.sh");
const wt = join(scripts, "wt.sh");
const scratch = () => realpathSync(mkdtempSync(join(tmpdir(), "local-tooling-")));

const slotEnv = (dir, extra = {}) => ({
  ...process.env,
  OPENCODE_DEVICE_LOCK_DIR: dir,
  OPENCODE_LOCK_POLL_SECONDS: "0.1",
  OPENCODE_AGENT_PRIORITY: "nice",
  OPENCODE_BUILD_SLOTS_HELD: "",
  ...extra,
});

// Starts a build that holds its slot until its stdin closes, and waits until it runs.
async function holdSlot(dir, kind = "gradle", extra = {}) {
  const child = spawn(slot, [kind, "--", "bash", "-c", "echo running; cat >/dev/null"], { env: slotEnv(dir, extra) });
  await once(child.stdout, "data");
  return child;
}

test("a second build waits until the first one ends", async () => {
  const dir = scratch();
  const first = await holdSlot(dir);
  const second = spawn(slot, ["gradle", "--", "echo", "second"], { env: slotEnv(dir) });
  let out = "";
  second.stdout.on("data", (chunk) => (out += chunk));
  const [notice] = await once(second.stderr, "data");
  assert.match(String(notice), /waiting for build-gradle \(held by pid \d+/);
  assert.equal(out, "");
  first.stdin.end();
  const [code] = await once(second, "close");
  assert.equal(code, 0);
  assert.equal(out, "second\n");
});

test("xcode and gradle builds do not block each other, and extra slots can be allowed", async () => {
  const dir = scratch();
  const first = await holdSlot(dir, "gradle");
  const other = spawnSync(slot, ["xcode", "--", "echo", "ok"], { env: slotEnv(dir), encoding: "utf8" });
  assert.equal(other.stdout, "ok\n");
  const extra = spawnSync(slot, ["gradle", "--", "echo", "ok"], {
    env: slotEnv(dir, { OPENCODE_BUILD_SLOTS: "2" }),
    encoding: "utf8",
  });
  assert.equal(extra.stdout, "ok\n");
  first.stdin.end();
  await once(first, "close");
});

test("the slot is free again after its holder is killed", async () => {
  const dir = scratch();
  const holder = await holdSlot(dir);
  holder.kill("SIGKILL");
  await once(holder, "exit");
  const next = spawnSync(slot, ["gradle", "--", "echo", "ok"], { env: slotEnv(dir), encoding: "utf8", timeout: 20_000 });
  assert.equal(next.stdout, "ok\n");
  holder.stdin.destroy();
});

test("a daemon left behind by a build does not keep the slot", () => {
  const dir = scratch();
  const daemon = "nohup sleep 30 >/dev/null 2>&1 & echo $!";
  const first = spawnSync(slot, ["gradle", "--", "bash", "-c", daemon], { env: slotEnv(dir), encoding: "utf8" });
  try {
    const next = spawnSync(slot, ["gradle", "--", "echo", "ok"], { env: slotEnv(dir), encoding: "utf8", timeout: 20_000 });
    assert.equal(next.stdout, "ok\n");
  } finally {
    try { process.kill(Number(first.stdout)); } catch {}
  }
});

test("a build past its limit is stopped with its children and exits 124", () => {
  const script = `log() { echo "test: $*" >&2; }; source "${join(scripts, "lib/machine-lock.sh")}"
    run_limited 2 bash -c 'sleep 60 & echo $!; wait'; echo "status $?"`;
  const result = spawnSync("bash", ["-c", script], { env: slotEnv(scratch()), encoding: "utf8", timeout: 30_000 });
  const [pid, status] = result.stdout.trim().split("\n");
  assert.equal(status, "status 124");
  assert.match(result.stderr, /stopped after 2s/);
  assert.ok(Number(pid) > 1);
  // A killed process keeps its pid until its new parent collects it.
  const gone = () => spawnSync("ps", ["-o", "stat=", "-p", pid], { encoding: "utf8" }).stdout.replace(/Z.*/, "").trim() === "";
  for (let i = 0; i < 50 && !gone(); i++) spawnSync("sleep", ["0.1"]);
  assert.ok(gone());
});

test("only a running CI job, not an installed runner, puts builds at background priority", () => {
  const priority = (running) => {
    const bin = scratch();
    writeFileSync(join(bin, "pgrep"), `#!/bin/sh\n[ "$2" = "${running}" ]\n`, { mode: 0o755 });
    const script = `log() { :; }; source "${join(scripts, "lib/machine-lock.sh")}"; echo "$agent_priority"`;
    const env = { ...slotEnv(scratch()), OPENCODE_AGENT_PRIORITY: "", PATH: `${bin}:${process.env.PATH}` };
    return spawnSync("bash", ["-c", script], { env, encoding: "utf8" }).stdout.trim();
  };
  assert.equal(priority("Runner.Listener"), "nice");
  assert.equal(priority("Runner.Worker"), "background");
});

test("the build's exit status is passed on and a nested call does not wait for itself", () => {
  const dir = scratch();
  assert.equal(spawnSync(slot, ["gradle", "--", "bash", "-c", "exit 65"], { env: slotEnv(dir) }).status, 65);
  const nested = spawnSync(slot, ["gradle", "--", slot, "gradle", "--", "echo", "inner"], {
    env: slotEnv(dir), encoding: "utf8", timeout: 20_000,
  });
  assert.equal(nested.stdout, "inner\n");
});

function repo() {
  const root = scratch();
  const main = join(root, "app");
  const git = (cwd, ...args) => execFileSync("git", args, { cwd, encoding: "utf8", stdio: ["ignore", "pipe", "ignore"] }).trim();
  execFileSync("git", ["init", "-q", "--bare", "-b", "main", join(root, "origin.git")]);
  execFileSync("git", ["clone", "-q", join(root, "origin.git"), main], { stdio: "ignore" });
  for (const [key, value] of [["user.name", "Test"], ["user.email", "test@example.com"], ["commit.gpgsign", "false"]]) git(main, "config", key, value);
  mkdirSync(join(main, "android"));
  writeFileSync(join(main, "android/build.txt"), "x");
  writeFileSync(join(main, ".gitignore"), "local.properties\nbuild/\n");
  git(main, "add", ".");
  git(main, "commit", "-qm", "first");
  git(main, "push", "-q", "origin", "HEAD:main");
  // Stands in for gh: $GH_TITLE, $GH_LABELS and $GH_MERGED are its answers.
  const gh = join(root, "gh");
  writeFileSync(gh, '#!/bin/bash\ncase "$*" in *title*) echo "$GH_TITLE";; *labels*) echo "$GH_LABELS";; *headRefOid*) echo "$GH_MERGED";; esac\n');
  chmodSync(gh, 0o755);
  mkdirSync(join(root, "sdk"));
  const run = (cwd, args, env = {}) => spawnSync(wt, args, {
    cwd, encoding: "utf8", env: { ...process.env, GH: gh, ANDROID_HOME: join(root, "sdk"), ...env },
  });
  return { root, main, git, run };
}

test("new names the branch after the issue and writes the SDK path", () => {
  const { root, main, git, run } = repo();
  const path = run(main, ["new", "12"], { GH_TITLE: "Fix: the App's crash!", GH_LABELS: "bug" }).stdout.trim();
  assert.equal(path, join(root, "app-12-fix-the-app-s-crash"));
  assert.equal(git(path, "branch", "--show-current"), "fix/12-fix-the-app-s-crash");
  assert.equal(readFileSync(join(path, "android/local.properties"), "utf8"), `sdk.dir=${join(root, "sdk")}\n`);
  const imported = run(main, ["new", "13", "short name"], { GH_TITLE: "OPE-7: Long title" }).stdout.trim();
  assert.equal(git(imported, "branch", "--show-current"), "feature/ope-7-short-name");
});

test("done refuses uncommitted and unmerged work, and removes merged work", () => {
  const { main, git, run } = repo();
  const path = run(main, ["new", "chore/demo"]).stdout.trim();
  writeFileSync(join(path, "note.txt"), "x");
  const dirty = run(path, ["done"]);
  assert.equal(dirty.status, 1);
  assert.match(dirty.stderr, /uncommitted changes/);
  git(path, "add", ".");
  git(path, "commit", "-qm", "note");
  const unmerged = run(main, ["done", "chore/demo"]);
  assert.equal(unmerged.status, 1);
  assert.match(unmerged.stderr, /unmerged commits/);
  assert.ok(existsSync(path));
  // Squash-merged: the commit is not on main, but it is the merged PR's head.
  const merged = run(main, ["done", "chore/demo"], { GH_MERGED: git(path, "rev-parse", "HEAD") });
  assert.equal(merged.status, 0, merged.stderr);
  assert.ok(!existsSync(path));
  assert.equal(git(main, "branch", "--list", "chore/demo"), "");
});

test("done keeps ignored files that are not build output, and never removes the main checkout", () => {
  const { main, run } = repo();
  writeFileSync(join(main, ".git/info/exclude"), ".env\n");
  const path = run(main, ["new", "chore/demo"]).stdout.trim();
  mkdirSync(join(path, "build"));
  writeFileSync(join(path, "build/out.txt"), "x");
  writeFileSync(join(path, ".env"), "x");
  const kept = run(path, ["done"]);
  assert.equal(kept.status, 1);
  assert.match(kept.stderr, /ignored files first:\n\.env\n$/);
  assert.ok(existsSync(join(path, ".env")));
  rmSync(join(path, ".env"));
  assert.equal(run(main, ["done", path]).status, 0);
  assert.ok(!existsSync(path));
  assert.equal(run(main, ["done"]).status, 1);
  assert.ok(existsSync(main));
});

// Runs the --keep watcher with a stand-in xcrun that records its calls.
function watcher(dir, udid, extra = {}) {
  writeFileSync(join(dir, "xcrun"), `#!/bin/sh\necho "$@" >> "${dir}/calls"\n`, { mode: 0o755 });
  writeFileSync(join(dir, "ios.kept"), "/checkout\ntoken-1\n");
  const args = ["ios", udid, "-", join(dir, "ios"), "token-1", "0"];
  return spawn(join(scripts, "lib/stop-kept-device.sh"), args, {
    env: { ...process.env, PATH: `${dir}:${process.env.PATH}`, OPENCODE_LOCK_POLL_SECONDS: "0.1", ...extra },
  });
}

test("a kept device is shut down when its time is up, but not while someone uses it", async () => {
  const dir = scratch();
  const user = spawn("perl", ["-e", 'use Fcntl ":flock"; open(F, ">>", $ARGV[0]); flock(F, LOCK_EX); $| = 1; print "held"; <STDIN>', join(dir, "ios.lock")]);
  await once(user.stdout, "data");
  const watch = watcher(dir, "UDID-1");
  const closed = once(watch, "close");
  await new Promise((resolve) => setTimeout(resolve, 300));
  assert.ok(!existsSync(join(dir, "calls")));
  user.stdin.end();
  await closed;
  assert.equal(readFileSync(join(dir, "calls"), "utf8"), "simctl shutdown UDID-1\n");
});

test("a newer --keep replaces the earlier watcher", async () => {
  const dir = scratch();
  const user = spawn("perl", ["-e", 'use Fcntl ":flock"; open(F, ">>", $ARGV[0]); flock(F, LOCK_EX); $| = 1; print "held"; <STDIN>', join(dir, "ios.lock")]);
  await once(user.stdout, "data");
  const watch = watcher(dir, "UDID-1");
  const closed = once(watch, "close");
  writeFileSync(join(dir, "ios.kept"), "/checkout\ntoken-2\n");
  user.stdin.end();
  assert.equal((await closed)[0], 0);
  assert.ok(!existsSync(join(dir, "calls")));
});

// Runs the CI unit test runner with a stand-in xcodebuild that prints these lines and never exits.
function hungTestRun(lines) {
  const dir = scratch();
  writeFileSync(join(dir, "output"), lines.join("\n") + "\n");
  writeFileSync(join(dir, "xcodebuild"), `#!/bin/sh\ncat "${dir}/output"\nexec sleep 60\n`, { mode: 0o755 });
  writeFileSync(join(dir, "xcrun"), "#!/bin/sh\n", { mode: 0o755 });
  return spawnSync("bash", [join(scripts, "../.github/scripts/run-ios-unit-tests.sh"), "UDID-1", "10"], {
    env: { ...process.env, PATH: `${dir}:${process.env.PATH}`, EXIT_GRACE_SECONDS: "0" },
    encoding: "utf8",
  });
}

const xctestPassed = "Test Suite 'All tests' passed at 2026-01-01 10:00:00.000.";
const swiftPassed = "\u2714 Test run with 617 tests in 32 suites passed after 26.010 seconds.";

test("a test run that passed but did not exit counts as passed", () => {
  assert.equal(hungTestRun([xctestPassed, swiftPassed]).status, 0);
});

test("a test run whose app crashed fails, whatever the relaunched app printed", () => {
  const relaunch = "Restarting after unexpected exit, crash, or test timeout; summary will include totals from previous launches.";
  const run = hungTestRun([relaunch, xctestPassed, swiftPassed]);
  assert.equal(run.status, 65);
  assert.match(run.stdout, /::error title=Test app crashed::/);
});
