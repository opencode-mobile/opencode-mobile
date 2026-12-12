// App request counts and timings by route class, since the last reset. The
// proxy records every app request here; GET /harness/history/requests and
// sync-bench.mjs read the summary to compare builds without app changes.

export const ROUTE_CLASSES = ["location", "list", "active", "status", "message", "inbox", "event", "other"];

const EVENT_PATHS = new Set(["/global/event", "/event", "/api/event"]);
const MAX_RECORDS = 5000;

// Classes cover reads on both protocols; writes (create, prompt, reply, ...) are "other".
export function routeClass(method, pathname) {
  if (method === "GET" && EVENT_PATHS.has(pathname)) return "event";
  if (method !== "GET") return "other";
  if (pathname === "/api/location" || pathname === "/path" || pathname === "/project/current") return "location";
  if (pathname === "/session" || pathname === "/api/session") return "list";
  if (pathname === "/api/session/active") return "active";
  if (pathname === "/session/status" || pathname === "/api/session/status") return "status";
  if (/^\/(api\/)?session\/[^/]+\/message(\/[^/]+)?$/.test(pathname)) return "message";
  if (/^\/api\/session\/[^/]+\/inbox(\/.*)?$/.test(pathname)) return "inbox";
  return "other";
}

// The directory a request is scoped to: v1 ?directory= or header, v2 ?directory= or ?location[directory]=.
export function requestDirectory(url, headers) {
  const header = headers["x-opencode-directory"];
  const value = url.searchParams.get("directory") ?? url.searchParams.get("location[directory]") ?? (header ? String(header) : null);
  if (!value) return null;
  try {
    return decodeURIComponent(value);
  } catch {
    return value;
  }
}

export function createRequestStats({ now = () => Date.now() } = {}) {
  let resetAt = now();
  let records = [];
  let dropped = 0;
  let counts = Object.fromEntries(ROUTE_CLASSES.map((name) => [name, 0]));

  return {
    start({ id, method, url, headers, at }) {
      const cls = routeClass(method, url.pathname);
      const record = {
        id,
        method,
        path: cls === "event" ? url.pathname + url.search : url.pathname,
        routeClass: cls,
        directory: requestDirectory(url, headers),
        startedAt: at,
        firstByteAt: null,
        endedAt: null,
        status: null,
        sseOpenAt: null,
        firstFrameAt: null,
        epoch: resetAt,
      };
      counts[cls] += 1;
      records.push(record);
      if (records.length > MAX_RECORDS) {
        dropped += records.length - MAX_RECORDS;
        records = records.slice(-MAX_RECORDS);
      }
      return record;
    },
    firstByte(record, at) {
      record.firstByteAt ??= at;
    },
    finish(record, { status }) {
      if (record.endedAt) return;
      record.endedAt = now();
      record.status = status;
    },
    streamOpened(record, at) {
      record.sseOpenAt = at;
      record.status = "sse open";
    },
    streamFirstFrame(record, at) {
      record.firstFrameAt ??= at;
    },
    reset() {
      resetAt = now();
      records = [];
      dropped = 0;
      counts = Object.fromEntries(ROUTE_CLASSES.map((name) => [name, 0]));
      return { resetAt };
    },
    // Times are ms since the reset. {full: true} adds every request record.
    summary({ full = false } = {}) {
      const rel = (at) => (at == null ? null : at - resetAt);
      const live = records.filter((r) => r.epoch === resetAt);
      const classes = {};
      for (const name of ROUTE_CLASSES) {
        const own = live.filter((r) => r.routeClass === name);
        classes[name] = {
          count: counts[name],
          firstMs: rel(own[0]?.startedAt),
          lastMs: rel(own.at(-1)?.startedAt),
        };
      }
      // First successful session-list response per directory ("*" when the list was unscoped).
      const firstList = {};
      for (const r of live) {
        if (r.routeClass !== "list" || r.status !== 200) continue;
        const key = r.directory ?? "*";
        const at = rel(r.endedAt);
        if (firstList[key] === undefined || at < firstList[key].responseMs) firstList[key] = { requestMs: rel(r.startedAt), responseMs: at };
      }
      const streams = live
        .filter((r) => r.routeClass === "event")
        .map((r) => ({
          id: r.id,
          path: r.path,
          directory: r.directory,
          requestMs: rel(r.startedAt),
          openMs: rel(r.sseOpenAt),
          firstFrameMs: rel(r.firstFrameAt),
          closedMs: r.sseOpenAt ? rel(r.endedAt) : null,
          status: r.status,
        }));
      return {
        resetAt,
        elapsedMs: now() - resetAt,
        total: Object.values(counts).reduce((a, b) => a + b, 0),
        firstRequestMs: rel(live[0]?.startedAt),
        classes,
        firstList,
        streams,
        droppedRecords: dropped,
        ...(full
          ? {
              requests: live.map((r) => ({
                id: r.id,
                method: r.method,
                path: r.path,
                routeClass: r.routeClass,
                directory: r.directory,
                status: r.status,
                startMs: rel(r.startedAt),
                firstByteMs: rel(r.firstByteAt ?? r.firstFrameAt),
                endMs: rel(r.endedAt),
              })),
            }
          : {}),
      };
    },
  };
}
