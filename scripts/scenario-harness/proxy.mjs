// Fault proxy in front of `opencode serve`. The apps connect here; the harness
// observer connects to opencode directly. Faults act on what the apps see:
// dropping or stalling SSE streams, rejecting auth, refusing connections, and
// adding latency (REST and SSE separately), delaying a stream's first frame.
// Every app request is logged for the web UI and counted by route class.

import http from "node:http";
import { createRequestStats } from "./request-stats.mjs";

const EVENT_PATHS = new Set(["/global/event", "/event", "/api/event"]);
// Health probes stay reachable during the all-requests 401 fault, on both protocols.
const HEALTH_PATHS = new Set(["/global/health", "/api/health", "/api/info"]);

// Stream match: substring of the decoded path + query (plus the x-opencode-directory header),
// or a regular expression written as "re:<pattern>". Example: "acme-ledger", "/api/event", "re:^/event\\?".
export function streamMatcher(pattern) {
  if (!pattern) return null;
  if (pattern.startsWith("re:")) {
    const re = new RegExp(pattern.slice(3));
    return (key) => re.test(key);
  }
  return (key) => key.includes(pattern);
}

function matchKey(url, req) {
  let key = url.pathname + url.search;
  try {
    key = decodeURIComponent(key);
  } catch {
    // keep raw
  }
  const dir = req.headers["x-opencode-directory"];
  return dir ? `${key} [dir ${decodeURIComponent(String(dir))}]` : key;
}

const NO_FAULTS = {
  restLatencyMs: 0,
  sseLatencyMs: 0,
  rejectAuthUntil: 0,
  rejectSseAuthUntil: 0,
  offlineUntil: 0,
  stall: false,
  stallMatch: null,
  stallStreamIds: [],
  sseFirstFrameDelayMs: 0,
  sseFirstFrameMatch: null,
  heartbeatOnly: false,
  coldVcs: 0,
};

export function createProxy({ getUpstream, emit, baseline = {} }) {
  const streams = new Set(); // { req, res, upstream, path, key, startedAt, id, firstFrameAt }
  const stats = createRequestStats();
  // Startup faults (CLI flags); clearFaults() returns to these unless told to drop them.
  let baselineFaults = { ...baseline };
  let faults = { ...NO_FAULTS };
  // Event-stream connection attempts, to see how hard an app retries during a fault.
  let sseAttempts = 0;
  let seq = 0;

  function faultState() {
    const now = Date.now();
    return {
      latencyMs: faults.restLatencyMs === faults.sseLatencyMs ? faults.restLatencyMs : null,
      restLatencyMs: faults.restLatencyMs,
      sseLatencyMs: faults.sseLatencyMs,
      sseFirstFrameDelayMs: faults.sseFirstFrameDelayMs,
      sseFirstFrameMatch: faults.sseFirstFrameMatch,
      stallMatch: faults.stallMatch,
      stallStreamIds: faults.stallStreamIds,
      baseline: baselineFaults,
      rejectAuthFor: Math.max(0, faults.rejectAuthUntil - now),
      rejectSseAuthFor: Math.max(0, faults.rejectSseAuthUntil - now),
      sseAttempts,
      offlineFor: Math.max(0, faults.offlineUntil - now),
      stall: faults.stall,
      heartbeatOnly: faults.heartbeatOnly,
      coldVcs: faults.coldVcs,
      streams: [...streams].map((s) => ({ id: s.id, path: s.path, ageMs: now - s.startedAt, firstFrameMs: s.firstFrameAt ? s.firstFrameAt - s.startedAt : null, stalled: isStalled(s), ua: s.ua })),
    };
  }
  const changed = () => emit("proxy.state", faultState());
  const isStalled = (entry) => faults.stall || faults.stallStreamIds.includes(entry.id) || Boolean(streamMatcher(faults.stallMatch)?.(entry.key));

  const server = http.createServer(async (req, res) => {
    const id = ++seq;
    const startedAt = Date.now();
    const url = new URL(req.url, "http://proxy");
    const isEvent = req.method === "GET" && EVENT_PATHS.has(url.pathname);
    const ua = String(req.headers["user-agent"] ?? "").slice(0, 60);
    const key = matchKey(url, req);
    const record = stats.start({ id, method: req.method, url, headers: req.headers, at: startedAt });
    const routeClass = record.routeClass;
    // Which credentials the app sent (user name only), to tell missing auth from a wrong password.
    const authHeader = String(req.headers.authorization ?? "");
    const auth = authHeader.startsWith("Basic ")
      ? `basic:${Buffer.from(authHeader.slice(6), "base64").toString().split(":")[0]}`
      : authHeader ? authHeader.split(" ")[0].toLowerCase() : "none";
    if (Date.now() < faults.offlineUntil) {
      req.socket.destroy();
      stats.finish(record, { status: "refused" });
      emit("app.request", { id, method: req.method, path: url.pathname, status: "refused (offline fault)", ua, routeClass });
      return;
    }
    if (isEvent) sseAttempts += 1;
    const latencyMs = isEvent ? faults.sseLatencyMs : faults.restLatencyMs;
    if (latencyMs > 0) await new Promise((resolve) => setTimeout(resolve, latencyMs));
    const sseAuthFault = isEvent && Date.now() < faults.rejectSseAuthUntil;
    if ((Date.now() < faults.rejectAuthUntil && !HEALTH_PATHS.has(url.pathname)) || sseAuthFault) {
      res.writeHead(401, { "content-type": "application/json", "www-authenticate": 'Basic realm="opencode"' });
      res.end(JSON.stringify({ error: "Unauthorized (harness fault)" }));
      stats.finish(record, { status: 401 });
      emit("app.request", { id, method: req.method, path: url.pathname + url.search, status: 401, ms: Date.now() - startedAt, ua, fault: true, routeClass });
      return;
    }
    // The answer a v2 server gives while it is still detecting a project's VCS (no provider, empty branch).
    if (faults.coldVcs > 0 && req.method === "GET" && url.pathname === "/api/vcs") {
      faults.coldVcs -= 1;
      changed();
      const directory = url.searchParams.get("location[directory]") ?? "";
      res.writeHead(200, { "content-type": "application/json" });
      res.end(JSON.stringify({ location: { directory }, data: { branch: {} } }));
      stats.finish(record, { status: 200 });
      emit("app.request", { id, method: req.method, path: url.pathname + url.search, status: 200, ms: 0, ua, auth, fault: "cold vcs", routeClass });
      return;
    }
    const upstream = getUpstream();
    if (!upstream) {
      res.writeHead(503, { "content-type": "application/json" });
      res.end(JSON.stringify({ error: "harness: opencode is not running" }));
      stats.finish(record, { status: 503 });
      return;
    }
    const headers = { ...req.headers, host: `127.0.0.1:${upstream.port}` };
    const proxied = http.request(
      { host: "127.0.0.1", port: upstream.port, method: req.method, path: req.url, headers },
      (up) => {
        res.writeHead(up.statusCode ?? 502, up.headers);
        if (isEvent && up.statusCode === 200) {
          const entry = { id, req, res, upstream: up, path: url.pathname + url.search, key, startedAt, ua, firstFrameAt: null };
          streams.add(entry);
          stats.streamOpened(record, Date.now());
          changed();
          emit("app.request", { id, method: req.method, path: url.pathname + url.search, status: "sse open", ua, routeClass });
          // First-frame delay: headers go out now, data is held until the delay passes.
          const delayMatch = streamMatcher(faults.sseFirstFrameMatch);
          const holdMs = faults.sseFirstFrameDelayMs > 0 && (!delayMatch || delayMatch(key)) ? faults.sseFirstFrameDelayMs : 0;
          let held = holdMs > 0 ? [] : null;
          const forward = (data) => {
            if (isStalled(entry)) return;
            if (faults.heartbeatOnly) {
              const text = data.toString();
              if (!/heartbeat|server\.connected/.test(text)) return;
            }
            if (!entry.firstFrameAt) {
              entry.firstFrameAt = Date.now();
              stats.streamFirstFrame(record, entry.firstFrameAt);
              emit("app.request", { id, method: req.method, path: url.pathname + url.search, status: "sse first frame", ms: entry.firstFrameAt - startedAt, ua, routeClass, ...(holdMs ? { fault: `first frame +${holdMs}ms` } : {}) });
            }
            res.write(data);
          };
          if (held) {
            const timer = setTimeout(() => {
              const pending = held;
              held = null;
              for (const data of pending) forward(data);
            }, holdMs);
            res.on("close", () => clearTimeout(timer));
          }
          up.on("data", (data) => {
            if (held) held.push(data);
            else forward(data);
          });
          const close = () => {
            if (!streams.has(entry)) return;
            streams.delete(entry);
            stats.finish(record, { status: "sse closed" });
            changed();
            emit("app.request", { id, method: req.method, path: url.pathname, status: "sse closed", ms: Date.now() - startedAt, ua, routeClass });
          };
          up.on("end", () => {
            res.end();
            close();
          });
          up.on("error", close);
          res.on("close", () => {
            up.destroy();
            close();
          });
          return;
        }
        up.once("data", () => stats.firstByte(record, Date.now()));
        up.pipe(res);
        up.on("end", () => {
          stats.finish(record, { status: up.statusCode });
          emit("app.request", { id, method: req.method, path: url.pathname + url.search, status: up.statusCode, ms: Date.now() - startedAt, ua, auth, routeClass });
        });
      },
    );
    proxied.on("error", (error) => {
      if (!res.headersSent) res.writeHead(502, { "content-type": "application/json" });
      res.end(JSON.stringify({ error: `harness proxy: ${error.message}` }));
      stats.finish(record, { status: 502 });
      emit("app.request", { id, method: req.method, path: url.pathname, status: 502, ua, routeClass });
    });
    req.pipe(proxied);
  });

  // WebSocket upgrades (PTY) pass straight through.
  server.on("upgrade", (req, socket, head) => {
    const upstream = getUpstream();
    if (!upstream) return socket.destroy();
    const proxied = http.request({ host: "127.0.0.1", port: upstream.port, method: req.method, path: req.url, headers: req.headers });
    proxied.on("upgrade", (res, upSocket, upHead) => {
      socket.write(
        `HTTP/1.1 101 Switching Protocols\r\n${Object.entries(res.headers)
          .map(([k, v]) => `${k}: ${v}`)
          .join("\r\n")}\r\n\r\n`,
      );
      if (upHead?.length) socket.write(upHead);
      if (head?.length) upSocket.write(head);
      upSocket.pipe(socket).pipe(upSocket);
    });
    proxied.on("error", () => socket.destroy());
    proxied.end();
  });

  const api = {
    listen: (port, host) => new Promise((resolve) => server.listen(port, host, resolve)),
    close: () => new Promise((resolve) => server.close(resolve)),
    state: faultState,
    requests: (options) => stats.summary(options),
    resetRequests: () => stats.reset(),
    resetCounters() {
      sseAttempts = 0;
      changed();
    },
    dropStreams() {
      for (const entry of [...streams]) {
        entry.upstream.destroy();
        entry.res.destroy();
      }
      changed();
    },
    setFaults(next) {
      const now = Date.now();
      const ms = (value) => Math.max(0, Number(value) || 0);
      // latencyMs sets both; restLatencyMs / sseLatencyMs override one side.
      if (next.latencyMs !== undefined) faults.restLatencyMs = faults.sseLatencyMs = ms(next.latencyMs);
      if (next.restLatencyMs !== undefined) faults.restLatencyMs = ms(next.restLatencyMs);
      if (next.sseLatencyMs !== undefined) faults.sseLatencyMs = ms(next.sseLatencyMs);
      if (next.sseFirstFrameDelayMs !== undefined) faults.sseFirstFrameDelayMs = ms(next.sseFirstFrameDelayMs);
      if (next.sseFirstFrameMatch !== undefined) {
        streamMatcher(next.sseFirstFrameMatch || null);
        faults.sseFirstFrameMatch = next.sseFirstFrameMatch || null;
      }
      if (next.stallMatch !== undefined) {
        streamMatcher(next.stallMatch || null);
        faults.stallMatch = next.stallMatch || null;
      }
      if (next.stallStreamId !== undefined) {
        const id = Number(next.stallStreamId);
        if (!faults.stallStreamIds.includes(id)) faults.stallStreamIds = [...faults.stallStreamIds, id];
      }
      if (next.unstallStreamId !== undefined) faults.stallStreamIds = faults.stallStreamIds.filter((id) => id !== Number(next.unstallStreamId));
      if (next.rejectAuthMs !== undefined) faults.rejectAuthUntil = now + Math.max(0, Number(next.rejectAuthMs) || 0);
      if (next.rejectSseAuthMs !== undefined) {
        faults.rejectSseAuthUntil = now + Math.max(0, Number(next.rejectSseAuthMs) || 0);
        if (next.rejectSseAuthMs > 0) api.dropStreams();
      }
      if (next.offlineMs !== undefined) {
        faults.offlineUntil = now + Math.max(0, Number(next.offlineMs) || 0);
        if (next.offlineMs > 0) api.dropStreams();
      }
      if (next.stall !== undefined) faults.stall = Boolean(next.stall);
      if (next.heartbeatOnly !== undefined) faults.heartbeatOnly = Boolean(next.heartbeatOnly);
      if (next.coldVcs !== undefined) faults.coldVcs = Math.max(0, Number(next.coldVcs) || 0);
      changed();
    },
    // Back to the startup faults; {baseline: true} also drops those.
    clearFaults({ baseline = false } = {}) {
      if (baseline) baselineFaults = {};
      faults = { ...NO_FAULTS, stallStreamIds: [] };
      api.setFaults(baselineFaults);
    },
  };
  return api;
}
