#!/usr/bin/env node
// Builds the gallery data, then serves it locally and reloads the page when a source file changes.
import { execFileSync } from "node:child_process";
import { createReadStream, existsSync, readFileSync, statSync, watch } from "node:fs";
import { createServer } from "node:http";
import { dirname, extname, join, normalize, sep } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import { SPEC_PATH } from "./library/spec.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const root = join(here, "../..");
// Set by capture scripts: no rebuild and no live reload, so an edit elsewhere cannot disturb a capture.
const isStatic = process.env.GALLERY_STATIC === "1";
const port = Number(process.env.PORT ?? 4600);
const types = { ".html": "text/html", ".js": "text/javascript", ".css": "text/css", ".svg": "image/svg+xml", ".md": "text/markdown", ".png": "image/png", ".json": "application/json" };
const clients = new Set();
/** The code that builds the spec, read again when its file has changed: a server that keeps the old one sends new pages a spec without what they need. */
const builder = join(here, "library/spec.mjs");
const freshSpec = async () => (await import(`${pathToFileURL(builder)}?${statSync(builder).mtimeMs}`)).specScript(root);
const reloadScript = '<script>new EventSource("/__reload").onmessage = () => location.reload();</script>';

if (!isStatic) execFileSync(process.execPath, [join(here, "build.mjs")], { stdio: "inherit" });

let timer;
const reload = (_event, file) => {
  if (!file || file === "data.js" || file.startsWith(`assets${sep}`) || file.startsWith(`captures${sep}`)) return;
  clearTimeout(timer);
  timer = setTimeout(() => { for (const client of clients) client.write("data: reload\n\n"); }, 80);
};
if (!isStatic) for (const folder of [here, join(root, "shared/design-system")]) watch(folder, { recursive: true }, reload);

createServer(async (req, res) => {
  let path;
  try { path = decodeURIComponent(new URL(req.url, "http://localhost").pathname); } catch { res.writeHead(400); res.end(); return; }
  if (path === "/__reload") {
    res.writeHead(200, { "content-type": "text/event-stream", "cache-control": "no-cache" });
    clients.add(res);
    req.on("close", () => clients.delete(res));
    return;
  }
  if (path === "/library") { res.writeHead(302, { location: "/library/" }); res.end(); return; }
  if (path === `/${SPEC_PATH}`) {
    // Built on every request, so an edit to the spec shows without a rebuild or a restart.
    try { const script = await freshSpec(); res.writeHead(200, { "content-type": "text/javascript", "cache-control": "no-store" }); res.end(script); } catch (error) { console.error(error.message); res.writeHead(500); res.end(); }
    return;
  }
  const file = normalize(join(here, path.endsWith("/") ? `${path}index.html` : path));
  if (!file.startsWith(here + sep) || !existsSync(file) || statSync(file).isDirectory()) { res.writeHead(404); res.end(); return; }
  res.writeHead(200, { "content-type": types[extname(file)] ?? "application/octet-stream", "cache-control": "no-store" });
  if (!isStatic && file.endsWith(`${sep}index.html`)) res.end(readFileSync(file, "utf8").replace("</body>", `${reloadScript}</body>`));
  else createReadStream(file).pipe(res);
}).listen(port, "127.0.0.1", () => console.log(`Component gallery: http://127.0.0.1:${port}/`));
