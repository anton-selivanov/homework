/// <reference types="node" />
// This test walks the source tree, so it needs node's fs/path/url — the app
// tsconfig is browser-scoped (types: ["vite/client"]), hence this explicit ref.
import { describe, it, expect } from 'vitest';
import { readFileSync, readdirSync, statSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { MOBILE_MAX_WIDTH_PX, MOBILE_QUERY, SCHEDULE_GRID_QUERY } from './breakpoints';

/** `src/` — the parent of this test's directory (`src/utils/`). */
const SRC_DIR = fileURLToPath(new URL('..', import.meta.url));

/** Recursively collect every `.css` file under `dir`. */
function listCssFiles(dir: string, out: string[] = []): string[] {
  for (const entry of readdirSync(dir)) {
    const full = join(dir, entry);
    if (statSync(full).isDirectory()) listCssFiles(full, out);
    else if (entry.endsWith('.css')) out.push(full);
  }
  return out;
}

describe('breakpoints', () => {
  it('derives the JS media queries from the single mobile boundary', () => {
    expect(MOBILE_QUERY).toContain(`(max-width: ${MOBILE_MAX_WIDTH_PX}px)`);
    expect(SCHEDULE_GRID_QUERY).toBe(`(min-width: ${MOBILE_MAX_WIDTH_PX + 1}px)`);
  });

  it('keeps every CSS mobile boundary in sync with the JS constant', () => {
    // The only 7xx px values allowed inside @media rules are the mobile
    // boundary (max-width: 768px) and its complement (min-width: 769px). Any
    // other 7xx value means a mobile breakpoint was introduced that the JS
    // side (utils/breakpoints.ts) doesn't know about — report the file + line.
    const allowed = new Set([MOBILE_MAX_WIDTH_PX, MOBILE_MAX_WIDTH_PX + 1]);
    const offenders: string[] = [];
    for (const file of listCssFiles(SRC_DIR)) {
      const rel = file.slice(SRC_DIR.length + 1);
      for (const line of readFileSync(file, 'utf8').split('\n')) {
        if (!line.includes('@media')) continue;
        for (const match of line.matchAll(/(?:max-width|min-width):\s*(\d+)px/g)) {
          const px = Number(match[1]);
          if (px >= 700 && px < 800 && !allowed.has(px)) {
            offenders.push(`${rel} → ${line.trim()} (found ${px}px)`);
          }
        }
      }
    }
    expect(offenders).toEqual([]);
  });
});
