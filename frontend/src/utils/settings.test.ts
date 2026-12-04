/**
 * Tests for `utils/settings` — the built-in defaults and the normalization of
 * a raw (partially saved, possibly legacy) settings blob into the effective
 * `UserSettings` the app renders from.
 */
import { describe, expect, it } from 'vitest';
import type { UserSettings } from '../types';
import { DEFAULT_SETTINGS, normalizeSettings } from './settings';

describe('DEFAULT_SETTINGS', () => {
  it('is the built-in baseline the app starts from', () => {
    expect(DEFAULT_SETTINGS).toEqual({
      defaultSubjectId: null,
      layoutColumns: 2,
      pageSize: 10,
      showErrandReports: false,
      favouritePostsEnabled: false,
      favouriteIds: [],
      nameDisplay: 'DEFAULT',
      nickname: '',
    });
  });
});

describe('normalizeSettings', () => {
  it('returns the built-in defaults for a user who has never saved settings', () => {
    expect(normalizeSettings(null, true)).toEqual(DEFAULT_SETTINGS);
    expect(normalizeSettings(undefined, true)).toEqual(DEFAULT_SETTINGS);
  });

  it('keeps stored values and defaults each missing optional field independently', () => {
    const normalized = normalizeSettings(
      { defaultSubjectId: '3', layoutColumns: 4, pageSize: 25 },
      true,
    );
    expect(normalized.defaultSubjectId).toBe('3');
    expect(normalized.layoutColumns).toBe(4);
    expect(normalized.pageSize).toBe(25);
    expect(normalized.showErrandReports).toBe(false);
    expect(normalized.favouritePostsEnabled).toBe(false);
    expect(normalized.favouriteIds).toEqual([]);
    expect(normalized.nameDisplay).toBe('DEFAULT');
    expect(normalized.nickname).toBe('');
  });

  it('defaults explicit nulls on a pre-existing blob', () => {
    const blob: UserSettings = {
      defaultSubjectId: null,
      layoutColumns: 2,
      showErrandReports: null,
      pageSize: null,
      favouritePostsEnabled: null,
      nameDisplay: null,
      nickname: null,
    };
    const normalized = normalizeSettings(blob, true);
    expect(normalized.showErrandReports).toBe(false);
    expect(normalized.pageSize).toBe(10);
    expect(normalized.favouritePostsEnabled).toBe(false);
    expect(normalized.favouriteIds).toEqual([]);
    expect(normalized.nameDisplay).toBe('DEFAULT');
    expect(normalized.nickname).toBe('');
  });

  it('migrates the legacy layoutMode "single" into one column', () => {
    expect(normalizeSettings({ layoutMode: 'single' }, true).layoutColumns).toBe(1);
  });

  it('keeps the legacy layoutMode "two" (and an empty blob) at the two-column default', () => {
    expect(normalizeSettings({ layoutMode: 'two' }, true).layoutColumns).toBe(2);
    expect(normalizeSettings({}, true).layoutColumns).toBe(2);
  });

  it('prefers an explicit layoutColumns over the legacy layoutMode', () => {
    expect(normalizeSettings({ layoutColumns: 4, layoutMode: 'single' }, true).layoutColumns).toBe(
      4,
    );
  });

  it('pins the page size for readers, whatever the stored value is', () => {
    expect(normalizeSettings({ pageSize: 25 }, false).pageSize).toBe(10);
    expect(normalizeSettings(null, false).pageSize).toBe(10);
  });

  it('respects a stored page size for editors', () => {
    expect(normalizeSettings({ pageSize: 25 }, true).pageSize).toBe(25);
  });
});
