// @vitest-environment happy-dom
/**
 * Tests for the "Take a quiz" controller (`useTakeQuiz`).
 *
 * Covers: loading the sanitized questions, CHOICE multi-select, TEXT free-text,
 * the submit gating (every question must be answered), the submit payload shape
 * (CHOICE as a JSON array of labels, TEXT trimmed), and answer reset.
 * `useFetchResource` runs REAL; only `../api/quiz` is mocked.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import { quiz } from '../../api/quiz';
import { useTakeQuiz } from './useTakeQuiz';
import type { QuestionTake } from '../../types';

vi.mock('../../api/quiz', () => ({
  quiz: {
    takeQuestions: vi.fn(),
    submitQuiz: vi.fn(),
  },
}));

const takeQuestions = quiz.takeQuestions as unknown as ReturnType<typeof vi.fn>;
const submitQuiz = quiz.submitQuiz as unknown as ReturnType<typeof vi.fn>;

const questions: QuestionTake[] = [
  { id: '1', prompt: 'Which?', type: 'CHOICE', options: ['A', 'B'] },
  { id: '2', prompt: 'Define', type: 'TEXT', options: [] },
];

beforeEach(() => {
  vi.clearAllMocks();
  takeQuestions.mockResolvedValue(questions);
  submitQuiz.mockResolvedValue(undefined);
});

async function setup() {
  const view = renderHook(() => useTakeQuiz('11'));
  await waitFor(() => expect(view.result.current.questions).toEqual(questions));
  return view;
}

describe('useTakeQuiz', () => {
  it('loads the questions and starts not-submittable', async () => {
    const { result } = await setup();
    expect(takeQuestions).toHaveBeenCalledWith('11');
    expect(result.current.canSubmit).toBe(false);
  });

  it('is not submittable until every question is answered', async () => {
    const { result } = await setup();
    expect(result.current.canSubmit).toBe(false);
    act(() => result.current.toggleChoice('1', 'A'));
    expect(result.current.canSubmit).toBe(false); // still need the TEXT answer
    act(() => result.current.setTextAnswer('2', '   '));
    expect(result.current.canSubmit).toBe(false); // blank text doesn't count
    act(() => result.current.setTextAnswer('2', 'diffusion'));
    expect(result.current.canSubmit).toBe(true);
  });

  it('toggles choice selections on and off', async () => {
    const { result } = await setup();
    act(() => result.current.toggleChoice('1', 'A'));
    expect(result.current.choices['1']).toEqual(['A']);
    act(() => result.current.toggleChoice('1', 'B'));
    expect(result.current.choices['1']).toEqual(['A', 'B']);
    act(() => result.current.toggleChoice('1', 'A'));
    expect(result.current.choices['1']).toEqual(['B']);
  });

  it('submits CHOICE as a JSON array and TEXT trimmed', async () => {
    const { result } = await setup();
    act(() => result.current.toggleChoice('1', 'A'));
    act(() => result.current.toggleChoice('1', 'B'));
    act(() => result.current.setTextAnswer('2', '  diffusion '));

    let ok = false;
    await act(async () => {
      ok = await result.current.submit();
    });
    expect(ok).toBe(true);
    expect(submitQuiz).toHaveBeenCalledTimes(1);
    expect(submitQuiz).toHaveBeenCalledWith('11', [
      { questionId: '1', answer: JSON.stringify(['A', 'B']) },
      { questionId: '2', answer: 'diffusion' },
    ]);
  });

  it('resets the answers', async () => {
    const { result } = await setup();
    act(() => result.current.toggleChoice('1', 'A'));
    act(() => result.current.setTextAnswer('2', 'x'));
    expect(result.current.canSubmit).toBe(true);
    act(() => result.current.resetAnswers());
    expect(result.current.choices).toEqual({});
    expect(result.current.textAnswers).toEqual({});
    expect(result.current.canSubmit).toBe(false);
  });
});

describe('useTakeQuiz (ORDER questions)', () => {
  const orderQuestions: QuestionTake[] = [
    { id: '3', prompt: 'Put in order', type: 'ORDER', options: ['B', 'A', 'C'] },
  ];

  async function setupOrder() {
    takeQuestions.mockResolvedValue(orderQuestions);
    const view = renderHook(() => useTakeQuiz('11'));
    await waitFor(() => expect(view.result.current.questions).toEqual(orderQuestions));
    return view;
  }

  it('seeds the working order from the (shuffled) options and allows reordering', async () => {
    const { result } = await setupOrder();
    expect(result.current.orders['3']).toEqual(['B', 'A', 'C']);
    act(() => result.current.moveOrderItem('3', 0, 1));
    expect(result.current.orders['3']).toEqual(['A', 'B', 'C']);
    act(() => result.current.moveOrderItem('3', 2, -1));
    expect(result.current.orders['3']).toEqual(['A', 'C', 'B']);
  });

  it('ignores out-of-range moves', async () => {
    const { result } = await setupOrder();
    act(() => result.current.moveOrderItem('3', 0, -1));
    act(() => result.current.moveOrderItem('3', 2, 1));
    expect(result.current.orders['3']).toEqual(['B', 'A', 'C']);
  });

  it('is submittable with the seeded order and submits the chosen sequence', async () => {
    const { result } = await setupOrder();
    expect(result.current.canSubmit).toBe(true);
    act(() => result.current.moveOrderItem('3', 0, 1));
    let ok = false;
    await act(async () => {
      ok = await result.current.submit();
    });
    expect(ok).toBe(true);
    expect(submitQuiz).toHaveBeenCalledWith('11', [
      { questionId: '3', answer: JSON.stringify(['A', 'B', 'C']) },
    ]);
  });

  it('resets the orders back to a fresh (server-shuffled) sequence', async () => {
    const { result } = await setupOrder();
    act(() => result.current.moveOrderItem('3', 0, 1));
    expect(result.current.orders['3']).toEqual(['A', 'B', 'C']);
    act(() => result.current.resetAnswers());
    expect(result.current.orders['3']).toEqual(['B', 'A', 'C']);
    expect(result.current.canSubmit).toBe(true);
  });
});

describe('useTakeQuiz (MATCH questions)', () => {
  const matchQuestions: QuestionTake[] = [
    { id: '4', prompt: 'Connect them', type: 'MATCH', options: ['dog', 'cat', 'bark', 'meow'] },
  ];

  async function setupMatch() {
    takeQuestions.mockResolvedValue(matchQuestions);
    const view = renderHook(() => useTakeQuiz('11'));
    await waitFor(() => expect(view.result.current.questions).toEqual(matchQuestions));
    return view;
  }

  it('starts not-submittable with no pairs made', async () => {
    const { result } = await setupMatch();
    expect(result.current.canSubmit).toBe(false);
  });

  it('becomes submittable once at least one pair is made', async () => {
    const { result } = await setupMatch();
    expect(result.current.canSubmit).toBe(false);
    act(() => result.current.setMatch('4', 'dog', 'bark'));
    expect(result.current.matches['4']).toEqual({ dog: 'bark' });
    expect(result.current.canSubmit).toBe(true);
  });

  it('re-pairs when a side is reused and unlinks the displaced pair', async () => {
    const { result } = await setupMatch();
    act(() => result.current.setMatch('4', 'dog', 'bark'));
    act(() => result.current.setMatch('4', 'cat', 'bark'));
    expect(result.current.matches['4']).toEqual({ cat: 'bark' });
    act(() => result.current.setMatch('4', 'cat', 'meow'));
    expect(result.current.matches['4']).toEqual({ cat: 'meow' });
  });

  it('unmatch removes a single pair', async () => {
    const { result } = await setupMatch();
    act(() => result.current.setMatch('4', 'dog', 'bark'));
    act(() => result.current.setMatch('4', 'cat', 'meow'));
    act(() => result.current.unmatch('4', 'dog'));
    expect(result.current.matches['4']).toEqual({ cat: 'meow' });
  });

  it('clearMatches clears all pairs for the question', async () => {
    const { result } = await setupMatch();
    act(() => result.current.setMatch('4', 'dog', 'bark'));
    act(() => result.current.setMatch('4', 'cat', 'meow'));
    act(() => result.current.clearMatches('4'));
    expect(result.current.matches['4']).toEqual({});
    expect(result.current.canSubmit).toBe(false);
  });

  it('submits the pairs as a JSON array of left-right pairs', async () => {
    const { result } = await setupMatch();
    act(() => result.current.setMatch('4', 'dog', 'bark'));
    act(() => result.current.setMatch('4', 'cat', 'meow'));
    let ok = false;
    await act(async () => {
      ok = await result.current.submit();
    });
    expect(ok).toBe(true);
    const payload = submitQuiz.mock.calls[0][1] as { questionId: string; answer: string }[];
    const answer = JSON.parse(payload[0].answer) as string[][];
    expect(new Set(answer.map((p) => JSON.stringify(p)))).toEqual(
      new Set([JSON.stringify(['dog', 'bark']), JSON.stringify(['cat', 'meow'])]),
    );
  });

  it('resetAnswers clears the matches', async () => {
    const { result } = await setupMatch();
    act(() => result.current.setMatch('4', 'dog', 'bark'));
    act(() => result.current.resetAnswers());
    expect(result.current.matches).toEqual({});
    expect(result.current.canSubmit).toBe(false);
  });
});

describe('useTakeQuiz (SORT questions)', () => {
  const sortQuestions: QuestionTake[] = [
    {
      id: '5',
      prompt: 'Sort the animals',
      type: 'SORT',
      options: ['cat', 'dog', 'koi'],
      bins: ['mammals', 'fish'],
    },
  ];

  async function setupSort() {
    takeQuestions.mockResolvedValue(sortQuestions);
    const view = renderHook(() => useTakeQuiz('11'));
    await waitFor(() => expect(view.result.current.questions).toEqual(sortQuestions));
    return view;
  }

  it('starts not-submittable with no cards placed', async () => {
    const { result } = await setupSort();
    expect(result.current.canSubmit).toBe(false);
  });

  it('becomes submittable once at least one card is placed', async () => {
    const { result } = await setupSort();
    act(() => result.current.placeCard('5', 'cat', 'mammals'));
    expect(result.current.sortPlacements['5']).toEqual({ cat: 'mammals' });
    expect(result.current.canSubmit).toBe(true);
  });

  it('several cards may share an area and a card lives in exactly one place', async () => {
    const { result } = await setupSort();
    act(() => result.current.placeCard('5', 'cat', 'mammals'));
    act(() => result.current.placeCard('5', 'dog', 'mammals'));
    expect(result.current.sortPlacements['5']).toEqual({ cat: 'mammals', dog: 'mammals' });
    // Re-placing the same card MOVES it (no double placement).
    act(() => result.current.placeCard('5', 'cat', 'fish'));
    expect(result.current.sortPlacements['5']).toEqual({ cat: 'fish', dog: 'mammals' });
  });

  it('unplaceCard returns a card to the stack', async () => {
    const { result } = await setupSort();
    act(() => result.current.placeCard('5', 'cat', 'mammals'));
    act(() => result.current.placeCard('5', 'dog', 'mammals'));
    act(() => result.current.unplaceCard('5', 'cat'));
    expect(result.current.sortPlacements['5']).toEqual({ dog: 'mammals' });
  });

  it('clearSort returns every card to the stack', async () => {
    const { result } = await setupSort();
    act(() => result.current.placeCard('5', 'cat', 'mammals'));
    act(() => result.current.placeCard('5', 'koi', 'fish'));
    act(() => result.current.clearSort('5'));
    expect(result.current.sortPlacements['5']).toEqual({});
    expect(result.current.canSubmit).toBe(false);
  });

  it('submits the placements as a JSON array of card-area pairs', async () => {
    const { result } = await setupSort();
    act(() => result.current.placeCard('5', 'cat', 'mammals'));
    act(() => result.current.placeCard('5', 'dog', 'mammals'));
    let ok = false;
    await act(async () => {
      ok = await result.current.submit();
    });
    expect(ok).toBe(true);
    const payload = submitQuiz.mock.calls[0][1] as { questionId: string; answer: string }[];
    const answer = JSON.parse(payload[0].answer) as string[][];
    expect(new Set(answer.map((p) => JSON.stringify(p)))).toEqual(
      new Set([JSON.stringify(['cat', 'mammals']), JSON.stringify(['dog', 'mammals'])]),
    );
  });

  it('resetAnswers returns all cards to the stack', async () => {
    const { result } = await setupSort();
    act(() => result.current.placeCard('5', 'cat', 'mammals'));
    act(() => result.current.resetAnswers());
    expect(result.current.sortPlacements).toEqual({});
    expect(result.current.canSubmit).toBe(false);
  });
});
