// Reads text and links out of an xterm.js buffer. Pure functions over the buffer API
// (getLine, isWrapped, getCell, getChars, getWidth), so Node tests can pass a fake buffer.
(function (root) {
  "use strict";

  var URL_PATTERN = /https?:\/\/[^\s"'`<>]+/g;
  var TRAILING_PUNCTUATION = /[.,;:!?'"]+$/;
  var BRACKETS = { ")": "(", "]": "[", "}": "{" };

  // Rows soft-wrapped by the terminal belong to one logical line: a long URL printed on one line
  // spans several rows. Returns the first row of the logical line holding `row`.
  function logicalLineStart(buffer, row) {
    var start = row;
    while (start > 0) {
      var line = buffer.getLine(start);
      if (!line || !line.isWrapped) break;
      start -= 1;
    }
    return start;
  }

  // The logical line holding `row` as text, plus where each cell starts in that text, so a cell
  // can be mapped to a string index. A wide character takes two cells and one string position.
  function logicalLine(buffer, row, cols) {
    var start = logicalLineStart(buffer, row);
    var text = "";
    var cellStarts = [];
    for (var y = start; ; y += 1) {
      var line = buffer.getLine(y);
      if (!line || (y > start && !line.isWrapped)) break;
      for (var x = 0; x < cols; x += 1) {
        var cell = line.getCell(x);
        cellStarts.push(text.length);
        if (!cell || cell.getWidth() === 0) continue;
        text += cell.getChars() || " ";
      }
    }
    return { startRow: start, text: text, cellStarts: cellStarts };
  }

  // Drops sentence punctuation and closing brackets the URL never opened, as in "(see https://x)."
  function trimUrl(url) {
    var trimmed = url;
    for (;;) {
      var before = trimmed;
      trimmed = trimmed.replace(TRAILING_PUNCTUATION, "");
      var last = trimmed.charAt(trimmed.length - 1);
      var open = BRACKETS[last];
      if (open && count(trimmed, open) < count(trimmed, last)) {
        trimmed = trimmed.slice(0, -1);
      }
      if (trimmed === before) return trimmed;
    }
  }

  function count(text, character) {
    return text.split(character).length - 1;
  }

  // The http(s) URL covering string `index` in `text`, or null.
  function urlAtIndex(text, index) {
    URL_PATTERN.lastIndex = 0;
    var match;
    while ((match = URL_PATTERN.exec(text)) !== null) {
      var url = trimUrl(match[0]);
      if (index >= match.index && index < match.index + url.length) return url;
      if (match.index > index) return null;
    }
    return null;
  }

  // The URL under the cell at buffer `row` (absolute, including scrollback) and column `col`.
  function urlAtCell(buffer, cols, row, col) {
    if (row < 0 || col < 0 || col >= cols) return null;
    var line = logicalLine(buffer, row, cols);
    var cell = (row - line.startRow) * cols + col;
    if (cell >= line.cellStarts.length) return null;
    return urlAtIndex(line.text, line.cellStarts[cell]);
  }

  // The whole buffer, scrollback included, as plain text: wrapped rows joined back into their
  // line, trailing blanks trimmed from each line, empty lines at either end dropped.
  function bufferText(buffer, cols) {
    var lines = [];
    var y = 0;
    while (y < buffer.length) {
      var line = logicalLine(buffer, y, cols);
      lines.push(line.text.replace(/\s+$/, ""));
      y = line.startRow + Math.max(1, Math.ceil(line.cellStarts.length / cols));
    }
    while (lines.length > 0 && lines[lines.length - 1] === "") lines.pop();
    while (lines.length > 0 && lines[0] === "") lines.shift();
    return lines.join("\n");
  }

  var api = {
    urlAtIndex: urlAtIndex,
    urlAtCell: urlAtCell,
    bufferText: bufferText,
  };
  if (typeof module === "object" && module.exports) {
    module.exports = api;
  } else {
    root.TerminalLinks = api;
  }
})(this);
