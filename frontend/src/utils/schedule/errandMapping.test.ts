/**
 * Tests for the errand → schedule mapping (pure helpers).
 */
import { describe, it, expect } from 'vitest';
import { isMyErrand, errandToTimeEvent, ERRAND_EVENT_COLOR } from './errandMapping';
import type { Errand, User } from '../../types';

function makeErrand(over: Partial<Errand> = {}): Errand {
  return {
    id: '11',
    title: 'Practice set',
    description: '',
    kind: 'SIMPLE',
    isRecurring: false,
    createdAt: '2024-01-01T00:00:00Z',
    updatedAt: '2024-01-01T00:00:00Z',
    tasks: [],
    ...over,
  };
}

const user7: User = { id: 7, username: 'alice', email: '', role: 'ADMIN' };
const user9: User = { id: 9, username: 'Carol', email: '', role: 'EDITOR' };

describe('isMyErrand', () => {
  it('is true when the user is the assignee', () => {
    expect(isMyErrand(makeErrand({ ownerId: 7, assigneeId: 9 }), user9)).toBe(true);
  });

  it('is true when the user is the owner (even when also the assignee)', () => {
    expect(isMyErrand(makeErrand({ ownerId: 7, assigneeId: 7 }), user7)).toBe(true);
    expect(isMyErrand(makeErrand({ ownerId: 7, assigneeId: 9 }), user7)).toBe(true);
  });

  it('is false for other users', () => {
    const other: User = { id: 4, username: 'x', email: '', role: 'EDITOR' };
    expect(isMyErrand(makeErrand({ ownerId: 7, assigneeId: 9 }), other)).toBe(false);
  });

  it('is false with no user', () => {
    expect(isMyErrand(makeErrand({ ownerId: 7, assigneeId: 9 }), null)).toBe(false);
  });
});

describe('errandToTimeEvent', () => {
  it('maps a due-dated errand to a top-of-day event on its due date', () => {
    const ev = errandToTimeEvent(makeErrand({ dueAt: '2026-03-02T00:00:00Z' }));
    expect(ev).not.toBeNull();
    expect(ev?.errandId).toBe('11');
    expect(ev?.occasionId).toBe('');
    expect(ev?.title).toBe('⚑ Errand: Practice set');
    expect(ev?.date).toBe(toLocal('2026-03-02T00:00:00Z'));
    expect([ev?.startHour, ev?.startMinute]).toEqual([6, 0]);
    expect([ev?.endHour, ev?.endMinute]).toEqual([7, 0]);
    expect(ev?.color).toBe(ERRAND_EVENT_COLOR);
  });

  it('returns null without a due date (nothing to anchor to a day)', () => {
    expect(errandToTimeEvent(makeErrand())).toBeNull();
  });

  it('returns null for an unparseable due date', () => {
    expect(errandToTimeEvent(makeErrand({ dueAt: 'not-a-date' }))).toBeNull();
  });
});

/** Local-date string for a given ISO instant (same helper the mapping uses). */
function toLocal(iso: string): string {
  const d = new Date(iso);
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}
