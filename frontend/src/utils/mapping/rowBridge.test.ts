/**
 * Tests for the shared 5-table narrowing rules (`rowBridge`) — the id bridge,
 * the D22 tolerant `spec*` accessors, and the shared lookups the adapters
 * (`productMapping` / `assignmentMapping`) compose.
 */
import { describe, it, expect } from 'vitest';
import type { Product } from '../../types';
import {
  bridgeId,
  subjectsById,
  specString,
  specNumber,
  specBoolean,
  specObject,
  specArray,
  staffName,
} from './rowBridge';

function product(over: Partial<Product> = {}): Product {
  return {
    id: 'uuid-1',
    kinds: ['subject'],
    created: '2026-01-01T00:00:00Z',
    updated: '2026-01-01T00:00:00Z',
    ...over,
  };
}

describe('bridgeId', () => {
  it('prefers the legacy id', () => {
    expect(bridgeId({ id: 'uuid-1', legacyId: '42' })).toBe('42');
  });

  it('degrades to the row id when the legacy id is null or absent', () => {
    expect(bridgeId({ id: 'uuid-1', legacyId: null })).toBe('uuid-1');
    expect(bridgeId({ id: 'uuid-1' })).toBe('uuid-1');
  });
});

describe('subjectsById', () => {
  it('keys the subject rows by their product id', () => {
    const a = product({ id: 's-1' });
    const b = product({ id: 's-2' });
    const byId = subjectsById([a, b]);
    expect(byId.get('s-1')).toBe(a);
    expect(byId.get('s-2')).toBe(b);
    expect(byId.get('nope')).toBeUndefined();
  });
});

describe('specString', () => {
  it('returns a string value', () => {
    expect(specString({ due: '2026-07-19' }, 'due')).toBe('2026-07-19');
  });

  it('degrades non-strings, missing keys and null sections to undefined (D22)', () => {
    expect(specString({ due: 5 }, 'due')).toBeUndefined();
    expect(specString({ other: 'x' }, 'due')).toBeUndefined();
    expect(specString(null, 'due')).toBeUndefined();
    expect(specString(undefined, 'due')).toBeUndefined();
  });
});

describe('specNumber', () => {
  it('returns a number value', () => {
    expect(specNumber({ order: 3 }, 'order')).toBe(3);
  });

  it('degrades non-numbers, missing keys and null sections to undefined (D22)', () => {
    expect(specNumber({ order: '3' }, 'order')).toBeUndefined();
    expect(specNumber({}, 'order')).toBeUndefined();
    expect(specNumber(null, 'order')).toBeUndefined();
  });
});

describe('specBoolean', () => {
  it('returns a boolean value', () => {
    expect(specBoolean({ parent: true }, 'parent')).toBe(true);
    expect(specBoolean({ parent: false }, 'parent')).toBe(false);
  });

  it('degrades non-booleans to undefined (D22)', () => {
    expect(specBoolean({ parent: 1 }, 'parent')).toBeUndefined();
    expect(specBoolean(null, 'parent')).toBeUndefined();
  });
});

describe('specObject', () => {
  it('returns a nested object section', () => {
    expect(specObject({ recurrence: { rrule: '0 0 8 * * *' } }, 'recurrence')).toEqual({
      rrule: '0 0 8 * * *',
    });
  });

  it('treats an array section as present (typeof object) with no named keys', () => {
    expect(specObject({ list: [1, 2] }, 'list')).toEqual([1, 2]);
  });

  it('degrades scalars, missing keys and null sections to undefined (D22)', () => {
    expect(specObject({ due: 'x' }, 'due')).toBeUndefined();
    expect(specObject({}, 'due')).toBeUndefined();
    expect(specObject(null, 'due')).toBeUndefined();
  });
});

describe('specArray', () => {
  it('returns an array section', () => {
    expect(specArray({ members: [{ id: 1 }] }, 'members')).toEqual([{ id: 1 }]);
  });

  it('degrades non-arrays to undefined (D22)', () => {
    expect(specArray({ members: 'x' }, 'members')).toBeUndefined();
    expect(specArray(null, 'members')).toBeUndefined();
  });
});

describe('staffName', () => {
  const staff = [
    { id: 1, username: 'carol', role: 'EDITOR' },
    { id: 2, username: 'reader', role: 'READER' },
  ];

  it('returns the username for a known person id', () => {
    expect(staffName(staff, 1)).toBe('carol');
    expect(staffName(staff, 2)).toBe('reader');
  });

  it('degrades unknown ids and absent ids to undefined', () => {
    expect(staffName(staff, 99)).toBeUndefined();
    expect(staffName(staff, undefined)).toBeUndefined();
    expect(staffName(staff, null)).toBeUndefined();
  });
});
