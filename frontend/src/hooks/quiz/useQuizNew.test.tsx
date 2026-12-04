// @vitest-environment happy-dom
/**
 * Tests for the create-quiz form hook (`useQuizNew`).
 *
 * Create-only: validates the title **and** subject (both required — the backend
 * enforces `@NotNull` on `subjectId`), then calls `quiz.createQuiz` and fires
 * `onCreated`. `useFormLifecycle` runs REAL; only the `../api/*` adapters are
 * mocked.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import type { FormEvent } from 'react';
import { quiz } from '../../api/quiz';
import { subjects } from '../../api/subjects';
import { useQuizNew } from './useQuizNew';
import type { Quiz, Subject } from '../../types';

vi.mock('../../api/quiz', () => ({
  quiz: { createQuiz: vi.fn() },
}));
vi.mock('../../api/subjects', () => ({
  subjects: { getSubjects: vi.fn() },
}));

const createdQuiz: Quiz = {
  id: '42',
  title: 'New',
  subjectId: '3',
  subjectName: 'Math',
  questionCount: 0,
};
const subjectList: Subject[] = [{ id: '3', name: 'Math' }];

const createQuiz = quiz.createQuiz as unknown as ReturnType<typeof vi.fn>;
const getSubjects = subjects.getSubjects as unknown as ReturnType<typeof vi.fn>;

const formEvent = () => ({ preventDefault() {} }) as unknown as FormEvent;

beforeEach(() => {
  vi.clearAllMocks();
  createQuiz.mockResolvedValue(createdQuiz);
  getSubjects.mockResolvedValue(subjectList);
});

describe('useQuizNew', () => {
  it('starts unsaved and not saveable with an empty title', () => {
    const { result } = renderHook(() => useQuizNew(() => {}));
    expect(result.current.title).toBe('');
    expect(result.current.canSave).toBe(false);
  });

  it('loads subjects and becomes saveable once a title and subject are set', async () => {
    const { result } = renderHook(() => useQuizNew(() => {}));
    await waitFor(() => expect(result.current.subjects).toEqual(subjectList));
    expect(getSubjects).toHaveBeenCalledTimes(1);
    act(() => result.current.setTitle('My new quiz'));
    expect(result.current.canSave).toBe(false); // a title alone is not enough — a subject is required
    act(() => result.current.setSubjectId('3'));
    expect(result.current.canSave).toBe(true);
  });

  it('blocks save on a blank title', () => {
    const { result } = renderHook(() => useQuizNew(() => {}));
    act(() => result.current.handleSave(formEvent()));
    expect(result.current.saveError).toMatch(/title/i);
    expect(createQuiz).not.toHaveBeenCalled();
  });

  it('creates the quiz with the selected subject and calls onCreated', async () => {
    const onCreated = vi.fn();
    const { result } = renderHook(() => useQuizNew(onCreated));
    act(() => result.current.setTitle('My new quiz'));
    act(() => result.current.setSubjectId('3'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(createQuiz).toHaveBeenCalledTimes(1));
    expect(createQuiz).toHaveBeenCalledWith({ title: 'My new quiz', subjectId: '3' });
    expect(onCreated).toHaveBeenCalledWith('42');
  });

  it('blocks save when no subject is selected', () => {
    const { result } = renderHook(() => useQuizNew(() => {}));
    act(() => result.current.setTitle('Solo'));
    act(() => result.current.handleSave(formEvent()));
    expect(result.current.saveError).toMatch(/subject/i);
    expect(createQuiz).not.toHaveBeenCalled();
  });

  it('reports an error when creation fails and does not fire onCreated', async () => {
    createQuiz.mockRejectedValue(new Error('nope'));
    const onCreated = vi.fn();
    const { result } = renderHook(() => useQuizNew(onCreated));
    act(() => result.current.setTitle('Solo'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(result.current.saveError).toBeTruthy());
    expect(onCreated).not.toHaveBeenCalled();
  });
});
