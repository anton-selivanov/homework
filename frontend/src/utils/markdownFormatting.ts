/**
 * Pure markdown transforms for the post editor's formatting toolbar.
 *
 * Like `mediaContent.ts`, these are independent of React and trivially
 * unit-testable. Each takes the live textarea `value` plus a selection
 * (`start`..`end`) and returns the new `value` together with the selection to
 * restore afterwards (a bold button re-selects the inner text, a link button
 * selects `url`, a table button selects the first header cell, …).
 *
 * The toolbar (`MarkdownToolbar`) only decides *which* transform to run; the
 * editor resolves it against the live caret and writes the result back.
 */

/** The selection to restore once a transform's new value is in the DOM. */
export interface MarkdownTransformResult {
  value: string;
  selectionStart: number;
  selectionEnd: number;
}

/** A pure text transform: (value, selectionStart, selectionEnd) → result. */
export type MarkdownTransform = (
  value: string,
  start: number,
  end: number,
) => MarkdownTransformResult;

/** Escape a string for safe use inside a RegExp. */
function escapeRegex(str: string): string {
  return str.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

/** Offsets of the line(s) spanned by a selection (the caret's line if collapsed). */
function lineRange(
  value: string,
  start: number,
  end: number,
): { lineStart: number; lineEnd: number } {
  const lineStart = value.lastIndexOf('\n', start - 1) + 1;
  let lineEnd = value.indexOf('\n', end);
  if (lineEnd === -1) lineEnd = value.length;
  return { lineStart, lineEnd };
}

/**
 * Wrap the selection (or a placeholder) in a symmetric marker — `**bold**`,
 * `*italic*`, `~~strike~~`, `` `code` ``. Toggles: a selection already wrapped
 * by `marker` is unwrapped instead, so a second press undoes it.
 */
export function toggleWrap(
  value: string,
  start: number,
  end: number,
  marker: string,
  placeholder = 'text',
): MarkdownTransformResult {
  const selected = value.slice(start, end);
  const len = marker.length;

  if (selected.length > 0) {
    if (selected.length >= len * 2 && selected.startsWith(marker) && selected.endsWith(marker)) {
      const inner = selected.slice(len, selected.length - len);
      return {
        value: value.slice(0, start) + inner + value.slice(end),
        selectionStart: start,
        selectionEnd: start + inner.length,
      };
    }
    return {
      value: value.slice(0, start) + marker + selected + marker + value.slice(end),
      selectionStart: start + len,
      selectionEnd: end + len,
    };
  }

  return {
    value: value.slice(0, start) + marker + placeholder + marker + value.slice(end),
    selectionStart: start + len,
    selectionEnd: start + len + placeholder.length,
  };
}

/**
 * Toggle a static line prefix across the selected lines — heading (`# `),
 * bullet list (`- `), task list (`- [ ] `), blockquote (`> `). If every
 * non-empty line already carries the prefix it is removed instead.
 */
export function toggleLinePrefix(
  value: string,
  start: number,
  end: number,
  prefix: string,
): MarkdownTransformResult {
  const { lineStart, lineEnd } = lineRange(value, start, end);
  const lines = value.slice(lineStart, lineEnd).split('\n');
  const meaningful = lines.filter((l) => l.trim() !== '');
  const isOn = meaningful.length > 0 && meaningful.every((l) => l.startsWith(prefix));

  const out = lines
    .map((l) => {
      if (l.trim() === '') return l;
      const stripped = l.replace(new RegExp(`^\\s*${escapeRegex(prefix)}`), '');
      return isOn ? stripped : prefix + stripped;
    })
    .join('\n');

  return {
    value: value.slice(0, lineStart) + out + value.slice(lineEnd),
    selectionStart: lineStart,
    selectionEnd: lineStart + out.length,
  };
}

/** Toggle a sequential numbered-list prefix (`1. ` `2. ` …) across the lines. */
export function toggleNumberedList(
  value: string,
  start: number,
  end: number,
): MarkdownTransformResult {
  const { lineStart, lineEnd } = lineRange(value, start, end);
  const lines = value.slice(lineStart, lineEnd).split('\n');
  const meaningful = lines.filter((l) => l.trim() !== '');
  const isOn = meaningful.length > 0 && meaningful.every((l) => /^\d+\.\s/.test(l));

  let n = 1;
  const out = lines
    .map((l) => {
      if (l.trim() === '') return l;
      const stripped = l.replace(/^\d+\.\s+/, '');
      return isOn ? stripped : `${n++}. ${stripped}`;
    })
    .join('\n');

  return {
    value: value.slice(0, lineStart) + out + value.slice(lineEnd),
    selectionStart: lineStart,
    selectionEnd: lineStart + out.length,
  };
}

/** Wrap the selection in a fenced code block. Toggles if already fenced. */
export function wrapCodeBlock(value: string, start: number, end: number): MarkdownTransformResult {
  const selected = value.slice(start, end);
  const open = '```\n';
  const close = '\n```';

  if (
    selected.length >= open.length + close.length &&
    selected.startsWith(open) &&
    selected.endsWith(close)
  ) {
    const inner = selected.slice(open.length, selected.length - close.length);
    return {
      value: value.slice(0, start) + inner + value.slice(end),
      selectionStart: start,
      selectionEnd: start + inner.length,
    };
  }

  const body = selected.length > 0 ? selected : 'code';
  const insert = open + body + close;
  const innerStart = start + open.length;
  return {
    value: value.slice(0, start) + insert + value.slice(end),
    selectionStart: innerStart,
    selectionEnd: innerStart + body.length,
  };
}

/** Insert `block` on its own line(s), guaranteed blank lines around it. */
function insertBlockOnOwnLine(
  value: string,
  start: number,
  block: string,
): MarkdownTransformResult {
  const before = value.slice(0, start);
  const after = value.slice(start);
  const pre =
    before.length === 0 ? '' : before.endsWith('\n\n') ? '' : before.endsWith('\n') ? '\n' : '\n\n';
  const post =
    after.length === 0
      ? ''
      : after.startsWith('\n\n')
        ? ''
        : after.startsWith('\n')
          ? '\n'
          : '\n\n';
  const caret = before.length + pre.length + block.length + post.length;
  return { value: before + pre + block + post + after, selectionStart: caret, selectionEnd: caret };
}

/** Insert a horizontal rule (`---`) on its own line. */
export function insertRule(value: string, start: number): MarkdownTransformResult {
  return insertBlockOnOwnLine(value, start, '---');
}

/** Insert a `[text](url)` link, selecting `url` for immediate replacement. */
export function insertLink(value: string, start: number, end: number): MarkdownTransformResult {
  const selected = value.slice(start, end);
  if (selected.length > 0) {
    const urlStart = start + selected.length + 3;
    return {
      value: value.slice(0, start) + `[${selected}](url)` + value.slice(end),
      selectionStart: urlStart,
      selectionEnd: urlStart + 3,
    };
  }
  const urlStart = start + 7; // `[text](`
  return {
    value: value.slice(0, start) + '[text](url)' + value.slice(end),
    selectionStart: urlStart,
    selectionEnd: urlStart + 3,
  };
}

/**
 * Insert a GFM table with `cols` columns (header row + one body row). Selects
 * the first header cell so the user can start typing into it immediately.
 */
export function insertTable(value: string, start: number, cols = 3): MarkdownTransformResult {
  const header = Array.from({ length: cols }, (_, i) => `Column ${i + 1}`).join(' | ');
  const sep = Array.from({ length: cols }, () => '---').join(' | ');
  const body = Array.from({ length: cols }, (_, i) => `Cell ${i + 1}`).join(' | ');
  const block = `| ${header} |\n| ${sep} |\n| ${body} |`;

  const before = value.slice(0, start);
  const after = value.slice(start);
  const pre =
    before.length === 0 ? '' : before.endsWith('\n\n') ? '' : before.endsWith('\n') ? '\n' : '\n\n';
  const post =
    after.length === 0
      ? ''
      : after.startsWith('\n\n')
        ? ''
        : after.startsWith('\n')
          ? '\n'
          : '\n\n';

  const firstCell = start + pre.length + 2; // skip the leading `| `
  return {
    value: before + pre + block + post + after,
    selectionStart: firstCell,
    selectionEnd: firstCell + 'Column 1'.length,
  };
}
