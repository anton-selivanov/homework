/**
 * Documentation guard: the per-directory READMEs are the file catalogs for
 * their directories (the repo's "one owner per fact" map relies on it), so
 * every non-test source file a directory owns must be named in its README.
 * This catches a new file (or a rename) that was never added to the catalog.
 *
 * Ownership: a directory catalogs its OWN non-test source files plus the
 * source files of any sub-directory that has no README of its own (recursive)
 * — e.g. `hooks/README.md` catalogs all of `hooks/admin`, `hooks/core`, …,
 * while `components/ui/README.md` is responsible only for `components/ui/`.
 */
/// <reference types="node" />
import { existsSync, readdirSync, readFileSync, statSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';

const SRC = fileURLToPath(new URL('.', import.meta.url));

const isSourceFile = (name: string) =>
  (name.endsWith('.ts') || name.endsWith('.tsx')) &&
  !name.endsWith('.test.ts') &&
  !name.endsWith('.test.tsx');

/** All of a directory's README-owning directories (the README lives there). */
const owningDirs: string[] = [];
const walk = (dir: string): void => {
  for (const name of readdirSync(dir)) {
    const path = join(dir, name);
    if (!statSync(path).isDirectory()) continue;
    if (existsSync(join(path, 'README.md'))) owningDirs.push(path);
    walk(path);
  }
};
walk(SRC);

/** The files a directory's README must catalog: its own + README-less sub-dirs'. */
const catalogFilesIn = (dir: string): string[] => {
  const files = readdirSync(dir).filter(
    (name) => statSync(join(dir, name)).isFile() && isSourceFile(name),
  );
  for (const name of readdirSync(dir)) {
    const sub = join(dir, name);
    if (!statSync(sub).isDirectory() || existsSync(join(sub, 'README.md'))) continue;
    files.push(...catalogFilesIn(sub));
  }
  return files;
};

describe('README file catalogs', () => {
  for (const dir of owningDirs) {
    const rel = dir.slice(SRC.length);
    it(`${rel}/ lists every non-test source file it owns`, () => {
      const readme = readFileSync(join(dir, 'README.md'), 'utf8');
      const missing = catalogFilesIn(dir).filter(
        (file) => !new RegExp(`\\b${file.replace(/\.tsx?$/, '')}\\b`).test(readme),
      );
      expect(missing, `files not mentioned in ${rel}/README.md: ${missing.join(', ')}`).toEqual([]);
    });
  }
});
