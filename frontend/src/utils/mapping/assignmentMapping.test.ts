/**
 * Tests for `toErrands` (refactor plan step 5.3, slice 5 — the assignment row →
 * legacy `Errand` bridge the errand list renders).
 */
import { describe, it, expect } from 'vitest';
import { toErrands, toErrandDetail, type ErrandDetailSources } from './assignmentMapping';
import type { Assignment, Product, UserRef } from '../../types';

const staff: UserRef[] = [
  { id: 7, username: 'alice', role: 'ADMIN' },
  { id: 9, username: 'Carol', role: 'EDITOR' },
];

const subjectRows: Product[] = [
  {
    id: 's1',
    kinds: ['subject'],
    name: 'Math',
    specs: { color: '#3b82f6' },
    legacyId: '3',
    created: 'c',
    updated: 'u',
  },
];

const postRows: Product[] = [
  {
    id: 'p1',
    kinds: ['post'],
    name: 'base one',
    body: 'desc one',
    subjects: ['s1'],
    legacyId: '11',
    created: 'c',
    updated: 'u',
  },
];

function row(extra: Partial<Assignment> = {}): Assignment {
  return {
    id: 'u-1',
    kinds: ['task-do'],
    name: 'Do the thing',
    authors: [7],
    assignee: 9,
    created: '2024-01-01T00:00:00Z',
    updated: '2024-01-02T00:00:00Z',
    ...extra,
  };
}

describe('toErrands', () => {
  it('bridges the ids, the post-base description/subject and the staff names', () => {
    const [errand] = toErrands([row({ legacyId: '11' })], postRows, subjectRows, staff);
    expect(errand).toMatchObject({
      id: '11',
      title: 'Do the thing',
      kind: 'SIMPLE',
      description: 'desc one',
      subjectId: '3',
      subjectName: 'Math',
      ownerId: 7,
      ownerName: 'alice',
      assigneeId: 9,
      assigneeName: 'Carol',
      isRecurring: false,
      dueAt: undefined,
      archivedAt: undefined,
      tasks: [],
    });
  });

  it('maps the obligation kinds and the specs flesh (due / recurrence / archivedAt)', () => {
    const [habit] = toErrands(
      [
        row({
          kinds: ['habit'],
          specs: { due: '2024-05-01', recurrence: { rrule: 'weekly' }, archivedAt: '2024-02-01' },
        }),
      ],
      [],
      [],
      staff,
    );
    expect(habit).toMatchObject({
      kind: 'HABIT',
      dueAt: '2024-05-01',
      isRecurring: true,
      recurrenceRule: 'weekly',
      archivedAt: '2024-02-01',
    });
    const [quiz] = toErrands(
      [row({ kinds: ['quiz-take'], specs: { due: '2024-04-01' } })],
      [],
      [],
      staff,
    );
    expect(quiz.kind).toBe('QUIZ');
    expect(quiz.isRecurring).toBe(false);
  });

  it('degrades a row without a legacy source (falls back to its uuid, no description/subject, no crash)', () => {
    const [errand] = toErrands([row()], postRows, subjectRows, staff);
    expect(errand).toMatchObject({
      id: 'u-1',
      description: '',
      subjectId: undefined,
      subjectName: undefined,
    });
  });

  it('degrades malformed specs to the legacy empty values', () => {
    const [errand] = toErrands(
      [row({ specs: { due: 42, recurrence: 'not-an-object', archivedAt: 7 } })],
      [],
      [],
      staff,
    );
    expect(errand).toMatchObject({
      dueAt: undefined,
      isRecurring: false, // malformed (non-object) recurrence degrades to "not recurring"
      recurrenceRule: undefined,
      archivedAt: undefined,
    });
  });

  it('falls back to SIMPLE when no known obligation kind maps', () => {
    const [errand] = toErrands([row({ kinds: ['something-new'] })], [], [], staff);
    expect(errand.kind).toBe('SIMPLE');
  });
});

// ---------------------------------------------------------------------------
// Slice 6 — the errand detail read (assignment + product + record → Errand)
// ---------------------------------------------------------------------------

const basePost: Product = {
  id: 'pb-11',
  kinds: ['post'],
  name: 'Groceries',
  body: 'Buy the list',
  subjects: ['s1'],
  legacyId: '11',
  created: '2024-01-01T00:00:00Z',
  updated: '2024-01-01T00:00:00Z',
};

function taskRow(
  id: string,
  legacyId: string,
  name: string,
  order: number,
  weight: number,
  baseId = 'pb-11',
): Product {
  return {
    id,
    kinds: ['task'],
    name,
    specs: { order, weight },
    references: [baseId],
    legacyId,
    created: '2024-01-01T00:00:00Z',
    updated: '2024-01-01T00:00:00Z',
  };
}

function detailSources(overrides: Partial<ErrandDetailSources> = {}): ErrandDetailSources {
  return {
    assignment: row({ kinds: ['task-do'], legacyId: '11' }),
    postRows: [basePost],
    subjectRows,
    taskRows: [],
    quizRows: [],
    staff,
    records: [],
    ...overrides,
  };
}

describe('toErrandDetail', () => {
  it('SIMPLE: orders the checklist by specs.order and filters to this errand base', () => {
    const errand = toErrandDetail(
      detailSources({
        taskRows: [
          taskRow('t3', '31', 'Butter', 3, 2),
          taskRow('t1', '21', 'Milk', 1, 1),
          taskRow('t2', '22', 'Eggs', 2, 4),
          taskRow('tX', '40', 'A different list item', 1, 1, 'pb-99'), // not this errand's base
        ],
      }),
    );
    expect(errand).toMatchObject({
      id: '11',
      kind: 'SIMPLE',
      title: 'Do the thing',
      description: 'Buy the list',
      subjectId: '3',
      subjectName: 'Math',
      ownerId: 7,
      ownerName: 'alice',
      assigneeId: 9,
      assigneeName: 'Carol',
    });
    expect(errand.tasks.map((t) => t.id)).toEqual(['21', '22', '31']);
    expect(errand.tasks[0]).toEqual({
      id: '21',
      orderNumber: 1,
      text: 'Milk',
      done: false,
      weight: 1,
      proofId: undefined,
    });
    // Nothing done: the weighted done fraction is 0.
    expect(errand.progress).toBe(0);
  });

  it('SIMPLE: takes the state from the newest well-formed `state` record', () => {
    const errand = toErrandDetail(
      detailSources({
        taskRows: [taskRow('t1', '21', 'Milk', 1, 1), taskRow('t2', '22', 'Eggs', 2, 4)],
        records: [
          {
            id: 'r-new',
            event: 'state',
            details: { answers: [{ id: '21', done: true, proofId: '55' }] },
            occurred: '2024-03-05T00:00:00Z',
          },
          {
            id: 'r-bad',
            event: 'state',
            details: { answers: 'nope' },
            occurred: '2024-03-04T00:00:00Z',
          },
          {
            id: 'r-old',
            event: 'state',
            details: {
              answers: [
                { id: '21', done: false },
                { id: '22', done: true },
              ],
            },
            occurred: '2024-03-01T00:00:00Z',
          },
        ],
      }),
    );
    // The newest record with an array `answers` wins (r-bad is skipped, not fatal):
    // only Milk is done now — the older record's Eggs tick is superseded.
    expect(errand.tasks[0]).toMatchObject({ id: '21', done: true, proofId: '55' });
    expect(errand.tasks[1]).toMatchObject({ id: '22', done: false, proofId: undefined });
    // Weighted fraction: 1 / (1 + 4).
    expect(errand.progress).toBeCloseTo(1 / 5);
  });

  it('SIMPLE: degrades a missing post base / subject / state to the legacy empties', () => {
    const errand = toErrandDetail(
      detailSources({
        postRows: [],
        subjectRows: [],
        taskRows: [taskRow('t1', '21', 'Milk', 1, 1)],
      }),
    );
    expect(errand).toMatchObject({ description: '', subjectId: undefined, subjectName: undefined });
    expect(errand.tasks[0].done).toBe(false);
    expect(errand.quiz).toBeUndefined();
    expect(errand.habit).toBeUndefined();
    expect(errand.progress).toBe(0);
  });

  it('QUIZ: builds the summary from the linked quiz bank + the score facts', () => {
    const quiz: Product = {
      id: 'q-2',
      kinds: ['quiz'],
      name: 'Math quiz',
      references: { members: ['m1', 'm2', 'm3', 'm4'] },
      legacyId: '2',
      created: '2024-01-01T00:00:00Z',
      updated: '2024-01-01T00:00:00Z',
    };
    const errand = toErrandDetail(
      detailSources({
        assignment: row({
          kinds: ['quiz-take'],
          legacyId: '11',
          references: { quiz: ['q-2'] },
          specs: { shuffle: true },
        }),
        quizRows: [quiz],
        records: [
          {
            id: 'r2',
            event: 'score',
            details: { score: 0.75, total: 4 },
            occurred: '2024-03-01T00:00:00Z',
          },
          {
            id: 'r1',
            event: 'score',
            details: { score: 0.5, total: 4 },
            occurred: '2024-02-01T00:00:00Z',
          },
          { id: 'r3', event: 'state', details: { answers: [] }, occurred: '2024-03-02T00:00:00Z' }, // not a take
        ],
      }),
    );
    expect(errand.kind).toBe('QUIZ');
    expect(errand.quiz).toEqual({
      quizId: '2',
      quizTitle: 'Math quiz',
      questionCount: 4,
      shuffle: true,
      submissionCount: 2,
      lastSubmission: { id: '', submittedAt: '2024-03-01T00:00:00Z', totalCount: 4, score: 0.75 },
    });
    expect(errand.tasks).toEqual([]);
    expect(errand.progress).toBe(0.75); // the last submission's score
  });

  it('QUIZ: degrades a missing quiz link to the legacy empties', () => {
    const errand = toErrandDetail(
      detailSources({
        assignment: row({ kinds: ['quiz-take'], legacyId: '11' }),
        quizRows: [
          // Present, but not referenced by the ticket.
          {
            id: 'q-2',
            kinds: ['quiz'],
            name: 'Math quiz',
            legacyId: '2',
            created: 'c',
            updated: 'u',
          },
        ],
      }),
    );
    expect(errand.quiz).toBeUndefined();
    expect(errand.progress).toBe(0);
  });

  it('HABIT: derives the streaks from the tick records (newest first, longest run)', () => {
    const errand = toErrandDetail(
      detailSources({
        assignment: row({ kinds: ['habit'], legacyId: '11' }),
        records: [
          {
            id: 'h2',
            event: 'completion',
            details: { streak: 2, proofPostId: '77' },
            occurred: '2024-05-02T08:00:00Z',
          },
          {
            id: 'h1',
            event: 'completion',
            details: { streak: 1 },
            occurred: '2024-05-01T08:00:00Z',
          },
          {
            id: 'h0',
            event: 'completion',
            details: { streak: 9 },
            occurred: '2024-04-01T08:00:00Z',
          },
          {
            id: 'noise',
            event: 'score',
            details: { score: 1, total: 1 },
            occurred: '2024-05-03T08:00:00Z',
          },
        ],
      }),
    );
    expect(errand.kind).toBe('HABIT');
    expect(errand.habit).toEqual({
      currentStreak: 2, // the newest tick's recorded streak
      longestStreak: 2, // 2024-05-01 → 2024-05-02 (the 2024-04-01 tick is a separate run)
      lastCompletedAt: '2024-05-02',
      doneToday: false, // none of the ticks is today (2024 dates, a 2026 clock)
      proofPostId: '77',
    });
    expect(errand.progress).toBe(0); // not done today
  });

  it('HABIT: degrades a ticket with no ticks to the legacy null habit', () => {
    const errand = toErrandDetail(
      detailSources({
        assignment: row({ kinds: ['habit'], legacyId: '11' }),
        records: [
          { id: 'r', event: 'score', details: { score: 1 }, occurred: '2024-05-03T00:00:00Z' },
        ],
      }),
    );
    expect(errand.habit).toBeUndefined();
    expect(errand.progress).toBe(0);
  });

  it('picks the newest auto-report post by its marker (and ignores other errands markers)', () => {
    const reportFor11 = (id: string, legacyId: string, created: string) => ({
      id,
      kinds: ['post'],
      body: '  <!-- errand-report:11 -->',
      legacyId,
      created,
      updated: created,
    });
    const errand = toErrandDetail(
      detailSources({
        postRows: [
          basePost,
          reportFor11('pr1', '50', '2024-02-01T00:00:00Z'),
          {
            id: 'pr2',
            kinds: ['post'],
            body: 'noise <!-- errand-report:12 -->',
            legacyId: '51',
            created: '2024-03-01T00:00:00Z',
            updated: '2024-03-01T00:00:00Z',
          },
          reportFor11('pr3', '52', '2024-04-01T00:00:00Z'),
        ],
      }),
    );
    expect(errand.reportPostId).toBe('52'); // the newest marker for this errand
  });
});
