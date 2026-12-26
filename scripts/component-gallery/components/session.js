// Component group: session. Compose other groups with Kit.use(id, props).
(() => {
  const { esc, I, sel, text, bool } = Kit;
  // Nested components need the platform of the frame being rendered.
  let C = Kit.ctx;
  const live = (render) => (p, ctx) => { C = ctx; return render(p, ctx); };
  const button = (p) => Kit.use("button", p, C);
  const badge = (p) => Kit.use("choice-badge", p, C);
  const round = (icon, extra = {}) => button({ variant: "iconCircle", contrast: "low", icon, ...extra });
  // iOS uses the `subtle` contrast for quiet composer actions; Android has no subtle and uses Low.
  const quiet = (icon, extra = {}) => round(icon, { contrast: C.platform === "ios" ? "subtle" : "low", ...extra });
  const compact = (title, contrast = "high", disabled = false) => button({ variant: "compactText", contrast, title, disabled });
  const wide = (title, contrast = "high", disabled = false) => button({ variant: "fullWidthText", contrast, title, disabled });
  const spinner = () => `<span class="sc-spin" aria-hidden="true"></span>`;

  /* ---------- Session Composer ---------- */
  const OPTIONS = [["Minimal patch", "Touch only the failing path"], ["Broader refactor", "Clean up nearby callers too"], ["Investigate first", "Gather more evidence before changing code"]];
  const SCENARIOS = {
    empty: { kind: "prompt", text: "" },
    prompt: { kind: "prompt", text: "Summarize the current changes" },
    mentions: { kind: "prompt", html: `Ask <span class="sc-mention">@explore</span> about this` },
    active: { kind: "prompt", text: "Summarize the current changes", stop: true },
    attachments: { kind: "prompt", text: "", files: [["requirements.pdf", "pdf"], ["notes.md", "text"]] },
    revert: { kind: "prompt", text: "Add a dark mode toggle to Settings", revert: true },
    shell: { kind: "prompt", html: `<span class="sc-mention">!</span>git status`, shell: true },
    sideQuestion: { kind: "prompt", text: "What did we change so far?", stop: true, btw: true },
    commandHint: { kind: "prompt", androidOnly: true, html: `/goal <span class="sc-hint">Describe what “done” looks like…</span>`, noSend: true },
    limitNote: { kind: "prompt", text: "/goal " + "Keep the public API the same. ".repeat(4), noSend: true, note: "4,312 / 4,000 characters · shorten the objective to send", noteError: true },
    childLockout: { kind: "child" },
    permission: { kind: "permission" },
    permissionEdit: { kind: "permission", edit: true },
    permissionNote: { kind: "note" },
    queued: { kind: "permission", count: 3 },
    subagentPermission: { kind: "permission", position: 2, count: 3, by: ["G", "general · subagent wants to run: npm test"] },
    submitting: { kind: "permission", submitting: true },
    error: { kind: "permission", error: "The permission response failed. Try again." },
    question: { kind: "question", selected: ["Minimal patch"], submit: true },
    questionWizard: { kind: "question", wizard: true, selected: ["Minimal patch"], next: true },
    questionWizardLast: { kind: "question", wizard: true, step: 1, header: "Tests", question: "Which tests should we prioritize?", selected: ["Minimal patch"], submit: true },
    multiSelect: { kind: "question", multiple: true, noCustom: true, selected: ["Minimal patch", "Investigate first"], submit: true, hint: "Select all that apply" },
    multiSelectBounded: { kind: "question", multiple: true, noCustom: true, selected: ["Minimal patch", "Investigate first"], submit: true, hint: "Select up to 2" },
    custom: { kind: "question", selected: [], custom: "Ship a focused fix tonight", submit: true },
    questionSubmitting: { kind: "question", selected: ["Minimal patch"], submit: true, submitting: true },
    questionError: { kind: "question", selected: ["Minimal patch"], submit: true, error: "The question response failed. Try again." },
    subagentQuestion: { kind: "question", selected: ["Minimal patch"], submit: true, position: 1, count: 2, by: ["E", "explore · subagent asks"] },
  };

  const attribution = ([letter, summary]) => `<div class="sc-attr"><span class="sc-attr-l">${esc(letter)}</span><span class="sc-attr-t">${esc(summary)}</span>${compact("Open", "low")}</div>`;
  const pager = (position, count, off) => count > 1 ? `<span class="sc-pager">${round("arrow_back", { disabled: off || position <= 1 })}<span class="t-caption">${position} of ${count}</span>${round("arrow_forward", { disabled: off || position >= count })}</span>` : "";
  const dots = (position, count) => count > 1 ? `<div class="sc-dots">${Kit.use("page-indicator", { pages: String(count), current: String(position - 1) }, C)}</div>` : "";

  // Speech model download around the mic: iOS insets the ring and draws a track, Android fills the button.
  const micRing = (fraction) => {
    const ios = C.platform === "ios", r = ios ? 17 : 19, c = 2 * Math.PI * r;
    return `<svg class="sc-ring" viewBox="0 0 40 40" aria-hidden="true">${ios ? `<circle cx="20" cy="20" r="${r}" opacity=".25"/>` : ""}<circle cx="20" cy="20" r="${r}" stroke-linecap="round" stroke-dasharray="${(c * fraction).toFixed(2)} ${c.toFixed(2)}" transform="rotate(-90 20 20)"/></svg>`;
  };
  const mic = (p) => (!p.dictation ? "" : +p.modelProgress > 0 ? `<span class="sc-mic">${quiet("mic")}${micRing(+p.modelProgress)}</span>` : quiet("mic"));

  const promptBody = (s, p) => {
    const hasText = !!(s.text || s.html);
    const sendOn = !s.noSend && (hasText || !!s.files);
    const chips = s.btw ? badge({ variant: "glass", label: "/btw", selected: true })
      : s.shell ? badge({ variant: "glass", label: "Shell", selected: true })
      : ["Claude Sonnet 4", "Build", "Default"].map((label) => badge({ variant: "glass", label, selected: false })).join("");
    const placeholder = s.btw ? "Side question, not added to chat" : "Ask anything...";
    const field = hasText ? (s.html ?? esc(s.text)) : `<span class="ph">${placeholder}</span>`;
    const revert = s.revert ? `<div class="sc-chip sc-revert"><span class="sc-chip-i">${I("undo")}</span><span class="sc-chip-t"><b>Reverting this message</b><small>REVERT</small></span><button class="sc-x" aria-label="Cancel revert">${I("close", 20)}</button></div>` : "";
    const files = (s.files ?? []).map(([filename, variant]) => Kit.use("attachment", { mode: "chip", variant, filename }, C)).join("");
    const send = button({ variant: "iconCircle", contrast: s.btw ? "high" : "accent", icon: "arrow_upward", disabled: !sendOn });
    return `${revert || files ? `<div class="sc-chips-stack">${revert}${files}</div>` : ""}
      <div class="sc-field">${field}</div>
      ${s.note ? `<div class="sc-note ${s.noteError ? "err" : ""}">${esc(s.note)}</div>` : ""}
      <div class="sc-pickers">${chips}</div>
      <div class="sc-actions"><span class="sc-group">${quiet("add", { disabled: !!(s.shell || s.btw) })}${quiet("slash")}${mic(p)}</span><span class="sc-group">${s.stop ? round("stop") : ""}${send}</span></div>`;
  };

  const permissionBody = (s) => {
    const off = !!s.submitting;
    const position = s.position ?? 1, count = s.count ?? 1;
    const lines = s.edit
      ? [["README.md", 1, 1], ["notes/todo.md", 4, 0]].map(([f, a, d]) => `<div class="sc-code">${f}  <span class="add">+${a}</span> <span class="del">−${d}</span></div>`).join("")
      : ["git status --short", "git diff --stat"].map((x) => `<div class="sc-code">${x}</div>`).join("");
    const always = s.edit ? "*" : "git status *, git diff *";
    return `${s.by ? attribution(s.by) : ""}<div class="sc-copy">
        <div class="sc-head"><span class="t-heading">Permission requested</span>${pager(position, count, off)}${round("keyboard_arrow_down")}</div>
        <div class="t-secondary">${s.edit ? "edit" : "bash"}</div><div class="sc-lines">${lines}</div>
        <div class="t-caption sc-weak">Always allows: ${esc(always)}</div>
        ${s.error ? `<div class="t-caption sc-err" role="alert">${esc(s.error)}</div>` : ""}
      </div>
      <div class="sc-decide"><span class="sc-split-host"><span class="sc-split">${Kit.use("split-button", { contrast: "low", title: "Deny", disabled: off }, C)}</span>
        <span class="sc-menu float" hidden><button class="press">${I("close", 18)}<span>Deny</span></button><button class="press">${I("edit", 18)}<span>Deny with a note…<small>Tell the agent what to do instead</small></span></button></span></span>
        <span class="sc-flex"></span>${off ? spinner() : ""}${compact("Always", "low", off)}${compact("Allow once", "high", off)}</div>${dots(position, count)}`;
  };

  const noteBody = () => `<div class="sc-copy"><div class="t-heading">Deny with a note</div>
      <div class="sc-summary"><span class="t-secondary">bash</span><span class="sc-code sc-weak">git status --short</span></div>
      <textarea class="sc-area" rows="3" placeholder="Tell OpenCode what to do differently">Run the tests with --watch=false instead</textarea>
      <div class="t-caption sc-weak">Also denies 1 other waiting request.</div></div>
    <div class="sc-decide">${compact("Cancel", "low")}<span class="sc-flex"></span>${compact("Send", "high")}</div>`;

  const radioIcon = (on) => (on ? "radio_button_checked" : "radio_button_unchecked");
  const optionCard = (title, subtitle, on, off, mode) => Kit.use("list-item", { title, subtitle, caption: "", style: "card", decorator: "icon", icon: radioIcon(on), status: "none", textFlow: "wrapped", selected: on, disabled: off }, C)
    .replace('<div class="c-li', `<div data-sc-opt="${mode}" class="c-li`);

  const questionBody = (s) => {
    const off = !!s.submitting, step = s.step ?? 0, total = s.wizard ? 2 : 1;
    const position = s.position ?? 1, count = s.count ?? 1;
    const counter = total > 1 ? `<span class="t-caption">${count > 1 ? "Step " : ""}${step + 1} of ${total}</span>` : "";
    const options = OPTIONS.map(([l, d]) => optionCard(l, d, s.selected.includes(l), off, s.multiple ? "multi" : "one")).join("");
    const custom = s.noCustom ? "" : optionCard("Type your own answer", "", !!s.custom, off, "custom") + `<textarea class="sc-area" rows="3" placeholder="Enter a custom answer" ${s.custom ? "" : "hidden"}>${esc(s.custom ?? "")}</textarea>`;
    return `${s.by ? attribution(s.by) : ""}<div class="sc-copy">
        <div class="sc-head"><span class="t-heading">${esc(s.header ?? "Approach")}</span>${counter}${pager(position, count, off)}${round("keyboard_arrow_down")}</div>
        <div class="t-secondary">${esc(s.question ?? "How should we implement this change?")}</div>
        <div class="t-caption sc-base">${esc(s.hint ?? "Select one")}</div>
        <div class="sc-options">${options}${custom}</div>
        ${s.error ? `<div class="t-caption sc-err" role="alert">${esc(s.error)}</div>` : ""}
      </div>
      <div class="sc-decide">${compact("Dismiss", "low", off)}<span class="sc-flex"></span>${off ? spinner() : ""}${step > 0 ? compact("Back", "low", off) : ""}${s.next ? compact("Next", "high", off) : compact("Submit", "high", off || !s.submit)}</div>${dots(position, count)}`;
  };

  const childBody = () => `<div class="sc-lock-chips"><span>Claude Sonnet 4</span><span>High</span></div>
    <div class="t-caption sc-base sc-lock-cap">Child sessions cannot be prompted.</div>
    <button class="sc-cta press">Back to main session</button>`;

  const composer = (p, ctx) => {
    const s = SCENARIOS[p.scenario] ?? SCENARIOS.empty;
    if (s.androidOnly && ctx.platform === "ios") return `<div class="sc-only">Android only. iOS has no argument hint on the prompt.</div>`;
    const body = s.kind === "permission" ? permissionBody(s) : s.kind === "note" ? noteBody() : s.kind === "question" ? questionBody(s) : s.kind === "child" ? childBody() : promptBody(s, p);
    const edge = s.kind === "permission" || s.kind === "note" ? (s.error ? "err" : "warn") : "";
    const shell = `<div class="sc-wrap ${p.style}"><div class="sc-shell ${p.style === "docked" ? "" : "float"} ${edge}">${p.interrupt ? `<div class="sc-kbd">Esc again to interrupt</div>` : ""}${body}</div></div>`;
    if (!p.backdrop) return shell;
    const lines = [92, 78, 86, 64, 90, 72].map((w) => `<i style="width:${w}%"></i>`).join("");
    return `<div class="sc-stage"><div class="sc-lines-bg">${lines}</div>${p.style === "docked" ? "" : `<div class="sc-scrim ${p.away ? "away" : ""}"></div>`}${shell}</div>`;
  };

  /* ---------- Floating pill: the shared component, with this feature's icon ---------- */
  const floating = (props, _from, to) => Kit.use("floating-pill", to ? { ...props, icon: to } : props, C);

  /* ---------- Session Branch Pill ---------- */
  const FILES = [["Sources/App/Session/BranchPill.swift", 96, 4], ["Sources/App/Session/BranchPopover.swift", 24, 2], ["Tests/BranchPillTests.swift", 8, 8], ["Sources/App/Legacy/OldBranchRow.swift", 0, 6], ["Resources/branch-icon.png", 0, 0]];
  const BRANCHES = {
    changes: { branch: "feature/session-branch", files: FILES },
    noChanges: { branch: "feature/session-branch", files: [] },
    worktree: { branch: "feature/worktree-checkout", worktree: true, files: FILES.slice(0, 2) },
    manyFiles: { branch: "feature/ope-48-session-branch-pill-with-a-very-long-name", files: [...FILES, ["README.md", 3, 0], ["docs/notes.md", 0, 4]] },
  };
  const totals = (files) => files.reduce((t, f) => [t[0] + f[1], t[1] + f[2]], [0, 0]);
  const stat = (a, d) => `<span class="sb-stat">${a > 0 ? `<span class="add">+${a}</span>` : ""}${d > 0 ? `<span class="del">−${d}</span>` : ""}</span>`;
  const branchLabel = (b) => {
    if (!b.files.length) return "";
    const [a, d] = totals(b.files);
    const parts = [a > 0 && `+${a}`, d > 0 && `−${d}`].filter(Boolean);
    return parts.length ? parts.join(" ") : `${b.files.length} ${b.files.length === 1 ? "file" : "files"}`;
  };
  const branchPill = (b) => {
    const label = branchLabel(b), icon = b.worktree ? "call_split" : "git_branch";
    return label ? floating({ layout: "iconLabel", state: "ready", label }, "call_split", icon) : floating({ layout: "iconOnly", state: "ready", label: `Branch ${b.branch}, no changes` }, "arrow_downward", icon);
  };
  const popover = (b) => {
    const [a, d] = totals(b.files);
    const top = [...b.files].sort((x, y) => (y[1] + y[2]) - (x[1] + x[2]) || x[0].localeCompare(y[0])).slice(0, 3);
    const action = (icon, title) => `<button class="sb-action press"><span class="sb-action-i">${I(icon)}</span><span>${title}</span></button>`;
    return `<div class="sb-pop float"><div class="sb-sec sb-head"><span class="sb-ic">${I(b.worktree ? "call_split" : "git_branch", 16)}</span><span class="sb-names"><b>${esc(b.branch)}</b><small>Based on main</small></span></div>
      ${b.files.length ? `<div class="sb-sec sb-files"><div class="sb-file sb-count"><span>${b.files.length} uncommitted ${b.files.length === 1 ? "file" : "files"}</span>${stat(a, d)}</div>${top.map(([f, x, y]) => `<div class="sb-file"><span class="sb-path"><bdi>${esc(f)}</bdi></span>${stat(x, y)}</div>`).join("")}</div>` : ""}
      <div class="sb-acts">${b.files.length ? action("description", "View all changes") : ""}${action("content_copy", "Copy branch name")}</div></div>`;
  };

  /* ---------- Session Todo Item ---------- */
  const TODO = { pending: "Summarize what the README says in 2 sentences", inProgress: "List the top-level files in this repo", completed: "Suggest one small follow-up improvement", cancelled: "Optional deep dive into the build scripts" };
  const todo = (p) => `<div class="st-row ${p.status}"><span class="st-mark">${p.status === "completed" || p.status === "cancelled" ? I("check", 12) : p.status === "inProgress" ? "<i></i>" : ""}</span><span class="st-text">${esc(p.content || TODO[p.status])}</span></div>`;

  /* ---------- Session Status Bar ---------- */
  const ring = (fraction) => {
    const r = 6.25, c = 2 * Math.PI * r;
    const color = fraction >= 0.85 ? "var(--error)" : fraction >= 0.7 ? "var(--warning)" : "var(--icon-strong-base)";
    return `<svg viewBox="0 0 14 14" width="14" height="14" fill="none" stroke-width="1.5"><circle cx="7" cy="7" r="${r}" stroke="var(--icon-base)"/>${fraction == null ? "" : `<circle cx="7" cy="7" r="${r}" stroke="${color}" stroke-linecap="round" stroke-dasharray="${(c * fraction).toFixed(2)} ${c.toFixed(2)}" transform="rotate(-90 7 7)"/>`}</svg>`;
  };
  const statusBar = (p) => `<div class="ss-bar"><button class="ss-btn" aria-label="${p.usage === "unavailable" ? "Context usage unavailable" : `Context usage ${parseInt(p.usage, 10)} percent`}">${ring(p.usage === "unavailable" ? null : parseInt(p.usage, 10) / 100)}</button></div>`;

  /* ---------- Background Work Pill ---------- */
  const WORK = { subagents: "3 subagents", mixed: "3 subagents · 2 shells", shells: "2 shells", one: "general needs input", oneRunning: "general needs input · 4 running", many: "2 subagents need input · 3 running" };
  const workPill = (p) => {
    const waiting = p.work === "one" || p.work === "oneRunning" || p.work === "many";
    return floating({ layout: waiting ? "counterWaiting" : "counter", state: waiting ? "needsAttention" : "live", label: WORK[p.work], compact: p.compact });
  };

  /* ---------- Dictation Card ---------- */
  const SPEECH = (ctx) => ctx.platform === "ios" ? "iOS" : "Android";
  const unavailable = (v, ctx) => {
    const sys = SPEECH(ctx), model = "English speech model";
    return ({
      permissionDenied: { title: "Microphone access is off", action: "Open Settings" },
      modelNotInstalled: { title: `${sys} needs its ${model}`, detail: `Dictation runs on this device, so your voice is never uploaded. ${sys} downloads the model once and keeps it for every app.`, action: "Download" },
      modelDownloading: { title: `${sys} is downloading the ${model}`, progress: true, detail: "This is a system download. It keeps going if you close this card.", action: "Downloading…", off: true },
      modelDownloadStarting: { title: `${sys} is downloading the ${model}`, progress: "start", detail: "This is a system download. It keeps going if you close this card.", action: "Downloading…", off: true },
      modelDownloadQueued: { title: `${sys} will download the ${model} later`, detail: `${sys} queued the download. It may wait for Wi-Fi, charging, or free storage. Check again in a few minutes.`, action: "Check Again" },
      modelDownloadFailed: { title: `${sys} couldn't download the ${model}`, detail: "Check the connection and free storage on this device, then try again.", action: "Try Again" },
      recognizerError: { title: "Dictation stopped", action: "Retry" },
    })[v];
  };
  const dotPath = (dots) => dots.map(([x, y, r]) => `M${(x - r).toFixed(1)} ${y.toFixed(1)}a${r.toFixed(2)} ${r.toFixed(2)} 0 1 0 ${(2 * r).toFixed(2)} 0a${r.toFixed(2)} ${r.toFixed(2)} 0 1 0 ${(-2 * r).toFixed(2)} 0`).join("");
  // The print field, held on the frame both apps show under Reduce Motion (t = 1.7): halftone dots
  // on a 5.25 pitch, 19 rows, whose size grows with the voice level in coarse steps.
  const FIELD_PITCH = 5.25, FIELD_ROWS = 19, FIELD_H = 100;
  const dotField = (level, ctx) => {
    const ios = ctx.platform === "ios", steps = ios ? 4 : 3, p = Math.round(level * steps) / steps, t = 1.7;
    const w = ios ? 362 : 346, cols = Math.floor(w / FIELD_PITCH), ox = (w - cols * FIELD_PITCH) / 2, oy = (FIELD_H - FIELD_ROWS * FIELD_PITCH) / 2, dots = [];
    for (let c = 0; c < cols; c++) for (let r = 0; r < FIELD_ROWS; r++) {
      const u = c / cols, z = (r + 0.5) / FIELD_ROWS, theta = u * 10.6 - t * 2;
      const field = 0.5 + 0.3 * Math.cos(theta + Math.sin(z * 6.28 - t)) + 0.29 * Math.sin(z * 9 + 2.6 * t - u * 6) + 0.15 * Math.sin(18 * u + 11 * z + t);
      const weight = (0.07 + Math.min(1, Math.max(0, field)) * (0.45 + 0.53 * p)) * (0.28 + 0.78 * Math.sin(Math.PI * z));
      const radius = Math.min(0.63, weight * 0.68) * FIELD_PITCH;
      if (radius > 0.05) dots.push([ox + (c + 0.5) * FIELD_PITCH, oy + (r + 0.5) * FIELD_PITCH, radius]);
    }
    return `<svg class="sd-field" viewBox="0 0 ${w} ${FIELD_H}" preserveAspectRatio="xMidYMid slice" aria-hidden="true"><path d="${dotPath(dots)}"/></svg>`;
  };
  // The field folds into this small print once the recordings are in review.
  const MARK_ROWS = [1, 3, 5, 7, 5, 3, 5, 5, 3, 3, 1], MARK_R = [0.76, 1.08, 1.26, 1.38, 1.31, 1.05, 1.16, 1.31, 1.15, 0.88, 0.65];
  const reviewMark = () => `<svg class="sd-mark" viewBox="0 0 32 19" aria-hidden="true"><path d="${dotPath(MARK_ROWS.flatMap((n, col) => Array.from({ length: n }, (_, i) => { const off = i - (n - 1) / 2; return [1.5 + 2.9 * col, 9.5 + 2.76 * off, Math.max(0.2, MARK_R[col] - 0.18 * Math.abs(off))]; })))}"/></svg>`;

  // What each app's own gallery dictates.
  const LINES = {
    ios: ["Run the unit tests for the composer with a subagent.", "If anything fails, fix it before you touch the gallery.", "Then open a pull request with a short summary.", "Keep the screenshots to the gallery only.", "Check the largest text size too.", "And the dark theme.", "Mention what you could not verify on a device.", "Last one: tag the design review."],
    android: ["Run the tests with a subagent.", "Push the branch when tests pass.", "Then open a pull request.", "Ask for a review before you merge.", "Include the exact rounding examples in the pull request.", "Run the same cases with negative numbers and check the currency symbols.", "Leave the locale settings alone.", "Add a short explanation of the integer conversion."],
  };
  const recordings = (n, ctx) => Array.from({ length: n }, (_, i) => ({ id: i + 1, text: LINES[ctx.platform][i % 8], seconds: ctx.platform === "ios" ? 3 + i * 2 : 4 + i }));
  const takes = (sample, ctx) => {
    const ios = ctx.platform === "ios", take = ios ? { committed: "Then open a pull request ", volatile: "with a short summary" } : { committed: "Run the tests with a subagent.", volatile: " Push the branch" };
    const earlier = recordings(ios ? 1 : 0, ctx);
    return ({
      recordingQuiet: { recordings: earlier, take: { ...take, level: ios ? 0.08 : 0 } },
      recordingLoud: { recordings: earlier, take: { ...take, level: 1 } },
      recordingNoText: { recordings: [], take: { committed: "", volatile: "", level: ios ? 0.45 : 0.3 } },
      draftNoText: { recordings: [], before: "I had never", take: { committed: "", volatile: "", level: ios ? 0.45 : 0.3 } },
      draftRecording: { recordings: [], before: "I had never", take: { committed: "seen this crash before the last update.", volatile: "", level: ios ? 0.45 : 0.3 } },
      draftReview: { recordings: recordings(2, ctx), before: "Before you start:\n", after: " Thanks!" },
      rerecording: { recordings: recordings(3, ctx), take: { ...(ios ? take : { committed: "Push only after review.", volatile: "" }), replaces: 2, level: ios ? 0.45 : 0.5 } },
      transcribing: { recordings: recordings(1, ctx), transcribing: true, take: { ...(ios ? take : { committed: "Push the branch", volatile: " when tests pass" }), level: 0 } },
      reviewOne: { recordings: recordings(1, ctx) },
      reviewFour: { recordings: recordings(4, ctx) },
      reviewMany: { recordings: recordings(ios ? 8 : 14, ctx) },
      selected: { recordings: recordings(4, ctx), selected: 2 },
      tryOut: { recordings: [{ id: 1, text: ios ? LINES.ios[0] : LINES.android[0], seconds: 3 }], tag: ios ? "Trying Parakeet V2 · English" : "Trying Parakeet 110M · English" },
    })[sample];
  };
  const clock = (n) => `${String(Math.floor(n / 60)).padStart(2, "0")}:${String(n % 60).padStart(2, "0")}`;
  const pillBtn = (title, disabled = false, contrast = "high") => button({ variant: "pillText", size: "large", contrast, title, fillsWidth: true, disabled });
  const bigRound = (icon, disabled = false) => round(icon, { size: "large", disabled });
  const print = (st, ctx) => {
    const ios = ctx.platform === "ios", { take, recordings: list, selected } = st, review = !take;
    const at = selected ? list.findIndex((r) => r.id === selected) + 1 : 0;
    const status = st.transcribing ? "Transcribing" : take?.replaces ? `Re-recording ${take.replaces}` : "Recording";
    const head = review
      ? `<div class="sd-hint">${I("edit", 15)}<span>${selected ? "Re-record replaces only the selected text" : "Tap text to select a recording"}</span></div>
         <div class="sd-rev">${reviewMark()}<span>${selected ? `${at} of ${list.length}` : `${list.length} ${list.length === 1 ? "recording" : "recordings"}`}</span>${selected ? button({ variant: "iconCircle", icon: "delete", contrast: "text" }) : compact("Clear", "text")}<b>${clock(list.reduce((t, r) => t + r.seconds, 0))}</b></div>`
      : `<div class="sd-rec"><i></i><span>${esc(status)}</span><b>${clock(ios && st.transcribing ? 6 : 12)}</b></div><div class="sd-rule"></div>${dotField(take.level, ctx)}`;
    const live = take && [take.committed.trim() && `<span>${esc(take.committed)}</span>`, take.volatile && `<span class="vol">${esc(take.volatile)}</span>`, !st.transcribing && `<span class="wait">${take.committed ? " " : ""}Listening…</span>`].filter(Boolean).join("");
    const parts = review ? list.map((r) => `<mark class="${!selected ? "" : r.id === selected ? "on" : "off"}">${esc(r.text)}</mark>`)
      : take.replaces ? list.map((r) => r.id === take.replaces ? live : `<span class="old">${esc(r.text)}</span>`)
      : [...list.map((r) => `<span class="old">${esc(r.text)}</span>`), live];
    // The prompt's own text, dimmed around the dictation. With nothing heard, "Listening…" takes its own line.
    const old = (text) => text ? `<span class="old">${esc(text)}</span>` : "";
    const waits = take && !take.replaces && !(take.committed + take.volatile).trim() && !st.after && !st.transcribing;
    const last = waits && (parts.length > 1 || st.before) ? "\n" + parts.pop() : "";
    const text = old(st.before) + (st.before && !/\s$/.test(st.before) && parts.length ? " " : "") + parts.join(" ") + last + old(st.after);
    const tip = take && !take.committed ? `<div class="sd-tip">Text appears when you pause</div>` : "";
    const primary = !review ? (st.tag ? "Done" : "Review") : st.tag ? "Back to models" : selected && list.length > 1 ? "Insert all" : "Insert";
    const send = list.length + (take && !take.replaces ? 1 : 0) > 1 ? "Send all" : "Send";
    const actions = st.transcribing
      ? `<span class="t-secondary">Will send when ready</span>${pillBtn("Review instead", false, "low")}`
      : bigRound(selected ? "arrow_back" : "close") + (review ? bigRound("mic") : "") +
        (st.tag ? pillBtn(primary) : pillBtn(primary, false, "low") + pillBtn(send));
    return `${st.tag ? `<div class="sd-tag">${esc(st.tag)}</div>` : ""}${head}<div class="sd-body ${review ? "review" : ""}"><div class="sd-text ${review ? "review" : ""}">${text}</div>${tip}</div>
      <div class="sd-actions">${actions}</div>`;
  };
  // Android's gallery shows the card on the composer surface it lives in; the iOS card brings its own small inset.
  const sdCard = (html, ctx) => ctx.platform === "ios" ? `<div class="sd-card">${html}</div>` : `<div class="sd-card sd-shell float">${html}</div>`;
  const dictation = (p, ctx) => {
    const v = p.sample;
    if (v === "modelDownloadQueued" && ctx.platform === "ios") return `<div class="sc-only">Android only. iOS has no download queued state.</div>`;
    const st = takes(v, ctx);
    if (st) return sdCard(print(st.take && +p.level >= 0 && p.level !== "sample" ? { ...st, take: { ...st.take, level: +p.level } } : st, ctx), ctx);
    const u = unavailable(v, ctx), pct = ctx.platform === "ios" ? 45 : 60, start = u.progress === "start";
    const prog = u.progress ? `<div class="sd-prog"><div class="sd-track ${start ? "ind" : ""}"><i style="width:${start ? 35 : pct}%"></i></div><span>${start ? "Starting…" : `${pct}%`}</span></div>` : "";
    const body = `<div class="sd-un"><div class="sd-title">${esc(u.title)}</div>${prog}${u.detail ? `<div class="t-secondary sd-detail">${esc(u.detail)}</div>` : ""}</div>`;
    const actions = ctx.platform === "ios" ? `<div class="sd-stack">${wide("Cancel", "low")}${wide(u.action, "high", !!u.off)}</div>` : `<div class="sd-actions">${bigRound("close")}${pillBtn(u.action, !!u.off)}</div>`;
    return ctx.platform === "ios" ? `<div class="sd-card sd-off">${body}${actions}</div>` : sdCard(body + actions, ctx);
  };
  // iOS keeps the newest text in view while recording; Android does in review too.
  const scrollDictation = (root) => root.querySelectorAll(".sd-text").forEach((el) => {
    const review = el.classList.contains("review"), over = el.scrollHeight > el.clientHeight + 1;
    el.classList.toggle("over", over);
    if (over && (!review || Kit.ctx.platform === "android")) el.scrollTop = el.scrollHeight;
  });

  /* ---------- Speech Models ---------- */
  // Each app suggests its own model, so names, sizes and progress differ.
  const MODEL = {
    ios: { name: "Parakeet V2", size: "464 MB", down: 26, wait: 40 },
    android: { name: "Parakeet 110M", size: "135 MB", down: 42, wait: 15 },
  };
  const modelCards = (ctx) => {
    const ios = ctx.platform === "ios", m = MODEL[ctx.platform], sized = `${m.name} · ${m.size}`;
    return {
      offer: { subtitle: `${m.name} · Works offline`, body: "offer" },
      downloading: { subtitle: sized, body: "progress", pct: m.down },
      waiting: { subtitle: sized, body: "waiting", pct: m.wait },
      settingUp: { subtitle: "Parakeet Redux · 220 MB", body: "settingUp" },
      failed: { subtitle: sized, body: "failed" },
      ready: { subtitle: `${sized} · Ready`, body: "ready" },
      untilReady: { subtitle: "Parakeet V2 · using Parakeet 110M until ready", body: "progress", pct: 40 },
      gap: ios ? { title: "Chinese dictation", subtitle: "No iPhone model for Chinese yet", body: "gap" } : { subtitle: "No Android model for English yet", body: "gap" },
    };
  };
  const pair = (a, b) => `<div class="sm-pair">${wide(a, "low")}${wide(b, "low")}</div>`;
  const modelProgress = (c, caption, ctx) => {
    if (ctx.platform === "ios") return `<div class="sm-prog"><div class="sd-track ${c.pct == null ? "mid" : ""}"><i style="width:${c.pct ?? 30}%"></i></div><span>${c.pct == null ? "Setting up…" : `${c.pct}%`}</span></div>`;
    return `<div class="sm-prog"><div class="sd-track"><i style="width:${c.pct}%"></i></div><div class="sm-cap"><span>${esc(caption)}</span><span>${c.pct}%</span></div></div>`;
  };
  const notice = (message, tone, actionTitle) => Kit.use("inline-notice", { variant: "banner", tone, message, action: true, actionTitle }, C);
  const modelBody = (c, docked, ctx) => {
    const ios = ctx.platform === "ios", m = MODEL[ctx.platform], end = docked ? pair("Cancel", "Hide") : wide("Cancel", "low");
    return ({
      offer: () => `${docked ? `<div class="sm-info">Download a speech model for your language to dictate offline. Your voice stays on this device.</div>` : ""}${wide(`Download · ${m.size}`)}${docked ? pair("Not now", "Speech models") : ""}`,
      progress: () => modelProgress(c, "", ctx) + end,
      waiting: () => modelProgress(c, "Waiting for Wi-Fi", ctx) + (ios ? notice("Waiting for Wi-Fi", "neutral", "Use mobile data") : wide("Use mobile data")) + end,
      settingUp: () => modelProgress(c, "", ctx) + (docked ? wide("Hide", "low") : ""),
      failed: () => notice("Couldn’t download. Check the connection.", "error", "Try Again") + (docked ? wide("Hide", "low") : ""),
      ready: () => wide("Try it", "low"),
      gap: () => wide("Use built-in dictation") + wide("Find more models", "low") + (docked ? pair("Not now", "Change language") : wide("Change language", "low")),
    })[c.body]();
  };
  const modelPills = (ctx) => {
    const ios = ctx.platform === "ios", list = [{ layout: "progress", state: "live", label: ios ? "Speech model 26%" : "Speech model 42%" }];
    if (ios) list.push({ layout: "progressOpen", state: "live", label: "Setting up…" });
    list.push({ layout: "label", state: "error", label: "Download interrupted" }, { layout: "iconLabel", icon: "check", state: "ready", label: ios ? "Parakeet V2 is ready" : "Dictation ready" });
    return `<div class="sm-pills">${list.map((x) => floating(x)).join("")}</div>`;
  };
  const speechModels = (p, ctx) => {
    const ios = ctx.platform === "ios";
    if (p.show === "pills") return modelPills(ctx);
    if (p.show === "tryOut") return sdCard(print(takes("tryOut", ctx), ctx), ctx);
    if (p.phase === "settingUp" && !ios) return `<div class="sc-only">iOS only. Android models need no setup after the download.</div>`;
    if (p.phase === "untilReady" && ios) return `<div class="sc-only">Shown on Android, where a second model can already be on the phone.</div>`;
    const c = modelCards(ctx)[p.phase], docked = p.show === "setup";
    const row = Kit.use("list-item", { title: c.title ?? "English dictation", subtitle: c.subtitle, caption: "", status: "none", decorator: "icon", icon: "mic", style: "plain", textFlow: "wrapped" }, ctx);
    // Docked on iOS the composer's shell is the card; Android keeps the card's own outline.
    const card = `<div class="sm-card ${docked && ios ? "" : "boxed"}">${row}<div class="sm-foot">${modelBody(c, docked, ctx)}</div></div>`;
    return docked ? `<div class="${ios ? "sm-dock" : "sd-shell float"}">${card}</div>` : card;
  };

  /* ---------- Drop Overlay ---------- */
  const DROPS = {
    images: { title: "Drop to attach 3 images", subtitle: "Adds them to the message you are writing", previews: ["IMG", "IMG", "IMG"] },
    mixed: { title: "Drop to attach 2 files", subtitle: "1 will be skipped · Folders can't be attached.", previews: ["IMG", "TEXT"] },
    reject: { title: "Can't attach this", subtitle: "Folders can't be attached.", reject: true },
  };
  const drop = (p) => {
    const d = DROPS[p.variant];
    return `<div class="so-host"><div class="so-scrim"></div><div class="so-card ${d.reject ? "reject" : ""}"><svg class="so-dash" aria-hidden="true"><rect x="1" y="1" rx="21" ry="21" style="width:calc(100% - 2px);height:calc(100% - 2px)"/></svg><span class="so-icon">${I(d.reject ? "close" : "arrow_downward", 28)}</span>${d.previews ? `<div class="so-prev">${d.previews.map((x) => `<span>${x}</span>`).join("")}</div>` : ""}<div class="t-heading so-title">${esc(d.title)}</div><div class="t-secondary so-sub">${esc(d.subtitle)}</div></div></div>`;
  };

  /* ---------- Session List Skeleton ---------- */
  const WIDTHS = [[72, 46], [58, 52], [80, 40], [64, 50], [50, 44], [70, 48]];
  // iOS tints the avatar with the badge fill, Android with the badge tint.
  const accentFill = (accent, ctx) => Kit.accent(accent, ctx)[ctx.platform === "android" ? 1 : 0];
  const skelRow = (i, accent, ctx, opacity = 1) => {
    const [t, s] = WIDTHS[i % WIDTHS.length];
    const avatar = accent !== "neutral" ? `style="background:${accentFill(accent, ctx)};opacity:var(--sk-avatar)"` : `class="neutral"`;
    return `<div class="sk-row" style="opacity:${opacity}"><span class="sk-av-wrap"><i ${avatar}></i></span><span class="sk-lines"><i class="sk-bar t" style="width:${t}%"></i><i class="sk-bar s" style="width:${s}%"></i></span><i class="sk-bar sk-pill"></i></div>`;
  };
  const skeleton = (p, ctx) => {
    const n = p.mode === "row" ? 1 : parseInt(p.rows, 10);
    const rows = Array.from({ length: n }, (_, i) => skelRow(i, p.accent, ctx, p.mode === "row" ? 1 : Math.max(1 - i * 0.12, 0.2))).join("");
    return `<div class="sk-list">${rows}${p.slow && p.mode !== "row" ? `<div class="sk-cap t-caption">Still loading — large projects can take a moment</div>` : ""}</div>`;
  };

  /* ---------- Session List Dock ---------- */
  // Project tabs take the automatic color of their path.
  const TABS = {
    all: { title: "All projects", subtitle: "3 projects", all: true },
    mobile: { title: "opencode-mobile", subtitle: "~/opencode-mobile", letter: "O", accent: "lime" },
    playground: { title: "playground", subtitle: "~/playground", letter: "P", accent: "blue" },
    api: { title: "api-client", subtitle: "~/api-client", letter: "A", accent: "violet" },
  };
  const ORDER = ["all", "mobile", "playground", "api"];
  const scopeMark = (t, ctx) => `<span class="sl-mark ${t.all ? "all" : ""}">${t.all ? I("widgets", 16) : Kit.badge({ glyph: t.letter, accent: t.accent, size: "row" }, ctx)}</span>`;
  const scope = (id, load, ctx) => {
    const t = TABS[id];
    const subtitle = load === "loading" ? "Loading sessions…" : load === "slow" ? "Still loading…" : load === "failed" ? "Couldn’t load sessions" : t.subtitle;
    return `<button class="sl-scope" data-sl-scope="${id}">${scopeMark(t, ctx)}<span class="sl-id"><b>${esc(t.title)}</b><small class="${load === "failed" ? "err" : ""}">${esc(subtitle)}</small></span>${load === "loading" || load === "slow" ? spinner() : ""}<span class="sl-chev">${I("keyboard_arrow_down", 16)}</span></button>`;
  };
  const dock = (p, ctx) => {
    const tab = p.project === "one" ? "mobile" : p.selected;
    return `<div class="sl-dock-wrap"><div class="sl-dock float">${p.error ? `<div class="t-secondary sc-err">Could not create session. Try again.</div>` : ""}${p.project === "none" ? "" : scope(tab, p.load, ctx)}<div class="sl-cta"><button class="sl-add press" aria-label="Add project">${I("create_new_folder", 22)}</button><button class="sl-new press">New session</button></div></div></div>`;
  };

  /* ---------- Session List ---------- */
  // `age` in hours places a row in Recent (24 h) and in its day. iOS pins sample badges; Android takes each path's automatic color.
  const PROJECT = { O: ["opencode-mobile", { ios: "violet", android: "lime" }], P: ["playground", { ios: "cyan", android: "blue" }], A: ["api-client", { ios: "amber", android: "violet" }] };
  const row = (title, letter, status, tone, caption, age, extra = {}) => ({ title, letter, status, tone, caption, age, project: PROJECT[letter][0], ...extra });
  const APPROVE = row("Approve Migration Script", "A", "Needs input", "warning", "2m ago", 0.03, { active: "Needs input" });
  const SESSIONS = {
    ios: [
      APPROVE,
      row("Refactor Navigation", "O", "Running", "interactive", "now", 0, { tree: "803-compact-home-session-rows-with-a-classic-option", pulse: true, active: "Running" }),
      row("Resume Cached Chat", "O", "Running", "stale", "14m ago", 0.23),
      row("Bug: Header Clipping", "P", "Idle", "info", "14m ago", 0.23, { hidden: true }),
      row("Add Dark Mode Assets", "O", "Ready", "success", "3h ago", 3, { tree: "opencode-mobile-779", unread: true }),
      row("Review Session List", "A", "Retrying · 2", "warning", "2d ago", 48, { name: "api-client-for-the-enterprise-billing-platform", tree: "ope-1042-retry" }),
    ],
    android: [
      APPROVE,
      row("Refactor Navigation", "O", "Running", "interactive", "now", 0, { tree: "794-readable-tool-results", pulse: true, active: "Running" }),
      row("Retry Provider Error", "O", "Retrying · 2", "warning", "now", 0, { tree: "ope-1042-show-worktree-and-project-on-home-rows" }),
      row("Cached Working Session", "O", "Running", "stale", "now", 0),
      row("Server Unread: Done", "P", "Done", "success", "5m ago", 0.08, { unread: true }),
      row("Server Unread: Failed", "P", "Failed", "error", "8m ago", 0.13, { unread: true }),
      row("Server Unread: Stopped", "P", "Stopped", "warning", "11m ago", 0.18, { unread: true }),
      row("Bug: Header Clipping", "P", "Idle", "info", "14m ago", 0.23, { hidden: true }),
      row("Add Dark Mode Assets", "O", "Ready", "success", "3h ago", 3, { unread: true }),
      row("Review Session List", "A", "Running", "interactive", "2d ago", 48, { pulse: true }),
    ],
  };
  const idle = (s, i) => ({ ...s, status: "Idle", tone: "info", pulse: false, unread: false, caption: C.platform === "ios" ? `${i + 3}d ago` : "4d ago", ...(C.platform === "ios" ? { tree: "" } : {}) });
  const sessionRow = (s, style, { recent = false, marks = false } = {}) => {
    const accent = PROJECT[s.letter][1][C.platform], quiet = s.status === "Idle", common = { title: s.title, letter: s.letter, accent, caption: s.caption, captionMark: marks && !!s.hidden, style: "plain", statusText: s.status };
    return style === "classic"
      ? Kit.use("list-item", { ...common, subtitle: `~/${s.project}`, decorator: "letter", dot: recent ? s.tone : "none", status: s.tone }, C)
      : Kit.use("list-item", { ...common, variant: "compact", decorator: "compactLetter", subtitle: "", pathPrimary: s.name ?? s.project, pathSecondary: s.tree ?? "", emphasized: !!s.unread, dot: quiet ? "none" : s.tone, pulsing: !!s.pulse, status: quiet ? "none" : s.tone }, C);
  };
  const header = (title, value = "", link = false) => Kit.use("section-header", { title, variant: "label", value, trailing: link ? "action" : "none", action: "All sessions" }, C);
  const circleRow = (icon, title, subtitle, extra = {}) => Kit.use("list-item", { title, subtitle, caption: "", status: "none", decorator: "iconCircle", icon, ...extra }, C);
  const allSessionsRow = () => `<div class="sl-all">${circleRow("list", "All sessions", "By day, with search", { accessory: "disclosure" })}</div>`;

  /* Recents swipe: the row slides toward the start over a neutral fill. */
  const swipeRow = (kind) => {
    const list = SESSIONS[C.platform], s = kind === "blocked" ? list[1] : kind === "read" ? list.find((x) => x.unread) : list.find((x) => x.hidden);
    const reveal = kind === "blocked" ? `<span class="sl-lock">${I("lock", 16)}<span>${esc(s.active)}</span></span>` : `<span class="sl-act">${I(kind === "read" ? "check" : "close", 18)}<span>${kind === "read" ? "Mark as read" : "Hide"}</span></span>`;
    return `<div class="sl-swipe ${kind}">${reveal}<div class="sl-slide">${sessionRow(s, "compact", { recent: true })}</div></div>`;
  };

  /* Filter by project sheet's rows. */
  const WORKTREES = [["main", "~/opencode-mobile"], ["feature/compact-rows", "~/opencode-mobile-803"]];
  const treesPill = (open, off) => Kit.use("expand-pill", { title: "2 worktrees", expanded: open, disabled: off }, C);
  const picker = (edit) => {
    const handle = `<span class="sl-grip">${I("drag_handle", C.platform === "ios" ? 18 : 20)}</span>`;
    const project = (id, open) => { const t = TABS[id]; return `<div class="sl-pick">${edit ? handle : ""}${Kit.use("list-item", { title: t.title, subtitle: t.subtitle, caption: "", status: "none", decorator: "letter", letter: t.letter, accent: t.accent, editable: edit }, C)}${id === "mobile" ? `<span class="sl-pick-end">${treesPill(open, edit)}</span>` : ""}</div>`; };
    const trees = edit ? "" : WORKTREES.map(([name, path]) => `<div class="sl-tree">${Kit.use("list-item", { title: name, subtitle: path, caption: "", status: "none", decorator: "icon", icon: "call_split" }, C)}</div>`).join("");
    return `<div class="sl-picker">${edit ? `<div class="sl-note">Tap a project to change its icon. Drag to reorder. Worktrees stay with their project.</div>` : ""}${circleRow("widgets", "All projects", "3 projects")}${project("mobile", !edit)}${trees}${project("playground")}${project("api")}</div>`;
  };

  const sessionList = (p, ctx) => {
    if (p.swipe !== "none") return swipeRow(p.swipe);
    if (p.picker !== "none") return picker(p.picker === "edit");
    const tab = TABS[p.selected], rows = SESSIONS[ctx.platform].filter((s) => p.selected === "all" || s.project === tab.title), recents = p.mode === "recents", empty = p.state === "empty";
    const draw = (list, opts) => list.map((s) => sessionRow(s, p.rowStyle, opts)).join("");
    let body = "";
    if (p.state === "loading") body = `${header(tab.title)}${skeleton({ mode: "list", rows: "6", accent: tab.accent ?? "neutral", slow: false }, ctx)}`;
    else if (p.state === "failed") body = `<div class="sl-fail">${Kit.use("empty-state", { title: `Couldn't load ${tab.title}`, message: "The server didn't return this project's sessions.", icon: false, primary: "Retry", fills: false }, ctx)}</div>`;
    else if (recents && p.state === "cleared") body = header("Recent", "24h") + circleRow("check", "All clear", `${rows.filter((s) => s.age < 24).length} cleared · New work shows up here`, { circleTone: "success" }) + allSessionsRow();
    else if (recents && p.state === "quiet") body = header("Recent", "24h") + circleRow("clock", "Nothing in the last 24 hours", "Tap to widen the Recent window") + header("Earlier") + draw((ctx.platform === "ios" ? rows : rows.slice(1)).slice(0, 3).map(idle)) + allSessionsRow();
    // With more rows than fit above the dock, the Recent header carries the way to All sessions.
    else if (recents) body = header("Recent", "24h", rows.length > 4) + draw(rows, { recent: true }) + allSessionsRow();
    else if (p.mode === "allSessions") {
      const byAge = [...rows].sort((a, b) => a.age - b.age), today = byAge.filter((s) => s.age < 24), older = byAge.filter((s) => s.age >= 24);
      body = (today.length ? header("Today") + draw(today, { marks: true }) : "") + (older.length ? header("Sunday, Dec 20") + draw(older, { marks: true }) : "");
    } else if (!empty) body = header("Recent") + draw(rows, { recent: true });
    // All sessions is a screen of its own, without the dock.
    const bottom = p.mode === "allSessions" ? "" : `<div class="sl-fade"></div>${dock({ selected: p.selected, project: "many", load: p.state === "loading" || p.state === "failed" ? p.state : "none", error: false }, ctx)}`;
    return `<div class="sl-screen"><div class="sl-feed">${body}</div>${bottom}</div>`;
  };

  const SPEC = {
    branch: "## Intent\nSession Chat context pill for the session's branch. Shows an icon and line counts, or the icon alone without changes.\n## Public API\n`summary` (branch, base, isWorktree, files), `onViewAllChanges`, `onBranchNameCopied`.\n## Behavior\nTap opens a 320 wide card under the pill with branch details, the three most-changed files, View all changes, and Copy branch name.",
    work: "## Intent\nLive counter of running subagents and shells in Session Chat.\n## Public API\n`pill` (label, needsInput, accessibilityLabel), `compact`, `action`.\n## Behavior\nRunning shows a spinner. When a subagent waits on a permission or question the pill turns amber with a pulsing dot and a 1pt ring. Tap opens the background work panel.",
    dictation: "## Intent\nPrint dictation: the Session Composer's takeover while the user speaks, then the review of what was said.\n## Public API\n`state` (phase, recordings, selection, live take, language, download progress), elapsed time on Android, and one action per control: cancel, done, discard, clear, select, record more, re-record, delete, insert, and recovery.\n## Behavior\n- Recording shows a square mark, the phase, a clock, and a halftone dot field that grows with the voice. Under Reduce Motion the field holds one frame and changes size in coarse steps; this page shows that frame.\n- Earlier recordings read as weak text, finished words as strong, words still being heard as base.\n- Done waits for the final text (Transcribing), then the field folds into a small mark and the card is in review.\n- In Session Chat, Send sits beside Done and Insert (Send all for several recordings). From recording it waits for the final text, then sends; Review instead turns the wait into a review. A changed word or a transcription that stopped early opens the review with a warning and sends nothing.\n- In review every recording is highlighted. Tapping one selects it: Delete replaces Clear, Re-record replaces only that one, and the primary reads Insert all.\n- Unavailable reasons replace the print with copy and one recovery. iOS stacks Cancel and the recovery; Android keeps the one-row actions.",
    speech: "## Intent\nThe one card that downloads an on-device speech model, shows its progress, and offers Try it. It sits under I speak in Settings and, docked, stands in for the composer on first use.\n## Public API\n`card` (offer, downloading, waiting for Wi-Fi, setting up on iOS, failed, ready, no model), `docked`, and one action per button.\n## Behavior\n- Docked adds Not now, Speech models, and Hide. Hide tucks a running or failed download into a floating pill.\n- The pill counts up on a progress ring, turns to Download interrupted on failure, and says when the model is ready.\n- Try it opens the dictation card with a tag naming the model; its primary returns to the models.",
    list: "## Intent\nCross-project sessions with status and relative time, over the Session List Dock.\n## Public API\nSessions, project tabs, the selected scope, `rowStyle` (compact, classic) and a mode: time ladder, Recents, or All sessions.\n## Behavior\n- Time ladder: Recent, then days and weeks. Needs input sorts first in Recent.\n- Recents: only Recent, with its window beside the title, then a row to All sessions. When that row would sit behind the dock, the header links there instead.\n- An empty Recents says why: Nothing in the last 24 hours, with a few Earlier rows, or All clear after the user hid every row.\n- All sessions: days and weeks, no dock. An eye-off mark before the time means the session is hidden from Recents.\n- Swipe a Recent row to hide it. On an unread finished row a short swipe marks it read, and passing half the row switches to Hide. Running and Needs input rows give up to 80 and name why.",
    drop: "## Intent\nDrag-over state for a drop target that covers a whole screen.\n## Public API\n`variant` (accept, reject), `title`, `subtitle`, `previews` (first four shown).\n## Behavior\nContent dims at 0.32 black. A centered dashed card, at most 420 wide, says what a drop would do.",
    skeleton: "## Intent\nLoading placeholder shaped like session rows.\n## Public API\n`rowCount` (default 6), `accent`, `caption`.\n## Behavior\nRows fade down the list by 0.12 per row to a 0.2 floor. One shared 1.4 s shimmer runs across rows and stays static under Reduce Motion.",
  };

  const SAMPLES = [["Recording, quiet", "recordingQuiet"], ["Recording, loud", "recordingLoud"], ["Recording, no text yet", "recordingNoText"], ["Draft, no text yet", "draftNoText"], ["Draft, recording", "draftRecording"], ["Draft, review", "draftReview"], ["Re-recording", "rerecording"], ["Transcribing", "transcribing"], ["Review, 1", "reviewOne"], ["Review, 4", "reviewFour"], ["Review, many", "reviewMany"], ["Selected", "selected"], ["Permission denied", "permissionDenied"], ["Model not installed", "modelNotInstalled"], ["Downloading", "modelDownloading"], ["Download starting", "modelDownloadStarting"], ["Queued (Android)", "modelDownloadQueued"], ["Download failed", "modelDownloadFailed"], ["Recognizer error", "recognizerError"]];
  const composerStyleBase = { backdrop: true };
  Kit.define([
    { id: "session-composer", doc: "session-chat-composer", align: "stretch", dock: true,
      params: [sel("scenario", Object.keys(SCENARIOS)), sel("style", ["outlineFade", "docked"]), bool("dictation", false, "dictation button"), sel("modelProgress", ["0", "0.42", "0.8"], "0", "speech model download"), bool("interrupt", false, "interrupt hint"), bool("backdrop", false, "timeline backdrop"), bool("away", false, "away from end")],
      states: [["Empty", { scenario: "empty" }], ["Prompt", { scenario: "prompt" }], ["Mentions", { scenario: "mentions" }], ["Active", { scenario: "active" }], ["Attachments", { scenario: "attachments" }], ["Revert", { scenario: "revert" }], ["Shell", { scenario: "shell" }], ["/btw", { scenario: "sideQuestion" }], ["Hint (Android)", { scenario: "commandHint" }], ["Limit", { scenario: "limitNote" }], ["Child", { scenario: "childLockout" }], ["Dictation button", { scenario: "empty", dictation: true }], ["Mic, model 42%", { scenario: "empty", dictation: true, modelProgress: "0.42" }], ["Interrupt hint", { scenario: "active", interrupt: true }], ["Docked permission", { scenario: "permission", style: "docked" }], ["Docked child lockout", { scenario: "childLockout", style: "docked" }], ["Permission", { scenario: "permission" }], ["Edit", { scenario: "permissionEdit" }], ["Deny note", { scenario: "permissionNote" }], ["Queued", { scenario: "queued" }], ["Subagent", { scenario: "subagentPermission" }], ["Submitting", { scenario: "submitting" }], ["Error", { scenario: "error" }], ["Question", { scenario: "question" }], ["Wizard", { scenario: "questionWizard" }], ["Wizard last", { scenario: "questionWizardLast" }], ["Multi-select", { scenario: "multiSelect" }], ["Up to 2", { scenario: "multiSelectBounded" }], ["Custom", { scenario: "custom" }], ["Q Submit", { scenario: "questionSubmitting" }], ["Q Error", { scenario: "questionError" }], ["Q Subagent", { scenario: "subagentQuestion" }], ["Docked", { style: "docked", scenario: "prompt" }]],
      sheet: [
        { title: "Composer style", kind: "stack", base: composerStyleBase, items: [["Outline fade, at end", { scenario: "prompt" }], ["Outline fade, scrolled away", { scenario: "prompt", away: true }], ["Docked", { scenario: "prompt", style: "docked" }], ["Docked, permission edge", { scenario: "permission", style: "docked" }]] },
        { title: "Prompt", kind: "stack", items: [["Empty", { scenario: "empty" }], ["Populated", { scenario: "prompt" }], ["Mentions", { scenario: "mentions" }], ["Active, stop available", { scenario: "active" }], ["Dictation button", { scenario: "empty", dictation: true }], ["Mic, model downloading", { scenario: "empty", dictation: true, modelProgress: "0.42" }], ["Interrupt hint", { scenario: "active", interrupt: true }], ["Attachments", { scenario: "attachments" }], ["Pending revert", { scenario: "revert" }], ["Shell", { scenario: "shell" }], ["/btw side question", { scenario: "sideQuestion" }], ["Argument hint (Android)", { scenario: "commandHint" }], ["Over limit", { scenario: "limitNote" }]] },
        { title: "Permission", kind: "stack", items: [["Pending", { scenario: "permission" }], ["Edit with diff counts", { scenario: "permissionEdit" }], ["Deny with a note", { scenario: "permissionNote" }], ["Queued", { scenario: "queued" }], ["From a subagent", { scenario: "subagentPermission" }], ["Submitting", { scenario: "submitting" }], ["Response error", { scenario: "error" }]] },
        { title: "Question", kind: "stack", items: [["Single select", { scenario: "question" }], ["Wizard, first step", { scenario: "questionWizard" }], ["Wizard, last step", { scenario: "questionWizardLast" }], ["Multi-select", { scenario: "multiSelect" }], ["Multi-select, up to 2", { scenario: "multiSelectBounded" }], ["Custom answer", { scenario: "custom" }], ["Submitting", { scenario: "questionSubmitting" }], ["Response error", { scenario: "questionError" }], ["From a subagent", { scenario: "subagentQuestion" }]] },
        { title: "Child lockout", kind: "stack", items: [["Outline fade", { scenario: "childLockout" }], ["Docked", { scenario: "childLockout", style: "docked" }]] },
      ],
      tokens: [["sessionComposer.cornerRadius", 26], ["sessionComposer.docked.topCornerRadius", 22], ["sessionComposer.screenPaddingHorizontal", 12], ["sessionComposer.screenPaddingBottom", 4], ["sessionComposer.contentPadding", 12], ["sessionComposer.primaryContentInset", 4], ["sessionComposer.rowSpacing", 10], ["sessionComposer.actionSpacing", 8], ["sessionComposer.outlineWidth", 1], ["sessionComposer.edge", "surface-raised-base → text-strong 12%"], ["sessionComposer.micRing", "40 box, stroke 2, text-strong"], ["sessionComposer.scrim.opacity", 0.7], ["sessionComposer.fade.resting", 16], ["sessionComposer.fade.scrolled", 46], ["sessionComposer.docked.shadowHeight", 14], ["sessionComposer.docked.shadowOpacity", 0.1], ["sessionComposer.backCta.height", 52]],
      source: { ios: "Components/Input/OpenCodeSessionComposer.swift", android: "ui/components/input/OpenCodeSessionComposer.kt" },
      render: live(composer),
      mount: (stage) => {
        stage.querySelectorAll(".sc-split-host").forEach((host) => {
          if (host.dataset.bound) return; host.dataset.bound = "1";
          const toggle = [...host.querySelectorAll(".sc-split button")].pop(), menu = host.querySelector(".sc-menu");
          toggle?.addEventListener("click", (e) => { e.stopPropagation(); menu.hidden = !menu.hidden; });
          menu?.querySelectorAll("button").forEach((b) => b.addEventListener("click", () => { menu.hidden = true; }));
        });
        stage.querySelectorAll("[data-sc-opt]").forEach((el) => {
          if (el.dataset.bound) return; el.dataset.bound = "1";
          const paint = (node, on) => { node.classList.toggle("sel", on); const icon = node.querySelector(".c-li-deco"); if (icon) icon.innerHTML = I(radioIcon(on), 24); };
          el.addEventListener("click", () => {
            if (el.getAttribute("aria-disabled") === "true") return;
            const root = el.closest(".sc-options"), area = root.querySelector("textarea"), mode = el.dataset.scOpt, on = !el.classList.contains("sel");
            if (mode === "multi") return paint(el, on);
            root.querySelectorAll("[data-sc-opt]").forEach((n) => paint(n, false));
            if (mode === "custom") { paint(el, on); if (area) area.hidden = !on; } else { paint(el, true); if (area) area.hidden = true; }
          });
        });
      } },
    { id: "session-list", doc: "session-list", align: "stretch", cellHeight: 560, layout: "scroll",
      params: [sel("mode", ["ladder", "recents", "allSessions"]), sel("rowStyle", ["compact", "classic"]), sel("selected", ORDER), sel("state", ["default", "loading", "failed", "empty", "cleared", "quiet"]), sel("swipe", ["none", "read", "hide", "blocked"], "none", "swiped row"), sel("picker", ["none", "browse", "edit"], "none", "project picker")],
      states: [["Compact", {}], ["Classic", { rowStyle: "classic" }], ["Project filter", { selected: "mobile" }], ["Loading", { state: "loading", selected: "mobile" }], ["Load failed", { state: "failed", selected: "mobile" }], ["Empty", { state: "empty", selected: "mobile" }], ["Recents", { mode: "recents" }], ["Recents, one project", { mode: "recents", selected: "playground" }], ["Recents, all clear", { mode: "recents", state: "cleared" }], ["Recents, quiet", { mode: "recents", state: "quiet" }], ["All sessions", { mode: "allSessions" }], ["Swipe, mark as read", { mode: "recents", swipe: "read" }], ["Swipe, hide", { mode: "recents", swipe: "hide" }], ["Swipe, blocked", { mode: "recents", swipe: "blocked" }], ["Project picker", { picker: "browse" }], ["Project picker, edit", { picker: "edit" }]],
      tokens: [["listItem.compact.height", 66], ["listItem.compact.badge", 32], ["listItem.compact.lineSpacing", 5], ["listItem.compact.statusDot", 8], ["recents.window", "24h default"], ["swipe.threshold", 96], ["swipe.fullShare", "half the row"], ["swipe.blockedTravel", 80], ["swipe.labelFade", 48], ["swipe.fill", "surface-raised-base"], ["picker.worktreeIndent", 28], ["bottomFade.stops", "0 → 0.7 → 0.7"], ["bottomFade.overhang", 16], ["crossfade", "400 ms"]],
      spec: SPEC.list,
      source: { ios: "Components/List/SessionList.swift", android: "ui/components/list/SessionList.kt" },
      render: live(sessionList) },
    { id: "session-list-dock", doc: "session-list-dock", align: "stretch", dock: true,
      params: [sel("selected", ORDER), sel("project", ["many", "one", "none"]), sel("load", ["none", "loading", "slow", "failed"]), bool("error", false, "create error")],
      states: [["All projects", {}], ["Project", { selected: "mobile" }], ["One project", { project: "one" }], ["No projects", { project: "none" }], ["Loading", { selected: "api", load: "loading" }], ["Slow", { selected: "api", load: "slow" }], ["Load failed", { selected: "api", load: "failed" }], ["Create error", { error: true }]],
      sheet: [{ title: "Scope", kind: "stack", items: [["All projects", {}], ["Selected project", { selected: "mobile" }], ["One project", { project: "one" }], ["No projects, actions only", { project: "none" }]] }, { title: "Scope load", kind: "stack", base: { selected: "api" }, items: [["Loading", { load: "loading" }], ["Slow", { load: "slow" }], ["Failed", { load: "failed" }]] }, { title: "Create error", kind: "stack", items: [["Error above scope", { error: true }]] }],
      tokens: [["dock.cornerRadius", 26], ["dock.edge", "surface-raised-base → text-strong 12%, 1 px"], ["scope.cornerRadius", 20], ["scope.minHeight", 44], ["scope.padding", "10, 8"], ["scope.mark", 32], ["cta.height", 52], ["cta.iconSize", 22], ["cta.gap", 8], ["paging.commit", "28 pt"], ["paging.switch", "450 ms"], ["paging.return", "180 ms"], ["control.wash", "iOS 0.06, Android 0.05"]],
      source: { ios: "Components/Chrome/OpenCodeSessionListDock.swift", android: "ui/components/chrome/OpenCodeSessionListDock.kt" },
      render: live(dock),
      mount: (stage) => stage.querySelectorAll("[data-sl-scope]").forEach((el) => {
        if (el.dataset.bound) return; el.dataset.bound = "1";
        let startX = null;
        el.addEventListener("pointerdown", (e) => { startX = e.clientX; el.setPointerCapture?.(e.pointerId); });
        el.addEventListener("pointermove", (e) => { if (startX == null) return; const d = e.clientX - startX; const v = Math.sign(d) * 52 * (1 - Math.exp(-Math.abs(d) / 70)); el.querySelector(".sl-id").style.transform = `translateX(${v}px)`; el.querySelector(".sl-mark").style.transform = `translateX(${v}px)`; });
        const end = () => { startX = null; for (const n of [el.querySelector(".sl-id"), el.querySelector(".sl-mark")]) { n.style.transition = "transform 180ms cubic-bezier(.45,0,.12,1)"; n.style.transform = ""; setTimeout(() => { n.style.transition = ""; }, 200); } };
        el.addEventListener("pointerup", end); el.addEventListener("pointercancel", end);
      }) },
    { id: "session-list-skeleton", align: "stretch",
      params: [sel("mode", ["list", "row"]), sel("rows", ["6", "3"]), sel("accent", ["cyan", "violet", "neutral"]), bool("slow", false, "slow caption")],
      states: [["List", {}], ["Row", { mode: "row", accent: "violet" }], ["3 rows", { rows: "3" }], ["Neutral", { accent: "neutral" }], ["Slow caption", { slow: true, rows: "3" }]],
      sheet: [{ title: "Row", kind: "stack", items: [["Accent", { mode: "row", accent: "violet" }], ["Neutral", { mode: "row", accent: "neutral" }]] }, { title: "List", kind: "stack", items: [["3 rows, slow caption", { rows: "3", slow: true }], ["6 rows", {}]] }],
      tokens: [["skeleton.avatar", 32], ["skeleton.title", 13], ["skeleton.subtitle", 10], ["skeleton.pill", "44 × 18"], ["skeleton.rowFadeStep", 0.12], ["skeleton.minRowOpacity", 0.2], ["skeleton.shimmerCycle", "1.4 s"], ["skeleton.shimmerHalfWidth", 0.35]],
      spec: SPEC.skeleton, source: { ios: "Components/List/OpenCodeSessionListSkeleton.swift", android: "ui/components/list/OpenCodeSessionListSkeleton.kt" },
      render: skeleton },
    { id: "session-status-bar", doc: "session-status-bar", align: "stretch",
      params: [sel("usage", ["0%", "50%", "70%", "85%", "unavailable"], "50%")],
      states: [["0%", { usage: "0%" }], ["50%", { usage: "50%" }], ["70% warning", { usage: "70%" }], ["85% error", { usage: "85%" }], ["Unavailable", { usage: "unavailable" }]],
      sheet: [{ title: "Context usage", kind: "stack", items: [["0%", { usage: "0%" }], ["50%", { usage: "50%" }], ["70%, warning", { usage: "70%" }], ["85%, error", { usage: "85%" }], ["Unavailable", { usage: "unavailable" }]] }],
      tokens: [["statusBar.height", 36], ["statusBar.paddingHorizontal", 16], ["statusBar.touchSize", 22], ["statusBar.ringSize", 14], ["statusBar.ringStroke", 1.5], ["threshold.warning", 0.7], ["threshold.error", 0.85]],
      source: { ios: "Components/Chrome/OpenCodeSessionStatusBar.swift", android: "ui/components/chrome/OpenCodeSessionStatusBar.kt" }, render: statusBar },
    { id: "session-branch-pill", align: "stretch", pad: true,
      params: [sel("sample", Object.keys(BRANCHES)), bool("open", false, "popover open")],
      states: [["Changes", {}], ["No changes", { sample: "noChanges" }], ["Worktree", { sample: "worktree" }], ["Many files", { sample: "manyFiles" }], ["Popover", { open: true }]],
      sheet: [{ title: "Pill", kind: "flow", items: Object.keys(BRANCHES).map((sample) => ["", { sample }]) }, { title: "Popover", kind: "stack", inset: true, base: { open: true }, items: [["Changes", {}], ["No changes", { sample: "noChanges" }], ["Worktree", { sample: "worktree" }], ["Many files, long name", { sample: "manyFiles" }]] }],
      tokens: [["pill.minHeight", 36], ["pill.paddingHorizontal", 14], ["pill.iconSize", 16], ["pill.iconSpacing", 6], ["popover.width", 320], ["popover.paddingHorizontal", 16], ["popover.sectionPaddingVertical", 12], ["popover.fileRowSpacing", 8], ["popover.topFiles", 3], ["popover.actionHeight", "iOS 44, Android 48"]],
      spec: SPEC.branch, source: { ios: "Components/Chat/OpenCodeSessionBranchPill.swift", android: "ui/components/chat/OpenCodeSessionBranchPill.kt" },
      render: live((p) => { const b = BRANCHES[p.sample]; return p.open ? popover(b) : `<span class="sb-host">${branchPill(b)}<span class="sb-float" hidden>${popover(b)}</span></span>`; }),
      mount: (stage) => stage.querySelectorAll(".sb-host").forEach((host) => {
        if (host.dataset.bound) return; host.dataset.bound = "1";
        const card = host.querySelector(".sb-float");
        host.firstElementChild?.addEventListener("click", () => { card.hidden = !card.hidden; });
        card?.querySelectorAll("button").forEach((b) => b.addEventListener("click", () => { card.hidden = true; }));
      }) },
    { id: "session-todo-item", doc: "session-todo-item", align: "stretch",
      params: [sel("status", ["pending", "inProgress", "completed", "cancelled"], "inProgress"), text("content", "")],
      states: [["Pending", { status: "pending" }], ["In progress", { status: "inProgress" }], ["Completed", { status: "completed" }], ["Cancelled", { status: "cancelled" }], ["Long", { status: "inProgress", content: "Trace every caller of the session store and list the ones that still read the legacy cache before the migration runs" }]],
      sheet: [{ title: "Status", kind: "stack", items: [["Pending", { status: "pending" }], ["In progress", { status: "inProgress" }], ["Completed", { status: "completed" }], ["Cancelled", { status: "cancelled" }]] }, { title: "Wrapping", kind: "stack", items: [["Long content", { status: "inProgress", content: "Trace every caller of the session store and list the ones that still read the legacy cache before the migration runs" }]] }],
      tokens: [["todo.paddingHorizontal", 20], ["todo.paddingVertical", 10], ["todo.contentSpacing", 12], ["todo.mark", 18], ["todo.markRadius", 4], ["todo.markBorder", 1.5], ["todo.markFill", "text-interactive-base 0.15"], ["todo.icon", 12], ["todo.indeterminate", "8 × 2"], ["todo.pendingOpacity", 0.85]],
      source: { ios: "Components/Chat/OpenCodeSessionTodoItem.swift", android: "ui/components/chat/OpenCodeSessionTodoItem.kt" }, render: todo },
    { id: "background-work-pill", align: "center",
      params: [sel("work", Object.keys(WORK)), bool("compact")],
      states: [["Subagents", {}], ["Subagents + shells", { work: "mixed" }], ["Shells", { work: "shells" }], ["Needs input", { work: "one" }], ["Needs input + running", { work: "oneRunning" }], ["Several need input", { work: "many" }], ["Compact", { compact: true }], ["Compact, needs input", { work: "one", compact: true }]],
      sheet: [{ title: "Running", kind: "rows", items: [["Subagents", { work: "subagents" }], ["Both", { work: "mixed" }], ["Shells", { work: "shells" }]] }, { title: "Needs input", kind: "stack", inset: true, items: [["One waiting", { work: "one" }], ["Waiting, others running", { work: "oneRunning" }], ["Several waiting", { work: "many" }]] }, { title: "Compact", kind: "flow", base: { compact: true }, items: [["", { work: "subagents" }], ["", { work: "one" }]] }],
      tokens: [["pill.minHeight", 36], ["pill.paddingHorizontal", 14], ["pill.compactPaddingHorizontal", 10], ["pill.iconSize", 16], ["pill.iconSpacing", 6], ["pill.dot", 8], ["pill.ringWidth", 1], ["pulse", "0.8 s, 1 → 0.35"]],
      spec: SPEC.work, source: { ios: "UI/SessionChat/View/SessionChatSubagentsSheet.swift", android: "ui/sessionchat/view/SessionChatBackgroundWorkSheet.kt" }, render: live(workPill) },
    { id: "dictation-card", align: "stretch", pad: true,
      params: [sel("sample", SAMPLES.map(([, v]) => v)), sel("level", ["sample", "0", "0.25", "0.5", "0.75", "1"], "sample", "voice level")],
      states: SAMPLES.map(([name, sample]) => [name, { sample }]),
      sheet: [{ title: "Recording", kind: "stack", inset: true, items: SAMPLES.slice(0, 5).map(([name, sample]) => [name, { sample }]) }, { title: "Review", kind: "stack", inset: true, items: SAMPLES.slice(5, 9).map(([name, sample]) => [name, { sample }]) }, { title: "Unavailable", kind: "stack", inset: true, items: SAMPLES.slice(9).map(([name, sample]) => [name, { sample }]) }],
      tokens: [["field.height", 100], ["field.pitch", 5.25], ["field.rows", 19], ["field.dot", "radius up to 0.63 of the pitch"], ["header.rule", "recording 2, review 1"], ["header.mark", "recording 9 square, review 32 × 19"], ["transcript.type", "iOS title semibold, Android titleLarge bold"], ["transcript.maxHeight", "recording 215, review 286"], ["transcript.fade", "iOS 14, Android 18"], ["highlight", "text-strong 9%; selected text-strong fill"], ["action.height", 48], ["action.gap", 8]],
      spec: SPEC.dictation, source: { ios: "Components/Input/OpenCodeDictationCard.swift", android: "ui/components/input/OpenCodeDictationCard.kt" },
      render: live(dictation), mount: scrollDictation },
    { id: "speech-models", align: "stretch", pad: true,
      params: [sel("show", ["settings", "setup", "pills", "tryOut"]), sel("phase", ["offer", "downloading", "waiting", "settingUp", "failed", "ready", "untilReady", "gap"])],
      states: [["Offer", {}], ["Downloading", { phase: "downloading" }], ["Waiting for Wi-Fi", { phase: "waiting" }], ["Setting up (iOS)", { phase: "settingUp" }], ["Failed", { phase: "failed" }], ["Ready", { phase: "ready" }], ["Using until ready (Android)", { phase: "untilReady" }], ["No model", { phase: "gap" }], ["Setup card", { show: "setup" }], ["Setup, downloading", { show: "setup", phase: "downloading" }], ["Setup, failed", { show: "setup", phase: "failed" }], ["Pills", { show: "pills" }], ["Try it", { show: "tryOut" }]],
      sheet: [{ title: "Settings card", kind: "stack", inset: true, items: [["Offer", {}], ["Downloading", { phase: "downloading" }], ["Waiting for Wi-Fi", { phase: "waiting" }], ["Setting up (iOS)", { phase: "settingUp" }], ["Failed", { phase: "failed" }], ["Ready", { phase: "ready" }], ["Using until ready (Android)", { phase: "untilReady" }], ["No model for the language", { phase: "gap" }]] }, { title: "Composer setup card", kind: "stack", inset: true, base: { show: "setup" }, items: [["Offer", {}], ["Downloading", { phase: "downloading" }], ["Waiting for Wi-Fi", { phase: "waiting" }], ["Failed", { phase: "failed" }], ["No model for the language", { phase: "gap" }]] }, { title: "Composer pills", kind: "stack", inset: true, items: [["", { show: "pills" }]] }, { title: "Try it", kind: "stack", inset: true, items: [["Dictation card with the model's tag", { show: "tryOut" }]] }],
      tokens: [["card", "List Item, mic icon, footer"], ["footer.spacing", 8], ["progress.height", 4], ["progress.fill", "text-strong on border-weak-base"], ["setup.surface (iOS)", "surface-raised-base, radius 24 in the gallery"], ["notice", "Inline Notice banner"], ["pill", "Floating Pill, progress ring"]],
      spec: SPEC.speech, source: { ios: "UI/Settings/SpeechModels/SpeechModelCardView.swift", android: "ui/settings/speechmodels/SpeechModelsCardView.kt" },
      render: live(speechModels) },
    { id: "drop-overlay", align: "stretch", overlay: true, cellHeight: 320,
      params: [sel("variant", Object.keys(DROPS))],
      states: [["Accept, images", { variant: "images" }], ["Accept, mixed", { variant: "mixed" }], ["Reject", { variant: "reject" }]],
      tokens: [["dropOverlay.scrim", "black 0.32"], ["dropOverlay.cornerRadius", 22], ["dropOverlay.maxWidth", 420], ["dropOverlay.screenInset", 32], ["dropOverlay.padding", "24, 28"], ["dropOverlay.spacing", 10], ["dropOverlay.dash", "2 wide, 8 on, 6 off"], ["dropOverlay.preview", 44], ["dropOverlay.maxPreviews", 4]],
      spec: SPEC.drop, source: { ios: "Components/Feedback/OpenCodeDropOverlay.swift", android: "ui/components/feedback/OpenCodeDropOverlay.kt" }, render: drop },
  ]);
})();
