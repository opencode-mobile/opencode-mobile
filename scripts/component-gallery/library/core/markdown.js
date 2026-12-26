// Reads the Markdown subset of shared/design-system/README.md into the document Rendered Markdown draws. It follows
// shared/markdown-core (OpenCodeMarkdownParser) rule for rule and gives the same blocks under the same names, so an app hands over
// what that parser returns. A difference between the two is a bug here.
(() => {
  const HEADING = /^\s*(#{1,6})\s+(.+?)\s*#*\s*$/, BULLET = /^\s*[-*+]\s+(.+)$/, NUMBER = /^\s*(\d+)[.)]\s+(.+)$/, FENCE = /^\s*(```|~~~)\s*([^`]*)$/, RULE = /^\s*(-{3,}|\*{3,}|_{3,})\s*$/;
  const COLUMNS = /^\|?\s*:?-{3,}:?\s*(\|\s*:?-{3,}:?\s*)+\|?$/, COLUMNS_SO_FAR = /^\|(\s*:?-*:?\s*\|)*\s*:?-*:?\s*$/;
  const quoted = (line) => line.trimStart().startsWith(">");

  /** The address that starts at `at`, without the punctuation of the sentence round it. */
  function address(text, at) {
    if (at > 0 && /[\p{L}\p{Nd}/_-]/u.test(text[at - 1])) return undefined;
    const found = /^https?:\/\/[^\s`<>]*/i.exec(text.slice(at))?.[0].replace(/[.,;:!?)\]}>'"]+$/, "");
    return found && /:\/\/./.test(found) ? found : undefined;
  }

  function inlines(text) {
    const out = [];
    let plain = "", at = 0;
    const put = (node, to) => { if (plain) out.push({ type: "text", text: plain }); plain = ""; out.push(node); at = to; };
    /** `[words](address)` whose words start at `from`. */
    const link = (from) => { const mid = text.indexOf("](", from), end = mid < 0 ? -1 : text.indexOf(")", mid + 2); return end < 0 ? undefined : { words: text.slice(from, mid), destination: text.slice(mid + 2, end), end: end + 1 }; };
    while (at < text.length) {
      const c = text[at], two = text.slice(at, at + 2);
      if (text.startsWith("  \n", at)) { put({ type: "hardBreak" }, at + 3); continue; }
      if (c === "\n") { put({ type: "softBreak" }, at + 1); continue; }
      if (c === "`") {
        const end = text.indexOf("`", at + 1);
        if (end > 0) { put({ type: "code", code: text.slice(at + 1, end) }, end + 1); continue; }
      } else if (two === "![") {
        const image = link(at + 2);
        if (image) { put({ type: "imageAlt", alt: image.words }, image.end); continue; }
      } else if (/^<https?:\/\//i.test(text.slice(at, at + 9))) {
        const end = text.indexOf(">", at + 1);
        if (end > at + 1) { const destination = text.slice(at + 1, end); put({ type: "link", destination, children: [{ type: "text", text: destination }] }, end + 1); continue; }
      } else if (c === "[") {
        const to = link(at + 1);
        if (to) { put({ type: "link", destination: to.destination, children: inlines(to.words) }, to.end); continue; }
      } else if (/h/i.test(c) && address(text, at)) {
        const destination = address(text, at);
        put({ type: "link", destination, children: [{ type: "text", text: destination }] }, at + destination.length);
        continue;
      } else if (two === "**" || two === "__") {
        const end = text.indexOf(two, at + 2);
        if (end > at) { put({ type: "strong", children: inlines(text.slice(at + 2, end)) }, end + 2); continue; }
      } else if (c === "*" || c === "_") {
        const end = text.indexOf(c, at + 1);
        if (end > at + 1) { put({ type: "emphasis", children: inlines(text.slice(at + 1, end)) }, end + 1); continue; }
      }
      plain += c;
      at += 1;
    }
    if (plain) out.push({ type: "text", text: plain });
    return out;
  }

  const cells = (line) => line.trim().replace(/^\|+|\|+$/g, "").split("|").map((x) => x.trim());
  function startsTable(lines, i) {
    if (i + 1 >= lines.length) return false;
    const under = lines[i + 1].trim();
    // Text that is still arriving: the header shows as one as soon as the line under it begins.
    return (lines[i].includes("|") && COLUMNS.test(under)) || (i + 2 === lines.length && lines[i].trim().startsWith("|") && cells(lines[i]).some(Boolean) && COLUMNS_SO_FAR.test(under));
  }
  const startsBlock = (lines, i) => [FENCE, HEADING, BULLET, NUMBER].some((x) => x.test(lines[i])) || RULE.test(lines[i].trim()) || quoted(lines[i]) || startsTable(lines, i);
  const diffLine = (text) => ({ kind: /^(\+\+\+|---|@@)/.test(text) ? "Header" : text.startsWith("+") ? "Added" : text.startsWith("-") ? "Deleted" : "Context", text });

  function parse(markdown) {
    const lines = markdown.replace(/\r\n?/g, "\n").split("\n"), blocks = [];
    let i = 0;
    /** Takes lines for as long as `take` gives something for them. */
    const run = (take) => { const got = []; for (let x; i < lines.length && (x = take(lines[i])) !== undefined; i++) got.push(x); return got; };
    while (i < lines.length) {
      const line = lines[i], fence = FENCE.exec(line), heading = HEADING.exec(line);
      if (!line.trim()) i++;
      else if (fence) {
        i++;
        const closes = (x) => x.trim().length >= fence[1].length && [...x.trim()].every((c) => c === fence[1][0]);
        const code = run((x) => (closes(x) ? undefined : x)), language = fence[2].trim().split(" ")[0].toLowerCase() || null;
        i++;
        blocks.push(["diff", "patch"].includes(language) ? { type: "diffBlock", language, lines: code.map(diffLine) } : { type: "codeBlock", language, code: code.join("\n") });
      } else if (startsTable(lines, i)) {
        const row = (x) => ({ cells: cells(x).map((c) => ({ inlines: inlines(c) })) }), header = row(line);
        i += 2;
        blocks.push({ type: "table", header, rows: run((x) => (x.includes("|") ? row(x) : undefined)) });
      } else if (heading) { blocks.push({ type: "heading", level: heading[1].length, inlines: inlines(heading[2].trim()) }); i++; }
      else if (RULE.test(line.trim())) { blocks.push({ type: "thematicBreak" }); i++; }
      else if (quoted(line)) blocks.push({ type: "blockquote", inlines: inlines(run((x) => (quoted(x) ? x.trimStart().slice(1).trimStart() : undefined)).join("\n")) });
      else if (BULLET.test(line)) blocks.push({ type: "bulletList", items: run((x) => { const m = BULLET.exec(x); return m ? { inlines: inlines(m[1].trim()) } : undefined; }) });
      else if (NUMBER.test(line)) blocks.push({ type: "orderedList", start: +NUMBER.exec(line)[1], items: run((x) => { const m = NUMBER.exec(x); return m ? { inlines: inlines(m[2].trim()) } : undefined; }) });
      else { const from = i; blocks.push({ type: "paragraph", inlines: inlines(run((x) => (x.trim() && (i === from || !startsBlock(lines, i)) ? x : undefined)).join("\n")) }); }
    }
    return { blocks, direction: direction(blocks) };
  }

  /** The direction of the text's own first letter, code left out; null without one. */
  function direction(blocks) {
    const words = (list) => list.map((x) => x.text ?? x.alt ?? (x.children ? words(x.children) : "")).join("");
    const all = blocks.map((b) => (b.inlines ? words(b.inlines) : b.items ? b.items.map((x) => words(x.inlines)).join("") : b.header ? [b.header, ...b.rows].flatMap((r) => r.cells).map((c) => words(c.inlines)).join("") : "")).join("");
    const first = /\p{L}/u.exec(all)?.[0];
    return first ? (/[\p{Script=Hebrew}\p{Script=Arabic}\p{Script=Syriac}\p{Script=Thaana}\p{Script=Nko}]/u.test(first) ? "rtl" : "ltr") : null;
  }

  window.DSLibrary.markdown = parse;
})();
