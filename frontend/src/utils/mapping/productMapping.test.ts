/**
 * The 5-table → legacy-shape adapters (refactor plan step 5.3, quiz list slice):
 * the raw product rows narrow to the `Quiz`/`Subject` shapes the list page renders,
 * the ids re-bind through the `legacyId` bridge, and a missing or malformed section
 * degrades to the legacy null/empty value instead of failing the list.
 */
import { describe, it, expect } from 'vitest';
import type { Occasion, Post, Product, Quiz, Subject } from '../../types';
import { toOccasion, toOccasions, toPosts, toQuizzes, toSubjects } from './productMapping';

const SUBJECT_UUID = '11111111-1111-4111-8111-111111111111';

const subjectRow: Product = {
  id: SUBJECT_UUID,
  kinds: ['subject'],
  name: 'Physics',
  body: null,
  authors: [1],
  subjects: null,
  references: null,
  specs: { color: '#f59e0b', order: 1, parent: false },
  legacyId: '5',
  created: '2026-01-01T00:00:00Z',
  updated: '2026-01-01T00:00:00Z',
};

const quizRow: Product = {
  id: '22222222-2222-4222-8222-222222222222',
  kinds: ['quiz'],
  name: 'Alpha bank',
  body: null,
  authors: [1],
  subjects: [SUBJECT_UUID],
  references: {
    members: [
      { id: '33333333-3333-4333-8333-333333333333', order: 1 },
      { id: '44444444-4444-4444-8444-444444444444', order: 2 },
    ],
  },
  specs: {},
  legacyId: '7',
  created: '2026-01-02T00:00:00Z',
  updated: '2026-01-02T00:00:00Z',
};

describe('toQuizzes', () => {
  it('narrows the raw sections into the legacy Quiz shape', () => {
    const [quiz] = toQuizzes([quizRow], [subjectRow]);
    expect(quiz).toEqual({
      id: '7', // the legacy bridge id — the page navigates/deletes by it
      title: 'Alpha bank',
      subjectId: '5', // the subject's legacy id (badge + lookups)
      subjectName: 'Physics',
      questionCount: 2, // references.members' length
    } satisfies Quiz);
  });

  it('degrades to the legacy empty values when the sections are missing', () => {
    const bare: Product = {
      id: '55555555-5555-4555-8555-555555555555',
      kinds: ['quiz'],
      legacyId: '9',
      created: '2026-01-01T00:00:00Z',
      updated: '2026-01-01T00:00:00Z',
    };
    const [quiz] = toQuizzes([bare], []);
    expect(quiz).toEqual({ id: '9', title: '', subjectId: '', subjectName: '', questionCount: 0 });
  });

  it('falls back to the product uuid when the row has no legacy bridge id', () => {
    const unmapped: Product = { ...quizRow, legacyId: null };
    const [quiz] = toQuizzes([unmapped], [subjectRow]);
    expect(quiz.id).toBe('22222222-2222-4222-8222-222222222222'); // the uuid is still navigable
    expect(quiz.title).toBe('Alpha bank'); // the row is still listed
  });

  it('tolerates a malformed members section', () => {
    const malformed: Product = { ...quizRow, references: { members: 'oops' } };
    const [quiz] = toQuizzes([malformed], [subjectRow]);
    expect(quiz.questionCount).toBe(0);
  });
});

describe('toSubjects', () => {
  it('narrows the subject specs into the badge shape', () => {
    const [subject] = toSubjects([subjectRow]);
    expect(subject).toEqual({
      id: '5',
      name: 'Physics',
      color: '#f59e0b',
      orderNumber: 1,
      parent: false,
    } satisfies Subject);
  });

  it('falls back to the product uuid when a subject row has no legacy bridge id', () => {
    const unmapped: Product = { ...subjectRow, legacyId: null };
    expect(toSubjects([unmapped])).toEqual([
      { id: SUBJECT_UUID, name: 'Physics', color: '#f59e0b', orderNumber: 1, parent: false },
    ]);
  });

  it('degrades to undefined when the spec sections are absent', () => {
    const bare: Product = {
      id: '66666666-6666-4666-8666-666666666666',
      kinds: ['subject'],
      name: 'Maths',
      legacyId: '6',
      created: '2026-01-01T00:00:00Z',
      updated: '2026-01-01T00:00:00Z',
    };
    const [subject] = toSubjects([bare]);
    expect(subject).toEqual({
      id: '6',
      name: 'Maths',
      color: undefined,
      orderNumber: undefined,
      parent: undefined,
    });
  });
});

// The home-feed adapter (step 5.3, slice 2)
const postRow: Product = {
  id: '77777777-7777-4777-8777-777777777777',
  kinds: ['post'],
  name: 'Homework',
  body: 'Do **chapter** 3.',
  authors: [1],
  authorName: 'Carol',
  subjects: [SUBJECT_UUID],
  references: null,
  specs: {},
  legacyId: '12',
  created: '2026-01-05T00:00:00Z',
  updated: '2026-01-06T00:00:00Z',
};

const reportRow: Product = {
  ...postRow,
  id: '88888888-8888-4888-8888-888888888888',
  body: '<!-- errand-report:5 -->\n## [Errand](/errands/5) stats\n\n1 of 1 done (100%)',
  legacyId: '33',
};

const commentRow: Product = {
  ...postRow,
  id: '99999999-9999-4999-8999-999999999999',
  body: '[Re](/posts/42)\n\nNice work!',
  legacyId: '44',
};

describe('toPosts', () => {
  it('narrows the raw sections into the legacy Post shape', () => {
    const [post] = toPosts([postRow], [subjectRow]);
    expect(post).toEqual({
      id: '12', // the legacy bridge id — the card navigates/deletes by it
      title: 'Homework',
      content: 'Do **chapter** 3.',
      subjectId: '5', // the subject's legacy id (badge + lookups)
      subjectName: 'Physics',
      authorId: 1, // the first author id
      authorName: 'Carol', // the server-resolved display name
      excerpt: 'Do chapter 3.', // markdown stripped
      createdAt: '2026-01-05T00:00:00Z',
      updatedAt: '2026-01-06T00:00:00Z',
      isErrandReport: false,
      isComment: false,
      commentParentKind: undefined,
      commentParentId: undefined,
    } satisfies Post);
  });

  it('drops errand reports and comments by default (the legacy feed parity)', () => {
    const posts = toPosts([postRow, reportRow, commentRow], [subjectRow]);
    expect(posts.map((p) => p.id)).toEqual(['12']);
  });

  it('keeps reports and comments when the toggles are on, and flags them', () => {
    const posts = toPosts([postRow, reportRow, commentRow], [subjectRow], {
      includeErrandReports: true,
      includeComments: true,
    });
    expect(posts.map((p) => p.id)).toEqual(['12', '33', '44']);
    const [normal, report, comment] = posts;
    expect(report.isErrandReport).toBe(true);
    expect(comment.isComment).toBe(true);
    expect(comment.commentParentKind).toBe('post');
    expect(comment.commentParentId).toBe('42');
    expect(normal.isErrandReport).toBe(false);
    expect(normal.isComment).toBe(false);
  });

  it('resolves the comment parent for errands and occasions (the ReGrammar targets)', () => {
    const errandComment: Product = { ...postRow, body: '[Re](/errands/7)\n\ndone', legacyId: '55' };
    const occasionComment: Product = {
      ...postRow,
      body: '[Re](/schedule/occasion?occasionId=9)\n\nseen it',
      legacyId: '66',
    };
    const [a, b] = toPosts([errandComment, occasionComment], [], { includeComments: true });
    expect(a.commentParentKind).toBe('errand');
    expect(a.commentParentId).toBe('7');
    expect(b.commentParentKind).toBe('occasion');
    expect(b.commentParentId).toBe('9');
  });

  it('treats a mid-body [Re](...) link as no comment (the backend anchor parity)', () => {
    const midBody: Product = { ...postRow, body: 'Hello\n\n[Re](/posts/5)', legacyId: '77' };
    const posts = toPosts([midBody], []); // comments are off by default
    expect(posts).toHaveLength(1);
    expect(posts[0].isComment).toBe(false);
  });

  it('degrades to the legacy empty values when the sections are missing', () => {
    const bare: Product = {
      id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
      kinds: ['post'],
      name: 'Bare',
      legacyId: '88',
      created: '2026-01-01T00:00:00Z',
      updated: '2026-01-01T00:00:00Z',
    };
    const [post] = toPosts([bare], []);
    expect(post).toMatchObject({
      id: '88',
      title: 'Bare',
      content: '',
      subjectId: undefined,
      subjectName: '',
      authorName: undefined,
      excerpt: '',
      isErrandReport: false,
      isComment: false,
    });
  });

  it('falls back to the product uuid when the row has no legacy bridge id', () => {
    const unmapped: Product = { ...postRow, legacyId: null };
    const [post] = toPosts([unmapped], [subjectRow]);
    expect(post.id).toBe('77777777-7777-4777-8777-777777777777'); // the uuid is still navigable
    expect(post.title).toBe('Homework'); // the row is still listed
  });
});

const occasionRow: Product = {
  id: '99999999-9999-4999-8999-999999999999',
  kinds: ['occasion'],
  name: 'Family dinner',
  body: 'Bring dessert.',
  authors: [1],
  subjects: [SUBJECT_UUID],
  references: null,
  specs: {
    start: '2026-11-16T12:00:00Z',
    end: '2026-11-16T14:00:00Z',
    allDay: false,
    color: '#4a90d9',
    location: 'Kitchen',
  },
  legacyId: '3',
  created: '2026-11-01T00:00:00Z',
  updated: '2026-11-02T00:00:00Z',
};

describe('toOccasions', () => {
  it('narrows the occasion specs into the legacy Occasion shape', () => {
    const [occasion] = toOccasions([occasionRow], [subjectRow]);
    expect(occasion).toEqual({
      id: '3', // the legacy bridge id — the schedule navigates by it
      title: 'Family dinner',
      description: 'Bring dessert.', // the body (the legacy wire's description is the post content)
      location: 'Kitchen',
      startAt: '2026-11-16T12:00:00Z',
      endAt: '2026-11-16T14:00:00Z',
      color: '#4a90d9',
      subjectId: '5', // the subject's legacy id
      createdAt: '2026-11-01T00:00:00Z',
      updatedAt: '2026-11-02T00:00:00Z',
    } satisfies Occasion);
  });

  it('degrades to the legacy empty values when the spec sections are missing', () => {
    const bare: Product = {
      id: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb',
      kinds: ['occasion'],
      name: 'No window',
      legacyId: '8',
      created: '2026-01-01T00:00:00Z',
      updated: '2026-01-01T00:00:00Z',
    };
    const [occasion] = toOccasions([bare], []);
    expect(occasion).toEqual({
      id: '8',
      title: 'No window',
      description: '',
      location: '',
      startAt: '', // occasionToTimeEvents then yields no events for it
      endAt: '',
      color: undefined,
      subjectId: undefined,
      createdAt: '2026-01-01T00:00:00Z',
      updatedAt: '2026-01-01T00:00:00Z',
    });
  });

  it('tolerates a malformed specs section', () => {
    const malformed: Product = { ...occasionRow, specs: { start: 42, end: true } };
    const [occasion] = toOccasions([malformed], []);
    expect(occasion.startAt).toBe('');
    expect(occasion.endAt).toBe('');
    expect(occasion.color).toBeUndefined();
  });

  it('falls back to the product uuid when the row has no legacy bridge id', () => {
    const unmapped: Product = { ...occasionRow, legacyId: null };
    const [occasion] = toOccasions([unmapped], [subjectRow]);
    expect(occasion.id).toBe('99999999-9999-4999-8999-999999999999'); // the uuid is still navigable
    expect(occasion.title).toBe('Family dinner'); // the row is still listed
  });
});

describe("toOccasion (the detail/edit pages' single-row read, slice 4)", () => {
  it('narrows the by-legacy-id row the same way the list adapter does', () => {
    expect(toOccasion(occasionRow, [subjectRow])).toEqual(
      toOccasions([occasionRow], [subjectRow])[0],
    );
  });

  it('degrades to no subject badge when no subject rows are given', () => {
    const occasion = toOccasion(occasionRow);
    expect(occasion.id).toBe('3');
    expect(occasion.subjectId).toBeUndefined();
  });
});
