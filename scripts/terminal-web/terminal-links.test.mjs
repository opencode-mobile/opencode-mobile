import assert from "node:assert/strict";
import { createRequire } from "node:module";
import { test } from "node:test";

const require = createRequire(import.meta.url);
const { urlAtIndex, urlAtCell, bufferText } = require("../../shared/terminal-web/terminal-links.js");

/**
 * A fake xterm buffer: each entry is one row of `cols` cells. A row starting with "\u0001" is
 * soft-wrapped from the row above. "＊" stands for a wide character (two cells).
 */
function buffer(rows, cols) {
  const lines = rows.map((raw) => {
    const isWrapped = raw.startsWith("\u0001");
    const text = isWrapped ? raw.slice(1) : raw;
    const cells = [];
    for (const character of text) {
      if (character === "＊") {
        cells.push({ chars: character, width: 2 }, { chars: "", width: 0 });
      } else {
        cells.push({ chars: character, width: 1 });
      }
    }
    while (cells.length < cols) cells.push({ chars: "", width: 1 });
    return {
      isWrapped,
      getCell: (x) => ({ getChars: () => cells[x].chars, getWidth: () => cells[x].width }),
    };
  });
  return { length: lines.length, getLine: (y) => lines[y] };
}

test("finds the URL under an index and nothing outside it", () => {
  const text = "Open https://example.com/login?code=1 to continue";
  assert.equal(urlAtIndex(text, 5), "https://example.com/login?code=1");
  assert.equal(urlAtIndex(text, 20), "https://example.com/login?code=1");
  assert.equal(urlAtIndex(text, 2), null);
  assert.equal(urlAtIndex(text, 40), null);
});

test("leaves out trailing punctuation and unopened closing brackets", () => {
  assert.equal(urlAtIndex("(see https://example.com/a).", 6), "https://example.com/a");
  assert.equal(urlAtIndex("https://example.com/wiki/A_(b)", 0), "https://example.com/wiki/A_(b)");
  // The sentence's full stop is not part of the link.
  assert.equal(urlAtIndex("Go to https://example.com.", 25), null);
});

test("joins a URL the terminal soft-wrapped over several rows", () => {
  const cols = 10;
  const rows = ["go https:/", "\u0001/example.c", "\u0001om/x", "next"];
  const term = buffer(rows, cols);
  assert.equal(urlAtCell(term, cols, 0, 5), "https://example.com/x");
  assert.equal(urlAtCell(term, cols, 2, 1), "https://example.com/x");
  assert.equal(urlAtCell(term, cols, 0, 0), null);
  assert.equal(urlAtCell(term, cols, 3, 0), null);
});

test("maps cells after a wide character to the right string index", () => {
  const cols = 30;
  const term = buffer(["＊ https://example.com"], cols);
  assert.equal(urlAtCell(term, cols, 0, 3), "https://example.com");
  assert.equal(urlAtCell(term, cols, 0, 0), null);
});

test("buffer text joins wrapped rows and trims blank space", () => {
  const cols = 10;
  const term = buffer(["", "$ echo hi ", "hi", "go https:/", "\u0001/example.c", "\u0001om", "", ""], cols);
  assert.equal(bufferText(term, cols), "$ echo hi\nhi\ngo https://example.com");
});
