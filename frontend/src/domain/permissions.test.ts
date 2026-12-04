import { describe, it, expect } from 'vitest';
import {
  getNormalizedRole,
  canEdit,
  hasRole,
  isSealedErrandAssignee,
  canPreviewSealedErrand,
} from './permissions';
import type { Role, User, Errand } from '../types';

function user(id: number, role: Role): User {
  return { id, username: 'u', email: 'u@x.com', role };
}

function quizErrand(ownerId?: number, assigneeId?: number): Errand {
  return {
    id: '1',
    title: 't',
    description: '',
    kind: 'QUIZ',
    ownerId,
    assigneeId,
    isRecurring: false,
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
    tasks: [],
  };
}

describe('getNormalizedRole', () => {
  it('returns READER for null user', () => {
    expect(getNormalizedRole(null)).toBe('READER');
  });

  it('forces guest (id 0) to READER even with an elevated role', () => {
    expect(getNormalizedRole(user(0, 'ADMIN'))).toBe('READER');
  });

  it('normalizes role casing', () => {
    expect(getNormalizedRole(user(1, 'editor' as Role))).toBe('EDITOR');
    expect(getNormalizedRole(user(1, 'admin' as Role))).toBe('ADMIN');
  });

  it('falls back to READER for unknown roles', () => {
    expect(getNormalizedRole(user(1, '' as Role))).toBe('READER');
  });
});

describe('canEdit', () => {
  it('allows ADMIN and EDITOR', () => {
    expect(canEdit('ADMIN')).toBe(true);
    expect(canEdit('EDITOR')).toBe(true);
  });

  it('denies READER', () => {
    expect(canEdit('READER')).toBe(false);
  });
});

describe('hasRole', () => {
  it('matches exactly', () => {
    expect(hasRole('ADMIN', 'ADMIN')).toBe(true);
    expect(hasRole('EDITOR', 'ADMIN')).toBe(false);
  });
});

describe('isSealedErrandAssignee', () => {
  it('seals the assignee who is not the owner', () => {
    expect(isSealedErrandAssignee(quizErrand(7, 9), user(9, 'EDITOR'))).toBe(true);
  });

  it('seals the assignee on SIMPLE and HABIT errands too', () => {
    const simple = { ...quizErrand(7, 9), kind: 'SIMPLE' as const };
    const habit = { ...quizErrand(7, 9), kind: 'HABIT' as const };
    expect(isSealedErrandAssignee(simple, user(9, 'EDITOR'))).toBe(true);
    expect(isSealedErrandAssignee(habit, user(9, 'EDITOR'))).toBe(true);
  });

  it('does not seal the owner even when also the assignee', () => {
    expect(isSealedErrandAssignee(quizErrand(7, 7), user(7, 'EDITOR'))).toBe(false);
  });

  it('does not seal the owner who is not the assignee', () => {
    expect(isSealedErrandAssignee(quizErrand(7, 9), user(7, 'ADMIN'))).toBe(false);
  });

  it('does not seal other staff', () => {
    expect(isSealedErrandAssignee(quizErrand(7, 9), user(4, 'EDITOR'))).toBe(false);
  });

  it('does not seal an ADMIN who is the assignee (but not the owner)', () => {
    expect(isSealedErrandAssignee(quizErrand(7, 9), user(9, 'ADMIN'))).toBe(false);
  });

  it('returns false with no user or no errand', () => {
    expect(isSealedErrandAssignee(quizErrand(7, 9), null)).toBe(false);
    expect(isSealedErrandAssignee(null, user(9, 'EDITOR'))).toBe(false);
  });
});

describe('canPreviewSealedErrand', () => {
  it('lets the owner (not the assignee) preview the assignee view', () => {
    expect(canPreviewSealedErrand(quizErrand(7, 9), user(7, 'EDITOR'))).toBe(true);
  });

  it('lets an ADMIN owner preview too', () => {
    expect(canPreviewSealedErrand(quizErrand(7, 9), user(7, 'ADMIN'))).toBe(true);
  });

  it('denies the owner who is also the assignee (no separate viewpoint)', () => {
    expect(canPreviewSealedErrand(quizErrand(7, 7), user(7, 'EDITOR'))).toBe(false);
  });

  it('denies the assignee (they are sealed, not previewing)', () => {
    expect(canPreviewSealedErrand(quizErrand(7, 9), user(9, 'EDITOR'))).toBe(false);
  });

  it('denies a non-owner staff member', () => {
    expect(canPreviewSealedErrand(quizErrand(7, 9), user(4, 'EDITOR'))).toBe(false);
  });

  it('returns false with no user or no errand', () => {
    expect(canPreviewSealedErrand(quizErrand(7, 9), null)).toBe(false);
    expect(canPreviewSealedErrand(null, user(7, 'EDITOR'))).toBe(false);
  });
});
