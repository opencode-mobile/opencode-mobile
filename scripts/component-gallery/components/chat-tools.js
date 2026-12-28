// Component group: chat-tools. Values are read from the native components on both platforms.
(() => {
  const { esc, I, sel, text, bool, DOTS, dotRadius } = Kit;
  const isA = (ctx) => ctx?.platform === "android";
  const fmt = (s) => `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`;
  const on = (v) => v === true || v === "true";
  const has = (v) => v !== undefined && v !== null && String(v) !== "";
  const clock = (s, cls = "") => `<span class="ct-time ${cls}" data-ct-el="${s}">${fmt(s)}</span>`;
  const chev = (size, color) => `<span class="ct-chev" style="color:var(--${color})">${I("chevron_right", size)}</span>`;
  const wrap = (tappable, cls, body, label) => tappable
    ? `<button class="${cls} ct-btn press" aria-label="${esc(label)}">${body}</button>`
    : `<div class="${cls}" aria-label="${esc(label)}">${body}</div>`;

  // Tool images: the gallery a run's images form under its block in every timeline style (#1097).
  const tile = (extra = "", over = "") => `<span class="ct-img-tile ${extra}">${I("image", 20)}${over ? `<span class="ct-img-over">${esc(over)}</span>` : ""}</span>`;
  const toolImages = (count, ctx) => {
    const n = Number(count) || 0;
    if (!n) return "";
    if (Kit.components["image-gallery"]) return Kit.use("image-gallery", { count: String(n), tiles: "loaded" }, ctx);
    if (n === 1) return `<div class="ct-img ct-img-1">${tile()}</div>`;
    if (n === 2) return `<div class="ct-img ct-img-2">${tile()}${tile()}</div>`;
    if (n === 3) return `<div class="ct-img ct-img-3">${tile("ct-img-lead")}${tile()}${tile()}</div>`;
    return `<div class="ct-img ct-img-4">${tile()}${tile()}${tile()}${tile("", n > 4 ? `+${n - 3}` : "")}</div>`;
  };
  const withImages = (html, p, ctx) => (Number(p.images) ? `<div class="ct-with-img">${html}<div class="ct-with-img-g">${toolImages(p.images, ctx)}</div></div>` : html);
  const imageParam = sel("images", ["0", "1", "2", "3", "4", "6"], "0", "tool images");

  // Tool Call Card
  const cardDot = { pending: "warning", running: "warning", completed: "success", error: "error", interrupted: "text-weak" };
  const toolCard = (p, ctx) => {
    const add = Number(p.additions) || 0, del = Number(p.deletions) || 0;
    const diffInner = Kit.components["diff-stat"] ? Kit.use("diff-stat", { additions: add ? String(add) : "", deletions: del ? String(del) : "", style: "caption", separator: "space", disabled: false }, ctx) : `${add ? `<span class="add">+${add}</span>` : ""}${add && del ? " " : ""}${del ? `<span class="del">−${del}</span>` : ""}`;
    const diff = add || del ? `<span class="ct-tc-diff t-caption">${diffInner}</span>` : "";
    const meta = has(p.subtitle) || diff ? `<span class="ct-tc-meta"><span class="ct-tc-sub t-caption">${esc(p.subtitle)}</span>${diff}</span>` : "";
    const errColor = p.status === "interrupted" ? "text-weak" : "error";
    // iOS folds the decline note into errorText; Android draws it as its own muted line.
    const errBody = isA(ctx) ? p.errorText : [p.errorText, p.note].filter(has).join("\n");
    const err = has(errBody) ? `<span class="ct-tc-err t-caption" style="color:var(--${errColor})">${esc(errBody)}</span>` : "";
    const note = isA(ctx) && has(p.note) ? `<span class="ct-tc-err t-caption" style="color:var(--text-weak)">${esc(p.note)}</span>` : "";
    const body = `<span class="ct-tc-dot" style="background:var(--${cardDot[p.status]})"></span><span class="ct-tc-bd"><span class="ct-tc-title t-heading">${esc(p.title)}</span>${meta}${err}${note}</span>`;
    return withImages(wrap(on(p.tappable), "ct-tc", body, [p.status, p.title, p.subtitle, p.errorText, p.note].filter(has).join(", ")), p, ctx);
  };

  // Activity Card
  const activityIcon = (name, ctx) => ({ read: "description", search: "search", edit: "edit", command: "terminal", fetch: "cloud", agent: "agent", thought: "architecture", skill: isA(ctx) ? "list" : "slash", other: "widgets" }[name]);
  const activitySamples = (android) => ({
    oneTool: { live: 12, summary: android ? "1 step · 1 command" : "4 steps · 1 read · 1 search · 1 edit · 1 command", current: ["command", android ? "Running ./gradlew :app:testDebugUnitTest" : "Running xcodebuild test -scheme OpenCode Mobile", 0, 12] },
    twoAgents: { live: 64, summary: android ? "6 steps · 3 reads · 1 search · 1 agent · 1 edit" : "8 steps · 3 reads · 1 search · 2 agents · 2 edits", agents: android ? [["Explore", 'Searching "branchPill"', 64], ["Review", "Reading SessionHeader.kt", 21]] : [["Explore", 'Searching "branchPill"', 42], ["General", "Reading GitStatusRepository.swift", 9]], current: ["edit", android ? "Editing SessionChatRepoStrip.kt" : "Editing SessionChatRepoStrip.swift", 1, 3] },
    justFinished: { live: 9, summary: "3 steps · 2 reads · 1 search", current: ["search", 'Searched "branchPill"', 0, null, false] },
    waiting: { live: android ? 40 : 30, summary: android ? "4 steps · 2 reads · 2 agents" : "3 steps · 2 reads · 1 agent", agents: android ? [["Explore", 'Searching "branchPill"', 64], ["Review", "Reading SessionHeader.kt", 21]] : [["Explore", "Find where branch names render", 20]], idle: "Waiting for agents" },
    settled: { worst: "completed", steps: 6, summary: android ? "Read, Grep, Edit, Agent" : "Read, Grep, Edit" },
    settledAgents: { worst: "completed", steps: android ? 4 : 3, summary: android ? "Agent, Read, Thought" : "Agent, Thought", agents: android ? [["Explore", "Found 3 call sites of branchPill"], ["Review", "Review the session header"]] : [["Explore", "Branch names render in SessionChatRepoStrip"], ["General", "Check how GitStatusRepository refreshes"]] },
    settledFailure: { worst: "failed", steps: android ? 7 : 5, summary: android ? "Read, Grep, Edit, Shell, Agent" : "Read, Edit, Shell" },
    settledStopped: { worst: "interrupted", steps: 2, summary: "Read, Shell" },
  });
  const worstColor = { completed: "success", failed: "error", interrupted: "text-weak" };
  const acAgents = (agents, ctx) => {
    if (!agents?.length) return "";
    const rows = agents.map(([name, action, secs], i) => `${i ? '<span class="ct-ac-hair ct-ac-inset"></span>' : ""}<button class="ct-ac-agent ct-btn press" data-ct-note="Agent row tapped: opens its child session" aria-label="${esc(`${name}, ${action}`)}"><span class="ct-ac-tile">${esc(name[0].toUpperCase())}</span><span class="ct-ac-name t-secondary">${esc(name)}</span><span class="ct-ac-act t-secondary">${esc(action)}</span>${secs != null ? clock(secs, "ct-ac-time") : ""}${chev(isA(ctx) ? 16 : 14, "icon-base")}</button>`).join("");
    return `<div class="ct-ac-agents"><span class="ct-ac-hair"></span><span class="ct-ac-label">${agents.length === 1 ? "AGENT" : `${agents.length} AGENTS`}</span>${rows}</div>`;
  };
  const acFooterBody = (s, ctx) => {
    const cc = s.current;
    if (cc) {
      const running = cc[4] !== false;
      return `<span class="ct-ac-ficon">${I(activityIcon(cc[0], ctx), 16)}</span><span class="ct-ac-ftitle t-secondary">${esc(cc[1])}</span>${running && cc[2] > 0 ? `<span class="t-caption ct-ac-extra">+${cc[2]}</span>` : ""}${running && cc[3] != null ? clock(cc[3], "ct-ac-time") : ""}${chev(isA(ctx) ? 16 : 14, "text-base")}`;
    }
    return `<span class="ct-ac-ftitle ct-ac-idle t-secondary">${esc(s.idle ?? "Thinking…")}</span>${chev(isA(ctx) ? 16 : 14, "text-base")}`;
  };
  const activityCard = (p, ctx) => {
    const android = isA(ctx);
    const s = activitySamples(android)[p.sample];
    if (s.live != null) {
      const head = `<span class="ct-ac-headrow"><span class="ct-ac-work t-secondary">Working</span>${clock(s.live, "ct-ac-time")}</span>`;
      const summary = `<span class="ct-ac-sum t-caption">${esc(s.summary)}</span>`;
      // iOS makes the header a button that opens the sheet. Android leaves it inert.
      const header = android ? `<div class="ct-ac-head">${head}${summary}</div>` : `<button class="ct-ac-head ct-btn press" data-ct-note="Card tapped: opens the activity sheet">${head}${summary}</button>`;
      const footer = `<button class="ct-ac-foot ct-btn press" data-ct-note="Card tapped: opens the activity sheet" ${p.sample === "oneTool" && on(p.cycle) ? 'data-ct-cycle="1"' : ""}><span class="ct-ac-fbody">${acFooterBody(s, ctx)}</span></button>`;
      return withImages(`<div class="ct-ac">${header}${acAgents(s.agents, ctx)}${footer}</div>`, p, ctx);
    }
    const steps = `<span class="ct-ac-count">${s.steps}</span><span class="${android ? "ct-ac-strong" : "ct-ac-base"}"> steps</span>`;
    const line = `<button class="ct-ac-settled ct-btn press" data-ct-note="Card tapped: opens the activity sheet"><span class="ct-ac-dot" style="background:var(--${worstColor[s.worst]})"></span><span class="ct-ac-stext t-secondary">${steps}<span class="ct-ac-base"> · ${esc(s.summary)}</span></span>${chev(android ? 16 : 14, "icon-base")}</button>`;
    return withImages(`<div class="ct-ac ${s.agents ? "ct-ac-hasagents" : ""}">${line}${acAgents(s.agents, ctx)}</div>`, p, ctx);
  };

  // Activity Line
  const lineText = { running: "Running ./gradlew test", finished: "Edited 2 files · Ran 2 commands", long: "Edited 2 files · Ran 2 commands · Used 1 agent · Read 3 files · Thought 5 times", thought: "Thought" };
  const lineRow = (txt, { secs, failed = 0, note = "Line tapped: opens the activity sheet" } = {}, ctx) => `<button class="ct-al ct-btn press" data-ct-note="${note}" aria-label="${esc(txt)}"><span class="ct-al-text t-secondary${secs != null ? " ct-al-run" : ""}">${esc(txt)}</span>${secs != null ? clock(secs, "ct-ac-time") : ""}${failed ? `<span class="ct-al-failed t-secondary">· ${failed} failed</span>` : ""}${chev(isA(ctx) ? 16 : 14, "text-weak")}</button>`;
  const activityLine = (p, ctx) => {
    const failed = Number(p.failed) || 0;
    const child = lineRow("Explore: Searching roundTotal", { secs: 9, note: "Agent line tapped: opens its child session" }, ctx);
    const run = p.sample === "running"
      ? (on(p.agent) ? lineRow("Editing InvoiceTotals.kt", { secs: 2 }, ctx) + child : lineRow(lineText.running, { secs: 4 }, ctx))
      : lineRow(lineText[p.sample], { failed }, ctx);
    const stack = `<div class="ct-al-stack">${run}</div>`;
    const msg = (t) => `<p class="ct-al-msg t-body">${t}</p>`;
    const html = on(p.messages) ? `<div class="ct-al-turn">${msg("Found it. Each line is rounded before tax is added, so the cents drift.")}${stack}${msg("Totals are now rounded once, after tax. All 148 tests pass.")}</div>` : stack;
    return withImages(html, p, ctx);
  };

  // Child Session Row, Shell Row, Task Row
  const childColor = { "waiting for input": "warning", failed: "error" };
  const childRow = (p) => {
    const st = p.status === "none" ? "" : p.status;
    const trailing = `${st ? `<span class="t-caption" style="color:var(--${childColor[st] ?? "text-weaker"})">${esc(st)}</span>` : ""}${on(p.showElapsed) ? `<span class="ct-digits t-caption">${esc(p.elapsed)}</span>` : ""}${on(p.tappable) ? chev(16, "icon-strong-base") : ""}`;
    const body = `<span class="ct-avatar">${esc((p.title[0] ?? "?").toUpperCase())}</span><span class="ct-lr-text"><span class="ct-lr-title"><span class="t-heading ct-ell">${esc(p.title)}</span>${on(p.showCaption) ? `<span class="t-caption ct-weaker">${esc(p.caption)}</span>` : ""}</span>${on(p.showSubtitle) ? `<span class="t-caption ct-ell ct-base">${esc(p.subtitle)}</span>` : ""}</span><span class="ct-lr-trail">${trailing}</span>`;
    return wrap(on(p.tappable), "ct-lr", body, [p.title, p.subtitle, st, p.elapsed].filter(has).join(", "));
  };
  const shellRow = (p, ctx) => {
    const longCmd = isA(ctx) ? "./gradlew :app:testDebugUnitTest --tests 'dev.example.sessionchat.SessionChatViewModelTest' --info --stacktrace" : "for i in $(seq 1 40); do echo line $i; sleep 0.5; done && ./scripts/build.sh --release --verbose";
    const multi = "npm run build\nnpm test";
    const raw = p.command === "long" ? longCmd : p.command === "multiline" ? multi : "npm test";
    // Android joins a multi-line command; iOS draws it with lineLimit(1), which stops at the first newline.
    const cmd = isA(ctx) ? raw.split("\n").map((x) => x.trim()).filter(Boolean).join(" ") : raw.split("\n")[0];
    const desc = isA(ctx) ? "Run the unit tests" : "Run the test suite";
    const trailing = `${on(p.showElapsed) ? clock(72, "ct-digits t-caption") : ""}${on(p.tappable) ? chev(16, "icon-strong-base") : ""}`;
    const body = `<span class="ct-avatar ct-avatar-ic">${I("terminal", 16)}</span><span class="ct-lr-text"><span class="t-code ct-ell">${esc(cmd)}</span>${on(p.showDescription) ? `<span class="t-caption ct-ell ct-base">${esc(desc)}</span>` : ""}</span><span class="ct-lr-trail">${trailing}</span>`;
    return wrap(on(p.tappable), "ct-lr", body, `Shell, ${cmd}`);
  };
  const taskSamples = {
    running: ["Find the session store", "explore", "Searching SessionStore", "7 tools", "0:42"],
    waiting: ["Run the test suite", "", "Waiting for input", "", "1:35"],
    done: ["Review the diff", "review", "No blocking issues; two nits in the parser", "4m ago", "1:20"],
    failed: ["Migrate the fixtures", "", "Rate limited", "6m ago", "0:20"],
    stopped: ["Profile the parser", "explore", "Stopped", "8m ago", ""],
  };
  const taskDetail = { running: "text-base", waiting: "warning", done: "text-base", failed: "error", stopped: "error" };
  const iosSpinner = () => `<span class="ct-spin-ios">${Array.from({ length: 8 }, (_, i) => `<i style="--a:${i * 45}deg;--o:${(i + 1) / 8}"></i>`).join("")}</span>`;
  const androidSpinner = () => '<svg class="ct-spin-android" viewBox="0 0 14 14" aria-hidden="true"><circle class="tr" cx="7" cy="7" r="6"></circle><circle class="hd" cx="7" cy="7" r="6"></circle></svg>';
  const taskGlyph = (st, ctx) => {
    if (st === "running") return isA(ctx) ? androidSpinner() : iosSpinner();
    if (st === "waiting") return '<span class="ct-task-dot ct-pulse"></span>';
    if (st === "done") return `<span style="color:var(--text-strong)">${I("check", 16)}</span>`;
    return '<span class="ct-task-bang">!</span>';
  };
  const taskRow = (p, ctx) => {
    const [title, tag, detail, caption, time] = taskSamples[p.state];
    const side = time || caption ? `<span class="ct-task-side">${time ? `<span class="ct-digits t-caption">${esc(time)}</span>` : ""}${caption ? `<span class="t-caption ct-weaker">${esc(caption)}</span>` : ""}</span>` : "";
    const tagHtml = on(p.showTag) && tag ? (Kit.components.tag ? `<span class="ct-tag-host">${Kit.use("tag", { size: "small", tone: "neutral", title: tag }, ctx)}</span>` : `<span class="ct-tag">${esc(tag)}</span>`) : "";
    const body = `<span class="ct-avatar">${taskGlyph(p.state, ctx)}</span><span class="ct-lr-text"><span class="ct-lr-title ct-task-title"><span class="t-heading ct-ell">${esc(title)}</span>${tagHtml}</span>${on(p.showDetail) ? `<span class="t-caption ct-ell" style="color:var(--${taskDetail[p.state]})">${esc(detail)}</span>` : ""}</span><span class="ct-lr-trail">${side}${on(p.tappable) ? chev(16, "icon-strong-base") : ""}</span>`;
    return wrap(on(p.tappable), "ct-lr", body, [title, tag, p.state, detail, caption, time].filter(has).join(", "));
  };

  // Step Rail
  const railData = (android) => ({
    oneRunning: android
      ? [["s", "SessionChatScreen.kt", "", "completed"], ["s", "branchPill", "4 matches", "completed"], ["s", "Running ./gradlew :app:testDebugUnitTest", "", "running", { secs: 12 }]]
      : [["s", "SessionChatView.swift", "", "completed"], ["s", "timelineStyle", "14 matches", "completed"], ["s", "Running xcodebuild test -scheme OpenCode…", "", "running", { secs: 0 }]],
    parallel: android
      ? [["s", "Thought · 3.2s", "", "completed"], ["s", "Reading OpenCodeStepRail.kt", "", "running", { secs: 3 }], ["s", "Searching statusDot", "", "running", { secs: 2, branch: true }], ["c", "explore", "Find where the branch pill is rendered · 6 tools so far", "running", { secs: 64 }]]
      : [["s", "Package.swift", "", "completed"], ["s", "Editing TimelineBlocks.swift", "", "running", { secs: 3 }], ["s", "Searching stepRail", "", "running", { secs: 0, branch: true }], ["c", "explore", "Find every timeline caller · 6 tools so far", "running", { secs: 42 }]],
    folded: android
      ? [["f", 6, "failed"], ["s", "OpenCodeStepRail.kt", "", "completed", { add: 18, del: 4 }], ["s", "Ran ./gradlew :app:assembleDebug", "Exited with code 1", "failed"], ["s", "build.gradle.kts", "", "completed", { add: 2 }], ["t"]]
      : [["f", 3, "failed"], ["s", "TimelineBlocks.swift", "", "completed", { add: 18, del: 4 }], ["s", "Ran swift test", "12 passed", "completed"], ["s", "SessionChatTimeline.swift", "", "completed", { add: 6 }], ["t"]],
    unfolded: android
      ? [["s", "File0.kt", "", "completed"], ["s", "File1.kt", "", "completed"], ["s", "Ran npm run lint", "Exited with code 2", "failed"], ["s", "File3.kt", "", "completed"], ["s", "File4.kt", "", "completed"], ["s", "File5.kt", "", "completed"], ["s", "OpenCodeStepRail.kt", "", "completed", { add: 18, del: 4 }], ["s", "Ran ./gradlew :app:assembleDebug", "Exited with code 1", "failed"], ["s", "build.gradle.kts", "", "completed", { add: 2 }], ["t"]]
      : [["s", "README.md", "", "completed"], ["s", "Ran swift build", "Exited with code 1", "failed"], ["s", "Thought · 2.1s", "", "completed"], ["s", "TimelineBlocks.swift", "", "completed", { add: 18, del: 4 }], ["s", "Ran swift test", "12 passed", "completed"], ["s", "SessionChatTimeline.swift", "", "completed", { add: 6 }], ["t"]],
    finished: android
      ? [["s", "README.md", "", "completed"], ["s", "Ran npm test", "12 passed", "completed"], ["c", "review", "Standards review of the diff", "completed", { ended: 84 }], ["s", "Thought · 1.4s", "", "completed"]]
      : [["s", "Thought · 4.0s", "", "completed"], ["s", "OpenCodeStepRail.swift", "", "completed", { add: 120 }], ["c", "review", "Standards review of #779", "completed"], ["s", "Ran xcodebuild test", "", "interrupted"]],
    declined: [["s", "Ran npm test", "Declined", "interrupted", { note: "Your note: Run the tests with --watch=false instead" }], ["s", "Thought · 2.1s", "", "completed"]],
    pending: [["s", "Package.swift", "", "completed"], ["s", "Running npm test", "", "pending", { secs: 1 }]],
    failedChild: [["s", "Package.swift", "", "completed"], ["c", "explore", "Rate limited", "failed", { ended: 18 }]],
  });
  // The gallery's scripted turn: steps arrive, branch, rejoin and fold. [id, title, detail, start, end], in 1 s ticks.
  const TURN_TICKS = 19, TURN_END = 16, TURN_STILL = 7;
  const turnScript = (android) => [
    ["s0", "Thought · 1.2s", "", 0, 1], ["s1", android ? "SessionChatScreen.kt" : "SessionChatView.swift", "", 1, 3], ["s2", "Searching stepRail", "14 matches", 3, 5],
    ["s3", android ? "Editing OpenCodeStepRail.kt" : "Editing OpenCodeStepRail.swift", "", 5, 8], ["s4", android ? "Running ./gradlew assembleDebug" : "Running swift build", "", 6, 10],
    ["s5", android ? "build.gradle.kts" : "Package.swift", "", 10, 11], ["s6", android ? "Running ./gradlew testDebugUnitTest" : "Running swift test", "12 passed", 12, 15], ["s7", "Thought · 0.8s", "", 15, 16],
  ];
  const turnRows = (tick, android) => {
    const t = tick % TURN_TICKS;
    const present = turnScript(android).filter((s) => s[3] <= t);
    const running = present.map((s) => t < s[4]);
    const settled = present.filter((_, i) => !running[i]);
    const folded = settled.length > 4 ? settled.slice(0, -3) : [];
    const rows = present.flatMap((s, i) => (folded.includes(s) ? [] : [["s", s[1], running[i] ? "" : s[2], running[i] ? "running" : "completed", { id: s[0], tick: running[i] ? t - s[3] : null, branch: running[i] && !!running[i - 1] }]]));
    return [...(folded.length ? [["f", folded.length, "completed"]] : []), ...rows, ...(t <= TURN_END && !running.includes(true) ? [["t"]] : [])];
  };
  const railDot = (st, android, live) => {
    if (st === "pending") return `<svg class="ct-rail-pend" viewBox="0 0 8 8" aria-hidden="true"><circle cx="4" cy="4" r="3.5" stroke-dasharray="2 1.5"></circle></svg>`;
    const color = { running: "warning", completed: "success", failed: "error", interrupted: android ? "text-weak" : "text-weaker", weakest: "text-weaker" }[st];
    // iOS pulses every running dot; Android only pulses on a live rail.
    return `<span class="ct-rail-dot ${st === "running" && (!android || live) ? "ct-pulse" : ""}" style="background:var(--${color})"></span>`;
  };
  const railStep = (r, android) => {
    const [, title, detail, st, x = {}] = r;
    const inFlight = st === "running" || st === "pending";
    const elapsed = inFlight && x.secs != null ? clock(x.secs, "ct-rail-time") : inFlight && x.tick != null ? `<span class="ct-rail-time">${fmt(x.tick)}</span>` : "";
    const diffHtml = x.add || x.del ? (android ? `<span class="ct-rail-diff">${x.add ? `<span class="add">+${x.add}</span>` : ""}${x.del ? `<span class="del">−${x.del}</span>` : ""}</span>` : `<span class="ct-rail-diff">${x.add ? `<span class="add">+${x.add}</span>` : ""}${x.add && x.del ? " " : ""}${x.del ? `<span class="del">−${x.del}</span>` : ""}</span>`) : "";
    const word = st === "failed" ? `<span class="ct-rail-word" style="color:var(--error)">failed</span>` : st === "interrupted" ? `<span class="ct-rail-word" style="color:var(--${android ? "text-weak" : "text-weaker"})">stopped</span>` : "";
    // Android shows one trailing item (elapsed, else status, else diff). iOS stacks them.
    const trailing = android ? (elapsed || word || diffHtml) : diffHtml + word + elapsed;
    const note = !android && x.note ? `<span class="ct-rail-note t-caption">${esc(x.note)}</span>` : "";
    return `<span class="ct-rail-stack"><span class="ct-rail-main"><span class="ct-rail-lead"><span class="ct-rail-title t-secondary" style="color:var(--${inFlight ? "text-strong" : "text-weak"})">${esc(title)}</span>${detail ? `<span class="ct-rail-detail t-caption">${esc(detail)}</span>` : ""}</span>${trailing}</span>${note}</span>`;
  };
  const railChild = (r, android) => {
    const [, agent, line, st, x = {}] = r;
    const name = android ? agent[0].toUpperCase() + agent.slice(1) : agent;
    const time = st === "running" && x.secs != null ? clock(x.secs, "ct-rail-time") : x.ended != null ? `<span class="ct-rail-time">${fmt(x.ended)}</span>` : "";
    const nameColor = android && st === "failed" ? "error" : "info";
    const lineColor = !android && st === "failed" ? "error" : "text-weak";
    return `<span class="ct-rail-child"><span class="ct-rail-chead"><span class="t-secondary ct-rail-agent" style="color:var(--${nameColor})">${esc(name)}</span>${time}${chev(14, android ? "icon-base" : "icon-strong-base")}</span>${line ? `<span class="t-caption ct-ell" style="color:var(--${lineColor})">${esc(line)}</span>` : ""}</span>`;
  };
  const foldLabel = (n) => `<span class="ct-rail-n">${n}</span> earlier steps`;
  const railRow = (r, i, rows, android, live) => {
    const edge = `${i === 0 ? "first" : ""} ${i === rows.length - 1 ? "last" : ""}`;
    const type = r[0];
    if (type === "f") return `<button class="ct-rail-row ct-rail-tap ${edge}" data-ct-row="fold" data-ct-unfold="1" aria-label="${r[1]} earlier steps, expands"><span class="ct-rail-line"></span>${railDot(r[2] === "failed" ? "failed" : "weakest", android)}<span class="ct-rail-c"><span class="ct-rail-fold t-secondary"><span>${foldLabel(r[1])}</span>${I("chevron_right", 14)}</span></span></button>`;
    if (type === "t") return `<div class="ct-rail-row ${edge}" data-ct-row="think"><span class="ct-rail-line"></span>${railDot("running", android, true)}<span class="ct-rail-c"><span class="ct-rail-think t-secondary">Thinking…</span></span></div>`;
    const st = r[3], x = r[4] ?? {};
    const inner = type === "c" ? railChild(r, android) : railStep(r, android);
    return `<button class="ct-rail-row ct-rail-tap ${edge} ${x.branch ? "branch" : ""}" data-ct-row="${x.id ?? i}"><span class="ct-rail-line"></span><span class="ct-rail-conn"></span>${railDot(st, android, live)}<span class="ct-rail-c">${inner}</span></button>`;
  };
  const railHtml = (key, ctx, live) => {
    const android = isA(ctx);
    const turn = key === "liveTurn";
    const rows = turn ? turnRows(TURN_STILL, android) : railData(android)[key];
    return `<div class="ct-rail ${turn ? "ct-rail-turn" : ""}" data-ct-rail="${key}" data-ct-live="${live ? 1 : 0}" ${turn ? 'data-ct-turn-rail="1"' : ""}>${rows.map((r, i) => railRow(r, i, rows, android, live)).join("")}</div>`;
  };
  // Rows keep their element between ticks, so lines, dots and the branch connector move on CSS transitions.
  const railStepTo = (rail, tick, android) => {
    const rows = turnRows(tick, android), kept = new Map();
    rail.querySelectorAll(":scope > [data-ct-row]:not(.ct-rail-out)").forEach((n) => kept.set(n.dataset.ctRow, n));
    const move = { duration: reduced() ? 0 : 260, easing: android ? "cubic-bezier(.4, 0, .2, 1)" : "ease-in-out" };
    const slide = android ? 0 : 8;
    let after = null;
    rows.forEach((r, i) => {
      const box = document.createElement("template");
      box.innerHTML = railRow(r, i, rows, android, true);
      const next = box.content.firstElementChild, key = next.dataset.ctRow, now = kept.get(key);
      if (now) {
        kept.delete(key);
        now.className = next.className;
        const a = now.querySelector(":scope > .ct-rail-dot"), b = next.querySelector(":scope > .ct-rail-dot");
        a.className = b.className; a.style.background = b.style.background;
        const from = now.querySelector(".ct-rail-n"), to = next.querySelector(".ct-rail-n");
        if (from && to) {
          if (from.textContent !== to.textContent) { from.textContent = to.textContent; from.animate([{ opacity: 0, transform: "translateY(8px)" }, { opacity: 1, transform: "none" }], move); }
        } else now.querySelector(":scope > .ct-rail-c").replaceWith(next.querySelector(":scope > .ct-rail-c"));
        after = now;
        return;
      }
      if (after) after.after(next); else rail.prepend(next);
      after = next;
      next.animate([{ height: 0, minHeight: 0, paddingBlock: 0, opacity: 0, transform: `translateY(${slide}px)` }, { height: `${next.offsetHeight}px`, minHeight: 0, opacity: 1, transform: "none" }], move);
    });
    kept.forEach((n) => {
      n.classList.add("ct-rail-out");
      n.animate([{ height: `${n.offsetHeight}px`, minHeight: 0, opacity: 1, transform: "none" }, { height: 0, minHeight: 0, paddingBlock: 0, opacity: 0, transform: `translateY(${-slide}px)` }], { ...move, fill: "forwards" }).onfinish = () => n.remove();
    });
  };
  const runTurnRail = (rail, android) => {
    let tick = TURN_STILL;
    const step = () => {
      if (!rail.isConnected) return;
      railStepTo(rail, ++tick, android);
      setTimeout(step, 1000);
    };
    setTimeout(step, 1000);
  };

  // Reasoning Row, Working Indicator
  const bodyRole = (ctx) => (isA(ctx) ? "t-secondary" : "t-body");
  const toneVar = (ctx) => (isA(ctx) ? "text-base" : "text-weak");
  const reasoningRow = (p, ctx) => {
    const label = p.state === "working" ? "Thinking" : p.state === "expanded" && has(p.duration) ? `Thought · ${p.duration}` : "Thought";
    const mark = p.state === "working" ? `<span class="ct-wi-dot ct-pulse" style="background:var(--${toneVar(ctx)})"></span>` : p.state === "idle" ? `<span class="ct-wi-check" style="color:var(--${toneVar(ctx)})">${I("check", 12)}</span>` : "";
    const cls = `ct-rs ${p.state === "collapsed" ? "ct-collapsed" : ""}`;
    const body = `${mark}<span class="${bodyRole(ctx)}" style="color:var(--${toneVar(ctx)})">${esc(label)}</span>`;
    return on(p.tappable) && p.state !== "collapsed" ? `<button class="${cls} ct-btn press" aria-label="${esc(label)}">${body}</button>` : `<div class="${cls}" aria-hidden="${p.state === "collapsed"}">${body}</div>`;
  };

  // The app's turn indicator since #1098: every timeline style shares one floating turn pill.
  // Its mark is "Binary": two swells orbit 21 dots, which fade into a check when the turn is done.
  const STILL_SEC = 0.71;
  const binary = (done) => `<svg class="ct-bin ${done ? "is-done" : ""}" viewBox="0 0 16 16" aria-hidden="true"><g>${DOTS.map((d) => `<circle cx="${8 + 3 * d[0]}" cy="${8 + 3 * d[1]}" r="${dotRadius(d, STILL_SEC).toFixed(3)}"></circle>`).join("")}</g><polyline points="2.4,8.3 6.25,11.8 13.6,3.8"></polyline></svg>`;
  const pillMark = (phase, ctx) => ({
    working: binary(false),
    done: binary(true),
    arrow: `<span style="color:var(--warning)">${I("arrow_upward", 16)}</span>`,
    dot: '<span class="ct-tp-dot ct-pulse"></span>',
    failed: "",
  }[phase]);
  const pillTone = { working: "text-base", done: "text-strong", arrow: "warning", dot: "warning", failed: "error" };
  const turnPill = (phase, label, compact, ctx) => {
    const mark = pillMark(phase, ctx);
    const ring = phase === "arrow" || phase === "dot" ? "ct-tp-ring" : "";
    return `<span class="ct-tp float ${ring} ${compact ? "compact" : ""}" role="status" aria-label="${esc(label)}">${mark ? `<span class="ct-tp-m">${mark}</span>` : ""}<span class="ct-tp-l" style="color:var(--${pillTone[phase]})">${esc(label)}</span></span>`;
  };
  const turnStates = {
    working: ["working", "Working"], compactWorking: ["working", "Working", true], compacting: ["working", "Compacting…"], attentionArrow: ["arrow", "Review permission"],
    attentionDot: ["dot", "Waiting for you"], failed: ["failed", "Request failed"], done: ["done", "Done"], compactDone: ["done", "Done", true],
  };
  const workingIndicator = (p, ctx) => {
    if (p.turn === "lifecycle") return `<span class="ct-tp-live" data-ct-turn="1">${turnPill("working", "Working", false, ctx)}</span>`;
    if (p.turn && p.turn !== "none") { const [ph, lb, c] = turnStates[p.turn]; return turnPill(ph, lb, c, ctx); }
    if (p.state === "lifecycle") return `<div class="ct-wi ct-wi-demo" data-ct-wi="1">${wiBody("Working", false, ctx)}</div>`;
    const idle = p.state === "idle";
    const cls = `ct-wi ${p.state === "collapsed" ? "ct-collapsed" : ""} ${on(p.fading) ? "fading" : ""} ${idle ? "idle" : ""}`;
    return `<div class="${cls}" aria-hidden="${p.state === "collapsed"}">${wiBody(p.label, idle, ctx)}</div>`;
  };
  const wiBody = (label, idle, ctx) => `<span class="ct-wi-mark"><span class="ct-wi-dot ct-pulse" style="background:var(--${toneVar(ctx)})"></span><span class="ct-wi-check" style="color:var(--${toneVar(ctx)})">${I("check", 12)}</span></span><span class="ct-wi-label ${bodyRole(ctx)}" style="color:var(--${toneVar(ctx)})">${esc(label)}</span>`;

  // Motion
  const reduced = () => matchMedia("(prefers-reduced-motion: reduce)").matches;
  let rafOn = false, lastFrame = 0;
  const frame = (now) => {
    const marks = document.querySelectorAll(".ct-bin:not(.is-done)");
    if (!marks.length || reduced()) { rafOn = false; return; }
    if (now - lastFrame > 32) {
      lastFrame = now;
      const radii = DOTS.map((d) => dotRadius(d, now / 1000));
      marks.forEach((m) => m.querySelectorAll("circle").forEach((c, i) => c.setAttribute("r", radii[i])));
    }
    requestAnimationFrame(frame);
  };
  const startDots = () => { if (!rafOn) { rafOn = true; requestAnimationFrame(frame); } };

  const runTurn = (host, ctx) => {
    const wait = (ms, fn) => setTimeout(() => host.isConnected && fn(), ms);
    const loop = () => {
      host.innerHTML = turnPill("working", "Working", false, ctx);
      host.style.opacity = 1; host.style.transform = "";
      startDots();
      wait(2600, () => {
        const pill = host.querySelector(".ct-tp"), lb = pill.querySelector(".ct-tp-l");
        const w = lb.offsetWidth;
        lb.style.width = w + "px";
        lb.innerHTML = '<span class="ct-roll out">Working</span><span class="ct-roll in">Done</span>';
        lb.style.color = "var(--text-strong)";
        const probe = document.createElement("span");
        probe.className = "ct-tp-l"; probe.style.cssText = "position:absolute;visibility:hidden;width:auto"; probe.textContent = "Done"; pill.append(probe);
        const target = probe.offsetWidth; probe.remove();
        requestAnimationFrame(() => { lb.classList.add("rolling"); lb.style.width = target + "px"; });
        pill.querySelector(".ct-bin").classList.add("is-done");
        wait(3000, () => { host.style.opacity = 0; host.style.transform = "scale(.96)"; wait(240, () => wait(500, loop)); });
      });
    };
    loop();
  };
  const runWorking = (node, ctx) => {
    const wait = (ms, fn) => setTimeout(() => node.isConnected && fn(), ms);
    const loop = () => {
      node.classList.remove("idle", "ct-collapsed");
      node.querySelector(".ct-wi-label").textContent = "Working";
      wait(2400, () => {
        node.classList.add("idle");
        node.querySelector(".ct-wi-label").textContent = "Idle";
        wait(1600, () => { node.classList.add("ct-collapsed"); wait(900, loop); });
      });
    };
    loop();
  };

  // One clock for every running shimmer, as on native.
  const syncClock = (stage) => stage.querySelectorAll(".ct-ac-work").forEach((n) => n.getAnimations().forEach((a) => { a.startTime = 0; }));

  let tickerOn = false;
  const startTicker = () => {
    if (tickerOn) return;
    tickerOn = true;
    setInterval(() => document.querySelectorAll("[data-ct-el]").forEach((n) => {
      n.dataset.ctT0 ??= Date.now();
      n.textContent = fmt(Number(n.dataset.ctEl) + Math.floor((Date.now() - Number(n.dataset.ctT0)) / 1000));
    }), 1000);
  };

  const mountTools = (stage, ctx) => {
    startTicker();
    startDots();
    stage.querySelectorAll("[data-ct-el]").forEach((n) => { n.dataset.ctT0 ??= Date.now(); });
    stage.querySelectorAll("[data-ct-unfold]:not([data-ct-bound])").forEach((b) => {
      b.dataset.ctBound = "1";
      b.addEventListener("click", () => {
        const rail = b.closest(".ct-rail");
        if (rail) rail.outerHTML = railHtml("unfolded", ctx, rail.dataset.ctLive === "1");
      });
    });
    stage.querySelectorAll("[data-ct-note]:not([data-ct-bound])").forEach((b) => {
      b.dataset.ctBound = "1";
      b.addEventListener("click", () => {
        const host = b.closest(".ct-ac")?.parentElement;
        if (!host) return;
        let note = host.querySelector(":scope > .ct-ac-note");
        if (!note) { note = document.createElement("div"); note.className = "ct-ac-note t-caption"; host.append(note); }
        note.textContent = b.dataset.ctNote;
      });
    });
    stage.querySelectorAll("[data-ct-cycle]:not([data-ct-cycle-bound])").forEach((foot) => {
      foot.dataset.ctCycleBound = "1";
      const samples = activitySamples(isA(ctx));
      const seq = [samples.oneTool, samples.justFinished, { idle: "Thinking…" }];
      let i = 0;
      const tick = () => {
        if (!foot.isConnected) return;
        const body = foot.querySelector(".ct-ac-fbody");
        body.style.opacity = 0;
        setTimeout(() => {
          if (!foot.isConnected) return;
          i = (i + 1) % seq.length;
          body.innerHTML = acFooterBody(seq[i], ctx);
          body.querySelectorAll("[data-ct-el]").forEach((n) => { n.dataset.ctT0 = Date.now(); });
          body.style.opacity = 1;
          setTimeout(tick, 2200);
        }, 200);
      };
      setTimeout(tick, 2200);
    });
    stage.querySelectorAll("[data-ct-turn]:not([data-ct-bound])").forEach((h) => { h.dataset.ctBound = "1"; runTurn(h, ctx); });
    stage.querySelectorAll("[data-ct-turn-rail]:not([data-ct-bound])").forEach((r) => { r.dataset.ctBound = "1"; runTurnRail(r, isA(ctx)); });
    stage.querySelectorAll("[data-ct-wi]:not([data-ct-bound])").forEach((h) => { h.dataset.ctBound = "1"; runWorking(h, ctx); });
    requestAnimationFrame(() => syncClock(stage));
  };

  Kit.define([
    {
      id: "tool-call-card", doc: "tool-call-card", align: "stretch", pad: true,
      params: [sel("status", ["completed", "pending", "running", "error", "interrupted"]), text("title", "Called edit"), text("subtitle", "OpenCodeListItem.swift"), text("additions", "12"), text("deletions", "3"), text("errorText", "", "error text"), text("note", "", "decline note"), bool("tappable", false), imageParam],
      states: [
        ["Pending", { status: "pending", title: "Called bash", subtitle: "npm test", additions: "", deletions: "" }],
        ["Running", { status: "running", title: "Called task", subtitle: "Explore codebase", additions: "", deletions: "" }],
        ["Completed", {}],
        ["Tappable", { tappable: true }],
        ["Title only", { title: "Called skill", subtitle: "", additions: "", deletions: "" }],
        ["Error", { status: "error", title: "Called webfetch", subtitle: "", additions: "", deletions: "", errorText: "Request failed with status 403" }],
        ["Interrupted", { status: "interrupted", title: "Called shell", subtitle: "./deploy.sh", additions: "", deletions: "", errorText: "Stopped" }],
        ["Declined with note", { status: "interrupted", title: "Called shell", subtitle: "npm test", additions: "", deletions: "", errorText: "Declined", note: "Your note: Run the tests with --watch=false instead" }],
        ["With tool images", { title: "Called screenshot", subtitle: "Home screen", additions: "", deletions: "", images: "2" }],
      ],
      sheet: [
        { title: "Status", kind: "stack", inset: true, items: [
          ["Pending", { status: "pending", title: "Called bash", subtitle: "npm test", additions: "", deletions: "" }],
          ["Running", { status: "running", title: "Called task", subtitle: "Explore codebase", additions: "", deletions: "" }],
          ["Completed, tappable", { tappable: true }],
          ["Error", { status: "error", title: "Called webfetch", subtitle: "", additions: "", deletions: "", errorText: "Request failed with status 403" }],
          ["Interrupted", { status: "interrupted", title: "Called shell", subtitle: "./deploy.sh", additions: "", deletions: "", errorText: "Stopped" }],
        ] },
        { title: "Content", kind: "stack", inset: true, items: [
          ["Title only", { title: "Called skill", subtitle: "", additions: "", deletions: "" }],
          ["Diff counts only", { subtitle: "" }],
          ["Declined with a note", { status: "interrupted", title: "Called shell", subtitle: "npm test", additions: "", deletions: "", errorText: "Declined", note: "Your note: Run the tests with --watch=false instead" }],
        ] },
        { title: "Tool images under the card", kind: "stack", inset: true, items: [["Two images", { title: "Called screenshot", subtitle: "Home screen", additions: "", deletions: "", images: "2" }]] },
      ],
      tokens: [["toolCallCard.cornerRadius", 8], ["toolCallCard.paddingHorizontal", 12], ["toolCallCard.paddingVertical", 10], ["toolCallCard.statusDotSize", 6], ["toolCallCard.statusDotSpacing", 10], ["toolCallCard.statusDotTopPadding", 6], ["toolCallCard.contentSpacing", 4], ["toolCallCard.metaRowSpacing", 8], ["fill", "surface-raised-base"]],
      source: { ios: "Components/Chat/OpenCodeToolCallCard.swift", android: "ui/components/chat/OpenCodeToolCallCard.kt" },
      render: toolCard, mount: mountTools,
    },
    {
      id: "activity-card", align: "stretch", pad: true,
      params: [sel("sample", ["oneTool", "twoAgents", "justFinished", "waiting", "settled", "settledAgents", "settledFailure", "settledStopped"]), bool("cycle", false, "cycle footer tool"), imageParam],
      states: [["One running tool", { sample: "oneTool" }], ["Footer crossfade", { sample: "oneTool", cycle: true }], ["Two agents, +1", { sample: "twoAgents" }], ["Last tool just finished", { sample: "justFinished" }], ["Waiting for agents", { sample: "waiting" }], ["Settled", { sample: "settled" }], ["Settled with agents", { sample: "settledAgents" }], ["Settled, failed", { sample: "settledFailure" }], ["Settled, stopped", { sample: "settledStopped" }], ["With tool images", { sample: "settled", images: "4" }]],
      sheet: [
        { title: "Live", kind: "stack", inset: true, items: [["One running tool, footer crossfade", { sample: "oneTool", cycle: true }], ["Two agents, +1", { sample: "twoAgents" }], ["Last tool just finished", { sample: "justFinished" }], ["Waiting for agents", { sample: "waiting" }]] },
        { title: "Settled", kind: "stack", inset: true, items: [["Completed", { sample: "settled" }], ["With agents", { sample: "settledAgents" }], ["Failed", { sample: "settledFailure" }], ["Stopped", { sample: "settledStopped" }]] },
        { title: "Tool images under the run", kind: "stack", inset: true, items: [["Four images", { sample: "settled", images: "4" }], ["More than four", { sample: "justFinished", images: "6" }]] },
      ],
      tokens: [["activityCard.cornerRadius", 8], ["activityCard.paddingHorizontal", 12], ["activityCard.paddingVertical", 10], ["activityCard.summaryBottomPadding", 8], ["activityCard.tapRowMinHeight", "44 iOS, 48 Android"], ["activityCard.iconSize", 16], ["activityCard.footerPadding", "12 top, 13 bottom"], ["activityCard.agentTile", "20, radius 6"], ["activityCard.footerCrossfade", "200ms"], ["activityCard.shimmerCycle", "1600ms iOS, 1300ms Android"], ["border", "icon-weak-base"]],
      spec: "## Intent\nOne card per run of an agent's steps.\n\n## Public API\n- `state`: live (with start time) or settled (worst status and step count).\n- `summary`, `agents`, `current`, `idleText`, `onAgentTap`, `onOpen`.\n\n## Behavior\nLive shows a shimmering Working header with elapsed time, a summary, one row per running child session, and a footer band with the latest tool. A new tool crossfades over 200 ms, while +N and elapsed change in place. Settled shows one line with the worst-status dot, then any child sessions. Nothing expands inline.",
      source: { ios: "Components/Chat/OpenCodeActivityCard.swift", android: "ui/components/chat/OpenCodeActivityCard.kt" },
      render: activityCard, mount: mountTools,
    },
    {
      id: "activity-line", align: "stretch", pad: true,
      params: [sel("sample", ["running", "finished", "long", "thought"]), sel("failed", ["0", "1", "3"], "0", "failed steps"), bool("agent", false, "running agent"), bool("messages", false, "between messages"), imageParam],
      states: [["Running", { sample: "running" }], ["Running with agent", { sample: "running", agent: true }], ["Finished", { sample: "finished" }], ["Finished, failed", { sample: "finished", failed: "1" }], ["Long, failed", { sample: "long", failed: "1" }], ["Thought", { sample: "thought" }], ["Between messages", { sample: "finished", messages: true }], ["With tool images", { sample: "finished", images: "2" }]],
      sheet: [
        { title: "Running", kind: "stack", inset: true, items: [["One step", { sample: "running" }], ["With a running agent", { sample: "running", agent: true }]] },
        { title: "Finished", kind: "stack", inset: true, items: [["Summary", { sample: "finished" }], ["Failed step", { sample: "finished", failed: "1" }], ["Long, failed", { sample: "long", failed: "1" }], ["Thought", { sample: "thought" }]] },
        { title: "In a turn", kind: "stack", inset: true, items: [["Between messages", { sample: "finished", messages: true }], ["Tool images under the run", { sample: "finished", images: "2" }]] },
      ],
      tokens: [["activityLine.spacing", 6], ["activityLine.tapHeight", "44 iOS, 48 Android"], ["activityLine.verticalBleed", 8], ["activityLine.pressedOpacity", 0.5], ["activityLine.pressFadeOut", "150ms"], ["text", "body secondary, text-base"], ["chevron", "text-weak"]],
      spec: "## Intent\nOne run of an agent's steps as a single muted line, for the Minimal timeline.\n\n## Public API\n- `text`: the running step or the run's summary.\n- `state`: running (with start time) or finished (failed step count).\n- `destination`: the activity sheet or a child session, for the accessibility text.\n- `onTap`.\n\n## Behavior\nRunning shimmers and shows elapsed time; with reduced motion the text is still. Finished shows still text and a muted failed count. Long text truncates; the elapsed time, failed count and chevron never do. The tap target is a full row that overlaps the gap to the neighbouring messages. A press dims the text and draws no shape. `OpenCodeActivityLineStack` holds the lines of one run. Nothing expands inline.",
      source: { ios: "Components/Chat/OpenCodeActivityLine.swift", android: "ui/components/chat/OpenCodeActivityLine.kt" },
      render: activityLine, mount: mountTools,
    },
    {
      id: "child-session-row", doc: "child-session-row", align: "stretch", pad: true,
      params: [text("title", "explore"), text("caption", "background"), text("subtitle", "Standards review of OPE-144"), text("elapsed", "1:04"), sel("status", ["none", "running", "waiting for input", "done", "failed", "stopped"]), bool("showCaption", false, "caption"), bool("showSubtitle", true, "subtitle"), bool("showElapsed", true, "elapsed"), bool("tappable", true)],
      states: [["Default", {}], ["Background", { showCaption: true, subtitle: "Find auth bugs", elapsed: "0:12" }], ["Running", { status: "running" }], ["Waiting for input", { status: "waiting for input" }], ["Done", { status: "done" }], ["Failed", { status: "failed" }], ["Stopped", { status: "stopped" }], ["Display only", { title: "Task", subtitle: "Investigate flaky tests", showElapsed: false, tappable: false }]],
      sheet: [
        { title: "Status", kind: "stack", inset: true, items: [["None", {}], ["Running", { status: "running" }], ["Waiting for input", { status: "waiting for input" }], ["Done", { status: "done" }], ["Failed", { status: "failed" }], ["Stopped", { status: "stopped" }]] },
        { title: "Content", kind: "stack", inset: true, items: [["Background caption", { showCaption: true, subtitle: "Find auth bugs", elapsed: "0:12" }], ["Title only", { showSubtitle: false, showElapsed: false }], ["Display only", { title: "Task", subtitle: "Investigate flaky tests", showElapsed: false, tappable: false }]] },
      ],
      tokens: [["childSessionRow.cornerRadius", 8], ["childSessionRow.paddingHorizontal", 12], ["childSessionRow.paddingVertical", 10], ["childSessionRow.avatarSize", 32], ["childSessionRow.avatarGlyphSize", 14], ["childSessionRow.contentSpacing", 12], ["childSessionRow.titleRowSpacing", 8], ["childSessionRow.textStackSpacing", 2], ["childSessionRow.trailingSpacing", "6 iOS, 12 Android"], ["childSessionRow.chevronSize", 16]],
      source: { ios: "Components/Chat/OpenCodeChildSessionRow.swift", android: "ui/components/chat/OpenCodeChildSessionRow.kt" },
      render: childRow, mount: mountTools,
    },
    {
      id: "reasoning-row", align: "stretch", pad: true,
      params: [sel("state", ["working", "expanded", "idle", "collapsed"]), text("duration", "1.2s"), bool("tappable", false)],
      states: [["Working", { state: "working" }], ["Expanded with duration", { state: "expanded", tappable: true }], ["Expanded", { state: "expanded", duration: "", tappable: true }], ["Idle", { state: "idle" }], ["Collapsed", { state: "collapsed" }]],
      sheet: [{ title: "State", kind: "stack", inset: true, items: [["Working", { state: "working" }], ["Expanded with duration", { state: "expanded", tappable: true }], ["Expanded", { state: "expanded", duration: "", tappable: true }], ["Idle", { state: "idle" }], ["Collapsed (zero height)", { state: "collapsed" }]] }],
      tokens: [["reasoningRow.leadingPadding", 4], ["reasoningRow.topPadding", 12], ["reasoningRow.bottomPadding", 8], ["reasoningRow.spacing", 8], ["reasoningRow.dot", 6], ["reasoningRow.checkIcon", 12], ["reasoningRow.pulse", "900ms, 1 to 0.35"], ["type", "body iOS, bodySecondary Android"]],
      spec: "## Intent\nShows a model thought in the timeline.\n\n## Public API\n- `state`: working, idle, expanded, collapsed.\n- `durationLabel`: shown when expanded.\n- `action` / `onClick`: opens the full thought.\n\n## Behavior\nWorking pulses a 6pt dot and says Thinking. Idle shows a check and says Thought. Expanded says Thought or Thought · 1.2s. Collapsed has zero height and is hidden from accessibility.",
      source: { ios: "Components/Chat/OpenCodeReasoningRow.swift", android: "ui/components/chat/OpenCodeReasoningRow.kt" },
      render: reasoningRow, mount: mountTools,
    },
    {
      id: "shell-row", align: "stretch", pad: true,
      params: [sel("command", ["short", "long", "multiline"]), bool("showDescription", true, "description"), bool("showElapsed", true, "elapsed"), bool("tappable", true)],
      states: [["Running", {}], ["Long command", { command: "long", showDescription: false }], ["Multi-line command", { command: "multiline" }], ["No description", { showDescription: false }], ["No elapsed", { showElapsed: false }], ["Display only", { tappable: false, showElapsed: false, showDescription: false }]],
      sheet: [{ title: "Content", kind: "stack", inset: true, items: [["Running", {}], ["Long command", { command: "long", showDescription: false }], ["Multi-line command", { command: "multiline" }], ["No elapsed", { showElapsed: false }], ["Display only", { tappable: false, showElapsed: false, showDescription: false }]] }],
      tokens: [["shellRow.cornerRadius", 8], ["shellRow.paddingHorizontal", 12], ["shellRow.paddingVertical", 10], ["shellRow.avatarSize", 32], ["shellRow.glyphSize", 16], ["shellRow.contentSpacing", 12], ["shellRow.textStackSpacing", 2], ["shellRow.trailingSpacing", "6 iOS, 12 Android"], ["shellRow.chevronSize", 16]],
      spec: "## Intent\nA running shell command in a list, next to Child Session Row.\n\n## Public API\n- `command` (required), `description`, `elapsed`, `action` / `onClick`.\n\n## Behavior\nA terminal glyph sits in a 32pt raised circle. The command is one monospaced line that truncates at the tail. The timer never truncates. Tappable rows show a chevron.",
      source: { ios: "Components/Chat/OpenCodeShellRow.swift", android: "ui/components/chat/OpenCodeShellRow.kt" },
      render: shellRow, mount: mountTools,
    },
    {
      id: "step-rail", align: "stretch", pad: true,
      params: [sel("sample", ["liveTurn", "oneRunning", "parallel", "folded", "finished", "declined", "pending", "failedChild"]), bool("live", true), imageParam],
      states: [["Live turn", { sample: "liveTurn" }], ["One running", { sample: "oneRunning" }], ["Parallel + child", { sample: "parallel" }], ["Folded, failed", { sample: "folded" }], ["Finished", { sample: "finished", live: false }], ["Declined with note", { sample: "declined", live: false }], ["Pending", { sample: "pending" }], ["Failed child", { sample: "failedChild", live: false }], ["With tool images", { sample: "finished", live: false, images: "2" }]],
      sheet: [
        { title: "Live", kind: "stack", inset: true, items: [["Live turn: steps arrive, branch, rejoin and fold", { sample: "liveTurn" }], ["One running", { sample: "oneRunning" }], ["Parallel + child", { sample: "parallel" }], ["Pending", { sample: "pending" }], ["Folded, failed, thinking (tap the fold)", { sample: "folded" }]] },
        { title: "Settled", kind: "stack", inset: true, items: [["Finished", { sample: "finished", live: false }], ["Declined with a note", { sample: "declined", live: false }], ["Failed child", { sample: "failedChild", live: false }]] },
        { title: "Tool images under the run", kind: "stack", inset: true, items: [["Two images", { sample: "finished", live: false, images: "2" }]] },
      ],
      tokens: [["stepRail.leadingInset", "6 iOS, 4 Android"], ["stepRail.gutterWidth", 16], ["stepRail.branchIndent", 14], ["stepRail.lineX", 4], ["stepRail.lineWidth", 1.5], ["stepRail.dotSize", 8], ["stepRail.rowMinHeight", 36], ["stepRail.rowVerticalPadding", 4], ["stepRail.pressBleed", 8], ["stepRail.pulse", "900ms, 1 to 0.35"], ["stepRail.change", "260ms"], ["stepRail.rowTravel", "8 iOS, row height Android"], ["stepRail.childRadius", "10 iOS, 8 Android"]],
      spec: "## Intent\nAn agent's work as one short line per step on a vertical rail.\n\n## Public API\n- `steps`: step, child session, fold, thinking.\n- `isLive`, `thinking`, `onStepTap`, `onFoldTap`, `onChildSessionTap`.\n\n## Behavior\nRunning dots pulse and tick m:ss. A running step after another running step branches off the rail. A new step fades in at the bottom, folded steps fade out, and lines, dots and the branch connector follow, all over 260 ms. The fold row expands earlier steps.",
      source: { ios: "Components/Chat/OpenCodeStepRail.swift", android: "ui/components/chat/OpenCodeStepRail.kt" },
      render: (p, ctx) => withImages(railHtml(p.sample, ctx, on(p.live)), p, ctx), mount: mountTools,
    },
    {
      id: "task-row", align: "stretch", pad: true,
      params: [sel("state", ["running", "waiting", "done", "failed", "stopped"]), bool("showTag", true, "tag"), bool("showDetail", true, "detail"), bool("tappable", true)],
      states: [["Running", { state: "running" }], ["Waiting for input", { state: "waiting" }], ["Done", { state: "done" }], ["Failed", { state: "failed" }], ["Stopped", { state: "stopped" }], ["No detail", { state: "running", showDetail: false }], ["Display only", { state: "done", tappable: false }]],
      sheet: [
        { title: "State", kind: "stack", inset: true, items: [["Running", { state: "running" }], ["Waiting for input", { state: "waiting" }], ["Done", { state: "done" }], ["Failed", { state: "failed" }], ["Stopped", { state: "stopped" }]] },
        { title: "Content", kind: "stack", inset: true, items: [["No tag", { state: "done", showTag: false }], ["No detail", { state: "running", showDetail: false }], ["Display only", { state: "done", tappable: false }]] },
      ],
      tokens: [["taskRow.cornerRadius", 8], ["taskRow.paddingHorizontal", 12], ["taskRow.paddingVertical", 10], ["taskRow.glyphFrame", 32], ["taskRow.iconSize", 16], ["taskRow.dotSize", 8], ["taskRow.contentSpacing", 12], ["taskRow.titleRowSpacing", 6], ["taskRow.textStackSpacing", 2], ["taskRow.trailingSpacing", "6 iOS, 12 Android"], ["taskRow.chevronSize", 16]],
      spec: "## Intent\nA background task, such as a subagent, in a list.\n\n## Public API\n- `title`, `state` (running, waitingForInput, done, failed, stopped), `tag`, `detail`, `detailCaption`, `time`, `action` / `onClick`.\n\n## Behavior\nThe state sets the leading glyph and detail tone. Time sits over the caption in a trailing column that never truncates.",
      source: { ios: "Components/Chat/OpenCodeTaskRow.swift", android: "ui/components/chat/OpenCodeTaskRow.kt" },
      render: taskRow, mount: mountTools,
    },
    {
      id: "working-indicator", align: "stretch", pad: true,
      params: [text("label", "Working"), sel("state", ["working", "idle", "expanded", "collapsed", "lifecycle"]), bool("fading", false), sel("turn", ["none", "lifecycle", ...Object.keys(turnStates)], "none", "turn pill")],
      states: [["Working", { state: "working" }], ["Idle", { label: "Idle", state: "idle" }], ["Expanded", { label: "Retrying", state: "expanded" }], ["Fading", { label: "Idle", state: "idle", fading: true }], ["Collapsed", { label: "Idle", state: "collapsed" }], ["Working to idle", { state: "lifecycle" }], ["Turn pill: Working to Done", { turn: "lifecycle" }], ...Object.entries(turnStates).map(([k, v]) => [`Turn pill: ${v[1]}${v[2] ? ", compact" : ""}`, { turn: k }])],
      sheet: [
        { title: "Row states", kind: "stack", inset: true, items: [["Working", { state: "working" }], ["Idle", { label: "Idle", state: "idle" }], ["Expanded", { label: "Retrying", state: "expanded" }], ["Fading", { label: "Idle", state: "idle", fading: true }], ["Collapsed (zero height)", { label: "Idle", state: "collapsed" }], ["Live: working, idle, collapse", { state: "lifecycle" }]] },
        { title: "Turn pill, the app's indicator in every timeline style", kind: "flow", items: [["", { turn: "lifecycle" }], ...Object.keys(turnStates).map((k) => ["", { turn: k }])] },
      ],
      tokens: [["workingIndicator.rowHeight", 40], ["workingIndicator.leadingPadding", 4], ["workingIndicator.spacing", 8], ["workingIndicator.markBox", 12], ["pulsingDot.size", 6], ["pulsingDot.cycle", "900ms, 1 to 0.35"], ["workingIndicator.idleTransition", "220ms"], ["workingIndicator.fadingOpacity", 0.35], ["turnPill.minHeight", 36], ["turnPill.paddingHorizontal", "14, compact 10"], ["turnPill.iconSize", 16], ["turnPill.iconSpacing", 6], ["turnPill.settle", "500ms"], ["turnPill.doneHold", "3000ms"], ["turnPill.leave", "240ms, scale 0.96"], ["turnPill.indicator", "21 dots, 3.2s cycle, 30fps"], ["turnPill.done", "380ms"]],
      spec: "## Intent\nA working, retrying or compacting status row.\n\n## Public API\n- `label`, `state` (working, idle, expanded, collapsed), `fading`.\n\n## Behavior\nWorking pulses a 6pt dot. Idle swaps it for a check over 220 ms. Collapsed has zero height.\n\n## Turn indicator\nSince #1098 Session Chat shows one floating turn pill in every timeline style, and no screen uses this row. Two swells orbit a round field of dots while working. After the turn ends the pill holds the last label for 500 ms, fades the dots into a check over 380 ms, holds Done for 3 s, then fades over 240 ms. The pill is shown here for context. Its home is Floating Pill.",
      source: { ios: "Components/Chat/OpenCodeWorkingIndicator.swift", android: "ui/components/chat/OpenCodeWorkingIndicator.kt" },
      render: workingIndicator, mount: mountTools,
    },
  ]);
})();
