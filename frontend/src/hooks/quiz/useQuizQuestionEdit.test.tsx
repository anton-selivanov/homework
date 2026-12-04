// @vitest-environment happy-dom
/**
 * Tests for the create / edit question hook (`useQuizQuestionEdit`).
 *
 * Create mode (`isNew: true`) exercises the CHOICE validation rules (≥2 options,
 * the all-or-nothing "needs a fully-correct option" rule) and the TEXT branch;
 * edit mode (`isNew: false`) exercises loading + seeding the form and the
 * not-found path.
 * `useFetchResource` + `useFormLifecycle` run REAL; only `../api/quiz` is mocked.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import type { FormEvent } from 'react';
import { quiz } from '../../api/quiz';
import { useQuizQuestionEdit } from './useQuizQuestionEdit';
import type { Question } from '../../types';

vi.mock('../../api/quiz', () => ({
  quiz: {
    getQuestions: vi.fn(),
    createQuestion: vi.fn(),
    updateQuestion: vi.fn(),
  },
}));

const listQuestions = quiz.getQuestions as unknown as ReturnType<typeof vi.fn>;
const addQuestion = quiz.createQuestion as unknown as ReturnType<typeof vi.fn>;
const updateQuestion = quiz.updateQuestion as unknown as ReturnType<typeof vi.fn>;

const formEvent = () => ({ preventDefault() {} }) as unknown as FormEvent;

beforeEach(() => {
  vi.clearAllMocks();
  listQuestions.mockResolvedValue([]);
  addQuestion.mockResolvedValue({
    id: 500,
    quizId: '5',
    prompt: 'Q',
    type: 'TEXT',
    options: [],
    scorerStrategy: 'PARTIAL_CREDIT',
  });
  updateQuestion.mockResolvedValue({
    id: 999,
    quizId: '5',
    prompt: 'Q',
    type: 'TEXT',
    options: [],
    scorerStrategy: 'PARTIAL_CREDIT',
  });
});

const createOptions = { quizId: '5', isNew: true, questionId: undefined, onSaved: () => {} };

describe('useQuizQuestionEdit (create)', () => {
  it('defaults to a blank CHOICE question that cannot be saved', () => {
    const { result } = renderHook(() => useQuizQuestionEdit(createOptions));
    expect(result.current.type).toBe('CHOICE');
    expect(result.current.prompt).toBe('');
    expect(result.current.scorerStrategy).toBe('PARTIAL_CREDIT');
    expect(result.current.canSave).toBe(false);
  });

  it('blocks a CHOICE question with fewer than two filled options', () => {
    const { result } = renderHook(() => useQuizQuestionEdit(createOptions));
    act(() => result.current.setPrompt('2 + 2 = ?'));
    act(() => result.current.setItemText(0, '3'));
    act(() => result.current.handleSave(formEvent()));
    expect(result.current.saveError).toMatch(/at least two options/i);
    expect(addQuestion).not.toHaveBeenCalled();
  });

  it('blocks an all-or-nothing question with no fully-correct option', () => {
    const { result } = renderHook(() => useQuizQuestionEdit(createOptions));
    act(() => result.current.setPrompt('2 + 2 = ?'));
    act(() => result.current.setScorerStrategy('ALL_OR_NOTHING'));
    act(() => result.current.setItemText(0, '3'));
    act(() => result.current.setItemScore(0, 0.5));
    act(() => result.current.setItemText(1, '4'));
    act(() => result.current.setItemScore(1, 0.5));
    act(() => result.current.handleSave(formEvent()));
    expect(result.current.saveError).toMatch(/fully-correct/i);
    expect(addQuestion).not.toHaveBeenCalled();
  });

  it('saves a valid CHOICE question and fires onSaved', async () => {
    const onSaved = vi.fn();
    const { result } = renderHook(() => useQuizQuestionEdit({ ...createOptions, onSaved }));
    act(() => result.current.setPrompt('2 + 2 = ?'));
    act(() => result.current.setItemText(0, '3'));
    act(() => result.current.setItemScore(0, 0));
    act(() => result.current.setItemText(1, '4'));
    act(() => result.current.setItemScore(1, 1));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(addQuestion).toHaveBeenCalledTimes(1));
    expect(addQuestion).toHaveBeenCalledWith('5', {
      prompt: '2 + 2 = ?',
      type: 'CHOICE',
      options: [
        { text: '3', score: 0 },
        { text: '4', score: 1 },
      ],
      scorerStrategy: 'PARTIAL_CREDIT',
    });
    expect(onSaved).toHaveBeenCalledTimes(1);
  });

  it('saves a TEXT question with its keywords', async () => {
    const { result } = renderHook(() => useQuizQuestionEdit(createOptions));
    act(() => result.current.setPrompt('Define osmosis'));
    act(() => result.current.setType('TEXT'));
    act(() => result.current.setItemText(0, 'solvent'));
    act(() => result.current.setItemScore(0, 1));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(addQuestion).toHaveBeenCalledTimes(1));
    const payload = addQuestion.mock.calls[0][1];
    expect(payload.prompt).toBe('Define osmosis');
    expect(payload.type).toBe('TEXT');
    expect(payload.options).toEqual([{ text: 'solvent', score: 1 }]);
    expect(payload.scorerStrategy).toBe('PARTIAL_CREDIT');
  });

  it('adds and removes items', () => {
    const { result } = renderHook(() => useQuizQuestionEdit(createOptions));
    expect(result.current.items).toHaveLength(2);
    act(() => result.current.addItem());
    expect(result.current.items).toHaveLength(3);
    act(() => result.current.removeItem(2));
    expect(result.current.items).toHaveLength(2);
  });
});

describe('useQuizQuestionEdit (ORDER)', () => {
  it('switching to ORDER resets best-pick to partial credit', () => {
    const { result } = renderHook(() => useQuizQuestionEdit(createOptions));
    act(() => result.current.setScorerStrategy('BEST_PICK'));
    act(() => result.current.setType('ORDER'));
    expect(result.current.type).toBe('ORDER');
    expect(result.current.scorerStrategy).toBe('PARTIAL_CREDIT');
  });

  it('reorders items with moveItem (clamped at the ends)', () => {
    const { result } = renderHook(() => useQuizQuestionEdit(createOptions));
    act(() => result.current.setItemText(0, 'egg'));
    act(() => result.current.setItemText(1, 'adult'));
    act(() => result.current.moveItem(1, -1));
    expect(result.current.items.map((i) => i.text)).toEqual(['adult', 'egg']);
    act(() => result.current.moveItem(0, -1)); // clamped at the top
    act(() => result.current.moveItem(1, 1)); // clamped at the bottom
    expect(result.current.items.map((i) => i.text)).toEqual(['adult', 'egg']);
  });

  it('blocks an ORDER question with fewer than two filled items', () => {
    const { result } = renderHook(() => useQuizQuestionEdit(createOptions));
    act(() => result.current.setPrompt('Lifecycle?'));
    act(() => result.current.setType('ORDER'));
    act(() => result.current.setItemText(0, 'egg'));
    act(() => result.current.handleSave(formEvent()));
    expect(result.current.saveError).toMatch(/at least two items/i);
    expect(addQuestion).not.toHaveBeenCalled();
  });

  it('saves an ORDER question keeping the sequence with neutral weights', async () => {
    const { result } = renderHook(() => useQuizQuestionEdit(createOptions));
    act(() => result.current.setPrompt('Lifecycle?'));
    act(() => result.current.setType('ORDER'));
    act(() => result.current.setItemText(0, 'egg'));
    act(() => result.current.setItemScore(0, 0.2));
    act(() => result.current.setItemText(1, 'larva'));
    act(() => result.current.setItemScore(1, 0.3));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(addQuestion).toHaveBeenCalledTimes(1));
    const payload = addQuestion.mock.calls[0][1];
    expect(payload.type).toBe('ORDER');
    expect(payload.options).toEqual([
      { text: 'egg', score: 1 },
      { text: 'larva', score: 1 },
    ]);
  });

  it('allows an all-or-nothing ORDER question without 1.0 weights', async () => {
    const { result } = renderHook(() => useQuizQuestionEdit(createOptions));
    act(() => result.current.setPrompt('Lifecycle?'));
    act(() => result.current.setType('ORDER'));
    act(() => result.current.setScorerStrategy('ALL_OR_NOTHING'));
    act(() => result.current.setItemText(0, 'egg'));
    act(() => result.current.setItemScore(0, 0));
    act(() => result.current.setItemText(1, 'larva'));
    act(() => result.current.setItemScore(1, 0));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(addQuestion).toHaveBeenCalledTimes(1));
    const payload = addQuestion.mock.calls[0][1];
    expect(payload.scorerStrategy).toBe('ALL_OR_NOTHING');
    expect(payload.options).toEqual([
      { text: 'egg', score: 1 },
      { text: 'larva', score: 1 },
    ]);
  });
});

describe('useQuizQuestionEdit (edit)', () => {
  it('reports notFound when the question no longer exists', async () => {
    listQuestions.mockResolvedValue([
      {
        id: 1,
        quizId: '5',
        prompt: 'other',
        type: 'TEXT',
        options: [],
        scorerStrategy: 'PARTIAL_CREDIT',
      },
    ]);
    const { result } = renderHook(() =>
      useQuizQuestionEdit({ quizId: '5', isNew: false, questionId: '999', onSaved: () => {} }),
    );
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.notFound).toBe(true);
  });

  it('seeds the form from the loaded question and saves via updateQuestion', async () => {
    const onSaved = vi.fn();
    const existing: Question = {
      id: '999',
      quizId: '5',
      prompt: 'Old prompt',
      type: 'CHOICE',
      options: [
        { text: 'a', score: 1 },
        { text: 'b', score: 0 },
      ],
      scorerStrategy: 'ALL_OR_NOTHING',
    };
    listQuestions.mockResolvedValue([existing]);
    const view = renderHook(() =>
      useQuizQuestionEdit({ quizId: '5', isNew: false, questionId: '999', onSaved }),
    );
    await waitFor(() => expect(view.result.current.loading).toBe(false));
    await waitFor(() => expect(view.result.current.prompt).toBe('Old prompt'));
    expect(view.result.current.type).toBe('CHOICE');
    expect(view.result.current.scorerStrategy).toBe('ALL_OR_NOTHING');
    expect(view.result.current.items).toEqual([
      { text: 'a', score: 1 },
      { text: 'b', score: 0 },
    ]);

    act(() => view.result.current.setPrompt('New prompt'));
    act(() => view.result.current.handleSave(formEvent()));
    await waitFor(() => expect(updateQuestion).toHaveBeenCalledTimes(1));
    expect(updateQuestion).toHaveBeenCalledWith(
      '999',
      expect.objectContaining({ prompt: 'New prompt' }),
    );
    expect(addQuestion).not.toHaveBeenCalled();
    expect(onSaved).toHaveBeenCalledTimes(1);
  });
});

describe('useQuizQuestionEdit (MATCH questions)', () => {
  it('saves matchPairs and ignores options for MATCH questions', async () => {
    addQuestion.mockResolvedValue({});
    const { result } = renderHook(() =>
      useQuizQuestionEdit({ isNew: true, quizId: '7', questionId: undefined, onSaved: () => {} }),
    );
    act(() => {
      result.current.setPrompt('Pair them');
      result.current.setType('MATCH');
      result.current.setPairLeft(0, 'dog');
      result.current.setPairRight(0, 'bark');
      result.current.setPairLeft(1, 'cat');
      result.current.setPairRight(1, 'meow');
    });
    expect(result.current.canSave).toBe(true);
    act(() => result.current.handleSave());
    await waitFor(() => expect(addQuestion).toHaveBeenCalledTimes(1));
    const [quizId, payload] = addQuestion.mock.calls[0] as [string, Record<string, unknown>];
    expect(quizId).toBe('7');
    expect(payload.matchPairs).toEqual([
      { left: 'dog', right: 'bark' },
      { left: 'cat', right: 'meow' },
    ]);
    expect(payload.options).toEqual([]);
  });

  it('refuses to save a MATCH question with fewer than two complete pairs', async () => {
    addQuestion.mockResolvedValue({});
    const { result } = renderHook(() =>
      useQuizQuestionEdit({ isNew: true, quizId: '7', questionId: undefined, onSaved: () => {} }),
    );
    act(() => {
      result.current.setPrompt('Pair them');
      result.current.setType('MATCH');
      result.current.setPairLeft(0, 'dog');
      result.current.setPairRight(0, 'bark');
    });
    expect(result.current.canSave).toBe(false);
    act(() => result.current.handleSave());
    expect(addQuestion).not.toHaveBeenCalled();
    expect(result.current.saveError).toMatch(/two complete pairs/);
  });
});

describe('useQuizQuestionEdit (SORT questions)', () => {
  it('saves the card→area pairs (duplicate areas allowed) via matchPairs', async () => {
    addQuestion.mockResolvedValue({});
    const { result } = renderHook(() =>
      useQuizQuestionEdit({ isNew: true, quizId: '7', questionId: undefined, onSaved: () => {} }),
    );
    act(() => {
      result.current.setPrompt('Sort the animals');
      result.current.setType('SORT');
      result.current.setPairLeft(0, 'cat');
      result.current.setPairRight(0, 'mammals');
      result.current.setPairLeft(1, 'koi');
      result.current.setPairRight(1, 'fish');
    });
    // + Card & area → a third card into the SAME area (the normal SORT shape).
    act(() => {
      result.current.addPair();
      result.current.setPairLeft(2, 'dog');
      result.current.setPairRight(2, 'mammals');
    });
    expect(result.current.canSave).toBe(true);
    act(() => result.current.handleSave());
    await waitFor(() => expect(addQuestion).toHaveBeenCalledTimes(1));
    const [quizId, payload] = addQuestion.mock.calls[0] as [string, Record<string, unknown>];
    expect(quizId).toBe('7');
    expect(payload.type).toBe('SORT');
    expect(payload.matchPairs).toEqual([
      { left: 'cat', right: 'mammals' },
      { left: 'koi', right: 'fish' },
      { left: 'dog', right: 'mammals' },
    ]);
    expect(payload.options).toEqual([]);
  });

  it('refuses to save a SORT question with fewer than two complete pairs', async () => {
    addQuestion.mockResolvedValue({});
    const { result } = renderHook(() =>
      useQuizQuestionEdit({ isNew: true, quizId: '7', questionId: undefined, onSaved: () => {} }),
    );
    act(() => {
      result.current.setPrompt('Sort');
      result.current.setType('SORT');
      result.current.setPairLeft(0, 'cat');
      result.current.setPairRight(0, 'mammals');
    });
    expect(result.current.canSave).toBe(false);
    act(() => result.current.handleSave());
    expect(addQuestion).not.toHaveBeenCalled();
    expect(result.current.saveError).toMatch(/two complete card → area pairs/);
  });

  it('refuses to save a SORT question whose cards all go into one area', async () => {
    addQuestion.mockResolvedValue({});
    const { result } = renderHook(() =>
      useQuizQuestionEdit({ isNew: true, quizId: '7', questionId: undefined, onSaved: () => {} }),
    );
    act(() => {
      result.current.setPrompt('Sort');
      result.current.setType('SORT');
      result.current.setPairLeft(0, 'cat');
      result.current.setPairRight(0, 'mammals');
      result.current.setPairLeft(1, 'dog');
      result.current.setPairRight(1, 'mammals');
    });
    act(() => result.current.handleSave());
    expect(addQuestion).not.toHaveBeenCalled();
    expect(result.current.saveError).toMatch(/two distinct areas/);
  });

  it('fixes BEST_PICK when the type is switched to SORT', async () => {
    const { result } = renderHook(() =>
      useQuizQuestionEdit({ isNew: true, quizId: '7', questionId: undefined, onSaved: () => {} }),
    );
    act(() => result.current.setScorerStrategy('BEST_PICK'));
    act(() => result.current.setType('SORT'));
    expect(result.current.scorerStrategy).toBe('PARTIAL_CREDIT');
  });
});
