#!/usr/bin/env node
// Sync bench against a running harness: resets the app request counters, waits
// for a trigger (Enter, or a fixed time), and prints what the app did since the
// reset: requests per route class, time to the first request, time to the first
// session-list response per project, and each event stream's first frame.

import path from "node:path";
import readline from "node:readline";

const HELP = `Usage: node scripts/scenario-harness/sync-bench.mjs [options]

  --ui <url>        Harness control URL (default http://127.0.0.1:4500)
  --seconds <n>     Collect for n seconds after the reset (default: until Enter)
  --settle <n>      Stop once no app request arrived for n seconds (after the first one)
                    and every open event stream has had its first frame
  --max-seconds <n> Upper bound for --settle and Enter (default 60)
  --label <text>    Label stored in the JSON output (build, cell, ...)
  --fault <json>    POST this to /harness/fault right after the reset, e.g.
                    '{"sseFirstFrameDelayMs":4000,"sseFirstFrameMatch":"acme-ledger"}'
  --json            Print JSON only (no table)
  --full            Include every request in the JSON

Typical use: start the bench, then cold-start or foreground the app.`;

const args = { ui: "http://127.0.0.1:4500", seconds: null, settle: null, maxSeconds: 60, label: null, fault: null, json: false, full: false };
const argv = process.argv.slice(2);
for (let i = 0; i < argv.length; i += 1) {
  const flag = argv[i];
  const next = () => argv[++i];
  if (flag === "--help" || flag === "-h") {
    console.log(HELP);
    process.exit(0);
  } else if (flag === "--ui") args.ui = next();
  else if (flag === "--seconds") args.seconds = Number(next());
  else if (flag === "--settle") args.settle = Number(next());
  else if (flag === "--max-seconds") args.maxSeconds = Number(next());
  else if (flag === "--label") args.label = next();
  else if (flag === "--fault") args.fault = JSON.parse(next());
  else if (flag === "--json") args.json = true;
  else if (flag === "--full") args.full = true;
  else {
    console.error(`Unknown flag ${flag}\n\n${HELP}`);
    process.exit(2);
  }
}

async function api(route, body) {
  const res = await fetch(args.ui + route, {
    method: body === undefined ? "GET" : "POST",
    headers: { "content-type": "application/json" },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(`${route}: ${data.error ?? res.statusText}`);
  return data;
}

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const log = (line) => {
  if (!args.json) process.stderr.write(line + "\n");
};

function waitForEnter() {
  return new Promise((resolve) => {
    const rl = readline.createInterface({ input: process.stdin });
    rl.once("line", () => {
      rl.close();
      resolve();
    });
    rl.once("close", resolve);
  });
}

async function waitForSettle(seconds) {
  let lastTotal = -1;
  let quietSince = Date.now();
  for (;;) {
    await sleep(250);
    const summary = await api("/harness/history/requests");
    const waitingFrame = summary.streams.some((s) => s.status === "sse open" && s.firstFrameMs == null);
    if (summary.total !== lastTotal) {
      lastTotal = summary.total;
      quietSince = Date.now();
    } else if (summary.total > 0 && !waitingFrame && Date.now() - quietSince >= seconds * 1000) return;
  }
}

const state = await api("/harness/state");
const protocol = state.server?.protocol ?? "?";
const projects = state.server?.projects ?? (state.server?.project ? [state.server.project] : []);

await api("/harness/history/reset", {});
if (args.fault) await api("/harness/fault", args.fault);
log(`Counters reset (${protocol}, ${projects.length} project(s)).`);

const waits = [];
if (args.seconds) waits.push(sleep(args.seconds * 1000));
if (args.settle) waits.push(waitForSettle(args.settle));
if (!waits.length) {
  log("Trigger the app now, then press Enter.");
  waits.push(waitForEnter());
} else {
  log(`Collecting (${[args.seconds && `${args.seconds}s`, args.settle && `settle ${args.settle}s`].filter(Boolean).join(" or ")})...`);
}
if (!args.seconds) waits.push(sleep(args.maxSeconds * 1000));
await Promise.race(waits);

const summary = await api(`/harness/history/requests${args.full ? "?full=1" : ""}`);
const label = (dir) => (dir == null ? "*" : path.basename(dir));
const streamKey = (s) => {
  const base = s.path.split("?")[0];
  return s.directory ? `${base} ${label(s.directory)}` : base;
};
const result = {
  label: args.label,
  protocol,
  collectedMs: summary.elapsedMs,
  total: summary.total,
  firstRequestMs: summary.firstRequestMs,
  classes: Object.fromEntries(Object.entries(summary.classes).map(([name, c]) => [name, c.count])),
  classFirstMs: Object.fromEntries(Object.entries(summary.classes).filter(([, c]) => c.firstMs != null).map(([name, c]) => [name, c.firstMs])),
  firstListResponseMs: Object.fromEntries(
    [...new Set([...projects, ...Object.keys(summary.firstList)])].map((dir) => [label(dir === "*" ? null : dir), summary.firstList[dir]?.responseMs ?? null]),
  ),
  streams: summary.streams.map((s) => ({ stream: streamKey(s), id: s.id, requestMs: s.requestMs, openMs: s.openMs, firstFrameMs: s.firstFrameMs, closedMs: s.closedMs, status: s.status })),
  ...(args.full ? { requests: summary.requests } : {}),
};

if (!args.json) {
  const fmt = (v) => (v == null ? "-" : `${v}ms`);
  log("");
  log(`${result.label ? `${result.label} · ` : ""}${protocol} · ${result.total} request(s) in ${result.collectedMs}ms · first request ${fmt(result.firstRequestMs)}`);
  log("");
  log("class      count  first");
  for (const [name, count] of Object.entries(result.classes)) log(`${name.padEnd(10)} ${String(count).padStart(5)}  ${fmt(result.classFirstMs[name])}`);
  log("");
  log("first session list response");
  for (const [name, ms] of Object.entries(result.firstListResponseMs)) log(`  ${name.padEnd(24)} ${fmt(ms)}`);
  log("");
  log("event streams (request / open / first frame / closed)");
  if (!result.streams.length) log("  none");
  for (const s of result.streams) log(`  #${s.id} ${s.stream.padEnd(32)} ${fmt(s.requestMs)} / ${fmt(s.openMs)} / ${fmt(s.firstFrameMs)} / ${fmt(s.closedMs)}`);
  log("");
}
console.log(JSON.stringify(result, null, args.json ? 2 : 0));
process.exit(0);
