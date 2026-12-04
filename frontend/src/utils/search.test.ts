// Unit tests for the pure search helpers (run in a plain node environment).
import { describe, expect, it } from 'vitest';
import type { SearchHit, SearchResponse, SearchType } from '../types';
import { filterByType, sortByRecency, toHits } from './search';

const response = {
  posts: {
    items: [
      {
        id: 1,
        title: 'Photosynthesis notes',
        content: 'Light reactions',
        subjectId: '100',
        subjectName: 'Science',
        createdAt: '2026-01-02T09:00:00Z',
      },
    ],
    hasMore: false,
  },
  errands: {
    items: [
      {
        id: 10,
        title: 'Weekly maths drill',
        description: 'Chapter 3',
        kind: 'QUIZ',
        dueAt: '2026-02-01T00:00:00Z',
        subjectName: 'Maths',
        createdAt: '2026-01-20T09:00:00Z',
        updatedAt: '2026-01-25T09:00:00Z',
      },
    ],
    hasMore: false,
  },
  occasions: {
    items: [
      {
        id: 20,
        title: 'Lab day',
        description: 'Bring kit',
        location: 'Room 2',
        color: 'blue',
        startAt: '2026-03-10T10:00:00Z',
        endAt: '2026-03-10T12:00:00Z',
      },
    ],
    hasMore: false,
  },
  quizzes: {
    items: [{ id: 30, title: 'Fractions bank', subjectName: 'Maths', questionCount: 4 }],
    hasMore: false,
  },
  questions: {
    items: [
      {
        id: 31,
        quizId: 30,
        prompt: 'What is 1/2 + 1/4?',
        options: [{ text: '3/4' }, { text: '2/4' }],
      },
    ],
    hasMore: false,
  },
  tasks: {
    items: [{ id: 32, errandId: 10, text: 'Finish the fractions drill' }],
    hasMore: false,
  },
  answers: {
    items: [{ id: 33, name: 'What is 1/2 + 1/4?', value: '3/4', questionId: 31, quizId: 30 }],
    hasMore: false,
  },
  proofs: {
    items: [{ id: 34, name: 'Daily reading', note: 'Read chapter 2', evidencePostId: 1 }],
    hasMore: false,
  },
  assignments: {
    items: [
      {
        id: 35,
        name: 'Fractions drill',
        kinds: ['quiz'],
        created: '2026-01-05T09:00:00Z',
        updated: '2026-01-06T09:00:00Z',
      },
    ],
    hasMore: false,
  },
  records: {
    items: [
      {
        id: 36,
        event: 'quiz.answered',
        details: { score: 3, max: 4 },
        occurred: '2026-01-07T09:00:00Z',
      },
    ],
    hasMore: false,
  },
} as unknown as SearchResponse;

function one(partial: Partial<SearchHit>): SearchHit {
  return {
    type: 'post',
    id: '1',
    title: 'Title',
    excerpt: 'x',
    meta: '',
    recency: '2026-01-01T00:00:00Z',
    link: '/posts/1',
    ...partial,
  };
}

describe('toHits', () => {
  it('flattens all domains into hits', () => {
    const hits = toHits(response);
    expect(hits).toHaveLength(10);
    expect(hits.map((h) => h.type)).toEqual([
      'post',
      'errand',
      'occasion',
      'quiz',
      'question',
      'task',
      'answer',
      'proof',
      'assignment',
      'record',
    ]);
    expect(hits[0].link).toBe('/posts/1');
    expect(hits[1].link).toBe('/errands/10');
    expect(hits[0].subjectName).toBe('Science');
    expect(hits[0].subjectId).toBe('100');
    expect(hits[2].link).toBe('/schedule/occasion?occasionId=20');
    expect(hits[3].link).toBe('/quiz/30');
    expect(hits[4].link).toBe('/quiz/30');
    expect(hits[4].excerpt).toBe('3/4 | 2/4');
    expect(hits[5].link).toBe('/errands/10');
    expect(hits[6].link).toBe('/quiz/30');
    expect(hits[7].link).toBe('/posts/1');
    expect(hits[8].link).toBeUndefined();
    expect(hits[9].link).toBeUndefined();
    expect(hits[9].excerpt).toContain('score');
  });

  it('keeps the visible label of markdown links in the excerpt', () => {
    const single = {
      posts: {
        items: [
          {
            id: 1,
            title: 'T',
            content: 'See [docs](http://x) now',
            subjectName: '',
            createdAt: '2026-01-01T00:00:00Z',
          },
        ],
        hasMore: false,
      },
      errands: { items: [], hasMore: false },
      occasions: { items: [], hasMore: false },
    } as unknown as SearchResponse;
    expect(toHits(single)[0].excerpt).toBe('See docs now');
  });

  it('strips HTML comments, headings and checkbox markup from an autopost excerpt', () => {
    const content =
      '<!-- errand-report:5 -->\n## [Errand](/errands/5) stats\n\nDue: 2024-01-15\n\n3 of 5 done (60%) — [Errand](/errands/5)\n\n- [x] Task one\n- [ ] Task two — [Proof](/posts/123)';
    const single = {
      posts: {
        items: [
          {
            id: 1,
            title: 'Autopost',
            content,
            isErrandReport: true,
            subjectName: '',
            createdAt: '2026-01-01T00:00:00Z',
          },
        ],
        hasMore: false,
      },
      errands: { items: [], hasMore: false },
      occasions: { items: [], hasMore: false },
    } as unknown as SearchResponse;
    const excerpt = toHits(single)[0].excerpt;
    expect(excerpt).not.toMatch(/<!--/);
    expect(excerpt).not.toMatch(/##/);
    expect(excerpt).not.toMatch(/\[[ x]\]/);
    expect(excerpt).toContain('3 of 5 done');
    expect(excerpt).toContain('Task two');
  });

  it('returns an empty list for empty sections', () => {
    const empty = {
      posts: { items: [], hasMore: false },
      errands: { items: [], hasMore: false },
      occasions: { items: [], hasMore: false },
    } as unknown as SearchResponse;
    expect(toHits(empty)).toEqual([]);
  });
});

describe('filterByType', () => {
  const hits = [one({ type: 'post' }), one({ type: 'errand' }), one({ type: 'occasion' })];
  it('keeps only the selected types', () => {
    expect(filterByType(hits, new Set<SearchType>(['post', 'occasion']))).toHaveLength(2);
  });
  it('returns nothing when the set is empty', () => {
    expect(filterByType(hits, new Set<SearchType>())).toHaveLength(0);
  });
});

describe('sortByRecency', () => {
  it('orders newest first', () => {
    const hits = [
      one({ recency: '2026-01-01T00:00:00Z' }),
      one({ recency: '2026-03-01T00:00:00Z' }),
      one({ recency: '2026-02-01T00:00:00Z' }),
    ];
    expect(sortByRecency(hits).map((h) => h.recency)).toEqual([
      '2026-03-01T00:00:00Z',
      '2026-02-01T00:00:00Z',
      '2026-01-01T00:00:00Z',
    ]);
  });
});
