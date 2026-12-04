// Unit tests for the shared layout-column mapping (`utils/layout.ts`).
import { describe, it, expect } from 'vitest';
import {
  MIN_COLUMNS,
  MAX_COLUMNS,
  COLUMN_OPTIONS,
  clampColumns,
  maxWidthForColumns,
  fieldGridColumns,
  detailSplitColumns,
} from './layout';

describe('layout', () => {
  it('exposes the selectable column range 1–4 in display order', () => {
    expect(MIN_COLUMNS).toBe(1);
    expect(MAX_COLUMNS).toBe(4);
    expect(COLUMN_OPTIONS).toEqual([1, 2, 3, 4]);
  });

  describe('clampColumns', () => {
    it('passes every selectable count through unchanged', () => {
      for (const n of [1, 2, 3, 4]) {
        expect(clampColumns(n)).toBe(n);
      }
    });

    it('clamps out-of-range values into 1–4', () => {
      expect(clampColumns(0)).toBe(1);
      expect(clampColumns(-3)).toBe(1);
      expect(clampColumns(5)).toBe(4);
      expect(clampColumns(99)).toBe(4);
    });

    it('rounds fractional values and falls back to 1 on NaN', () => {
      expect(clampColumns(2.4)).toBe(2);
      expect(clampColumns(2.6)).toBe(3);
      expect(clampColumns(Number.NaN)).toBe(1);
    });
  });

  describe('maxWidthForColumns', () => {
    it('maps each selectable count to its shared page width', () => {
      expect(maxWidthForColumns(1)).toBe(800);
      expect(maxWidthForColumns(2)).toBe(1200);
      expect(maxWidthForColumns(3)).toBe(1680);
      expect(maxWidthForColumns(4)).toBe(2160);
    });

    it('grows with the column count (wider pages for more columns)', () => {
      const [w1, w2, w3, w4] = [1, 2, 3, 4].map(maxWidthForColumns);
      expect(w1).toBeLessThan(w2);
      expect(w2).toBeLessThan(w3);
      expect(w3).toBeLessThan(w4);
    });

    it('clamps out-of-range input before looking up the width', () => {
      expect(maxWidthForColumns(0)).toBe(800);
      expect(maxWidthForColumns(99)).toBe(2160);
    });
  });

  describe('fieldGridColumns', () => {
    it('collapses to a single track at 1 column', () => {
      expect(fieldGridColumns(1, 4)).toBe('1fr');
      expect(fieldGridColumns(1, 2)).toBe('1fr');
    });

    it('opens one track per column, capped at the field count (maxCols)', () => {
      expect(fieldGridColumns(2, 4)).toBe('repeat(2, minmax(0, 1fr))');
      expect(fieldGridColumns(3, 4)).toBe('repeat(3, minmax(0, 1fr))');
      expect(fieldGridColumns(4, 4)).toBe('repeat(4, minmax(0, 1fr))');
      // A 2-field form never opens more than 2 tracks, even at 4 columns.
      expect(fieldGridColumns(4, 2)).toBe('repeat(2, minmax(0, 1fr))');
    });

    it('clamps out-of-range input and guards a sub-2 field count', () => {
      expect(fieldGridColumns(0, 4)).toBe('1fr');
      expect(fieldGridColumns(99, 4)).toBe('repeat(4, minmax(0, 1fr))');
      expect(fieldGridColumns(4, 1)).toBe('1fr');
      expect(fieldGridColumns(4, 0)).toBe('1fr');
    });
  });

  describe('detailSplitColumns', () => {
    it('stacks to a single track at 1 column', () => {
      expect(detailSplitColumns(1)).toBe('1fr');
      expect(detailSplitColumns(0)).toBe('1fr');
    });

    it('splits into a fluid main + 360px panel at 2 and above', () => {
      const expected = 'minmax(0, 1fr) minmax(0, 360px)';
      expect(detailSplitColumns(2)).toBe(expected);
      expect(detailSplitColumns(3)).toBe(expected);
      expect(detailSplitColumns(4)).toBe(expected);
    });

    it('clamps out-of-range input', () => {
      expect(detailSplitColumns(99)).toBe('minmax(0, 1fr) minmax(0, 360px)');
      expect(detailSplitColumns(Number.NaN)).toBe('1fr');
    });
  });
});
