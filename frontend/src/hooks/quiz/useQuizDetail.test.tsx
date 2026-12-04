// @vitest-environment happy-dom
/**
 * Tests for the quiz detail page controller (`useQuizDetail`).
 *
 * Covers: loading the quiz + questions, seeding the inline-edit fields from
 * the loaded quiz (render-time seeding), the save validation/save/error paths,
 * revert, and the delete-question flow. `useFetchResource` + `useFormLifecycle`
 * run REAL; only the `../api/*` adapters are mocked.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import type { FormEvent } from 'react';
import { quiz } from '../../api/quiz';
import { subjects } from '../../api/subjects';
import { useQuizDetail } from './useQuizDetail';
import type { Quiz, Question, Subject } from '../../types';

vi.mock('../../api/quiz', () => ({
  quiz: {
    getQuiz: vi.fn(),
    getQuestions: vi.fn(),
    updateQuiz: vi.fn(),
    deleteQuestion: vi.fn(),
  },
}));
vi.mock('../../api/subjects', () => ({
  subjects: { getSubjects: vi.fn() },
}));

const quizEntity: Quiz = {
  id: '7',
  title: 'My Quiz',
  subjectId: '3',
  subjectName: 'Math',
  questionCount: 2,
};
const questions: Question[] = [
  {
    id: '100',
    quizId: '7',
    prompt: 'Q1',
    type: 'TEXT',
    options: [{ text: 'a', score: 1 }],
    scorerStrategy: 'PARTIAL_CREDIT',
  },
  {
    id: '101',
    quizId: '7',
    prompt: 'Q2',
    type: 'CHOICE',
    options: [
      { text: 'a', score: 1 },
      { text: 'b', score: 0 },
    ],
    scorerStrategy: 'ALL_OR_NOTHING',
  },
];
const subjectList: Subject[] = [{ id: '3', name: 'Math' }];

const getQuiz = quiz.getQuiz as unknown as ReturnType<typeof vi.fn>;
const listQuestions = quiz.getQuestions as unknown as ReturnType<typeof vi.fn>;
const updateQuiz = quiz.updateQuiz as unknown as ReturnType<typeof vi.fn>;
const deleteQuestion = quiz.deleteQuestion as unknown as ReturnType<typeof vi.fn>;
const getSubjects = subjects.getSubjects as unknown as ReturnType<typeof vi.fn>;

const formEvent = () => ({ preventDefault() {} }) as unknown as FormEvent;

beforeEach(() => {
  vi.clearAllMocks();
  getQuiz.mockResolvedValue(quizEntity);
  listQuestions.mockResolvedValue(questions);
  updateQuiz.mockResolvedValue(quizEntity);
  deleteQuestion.mockResolvedValue(undefined);
  getSubjects.mockResolvedValue(subjectList);
});

async function setup() {
  const view = renderHook(() => useQuizDetail('7'));
  await waitFor(() => expect(view.result.current.loading).toBe(false));
  return view;
}

describe('useQuizDetail', () => {
  it('loads the quiz + questions and seeds the inline-edit fields', async () => {
    const { result } = await setup();
    expect(getQuiz).toHaveBeenCalledWith('7');
    expect(listQuestions).toHaveBeenCalledWith('7');
    expect(result.current.quiz).toBe(quizEntity);
    expect(result.current.questions).toEqual(questions);
    expect(result.current.subjects).toEqual(subjectList);
    await waitFor(() => expect(result.current.title).toBe('My Quiz'));
    expect(result.current.subjectId).toBe('3');
  });

  it('blocks save when the title is blank', async () => {
    const { result } = await setup();
    act(() => result.current.setTitle('   '));
    act(() => result.current.handleSave(formEvent()));
    expect(result.current.saveError).toMatch(/title/i);
    expect(updateQuiz).not.toHaveBeenCalled();
  });

  it('saves the title and refetches on success', async () => {
    const { result } = await setup();
    act(() => result.current.setTitle('Renamed'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(updateQuiz).toHaveBeenCalledTimes(1));
    expect(updateQuiz).toHaveBeenCalledWith('7', expect.objectContaining({ title: 'Renamed' }));
    await waitFor(() => expect(listQuestions).toHaveBeenCalledTimes(2)); // refetch after save
  });

  it('reports a save error when the update fails', async () => {
    updateQuiz.mockRejectedValue(new Error('nope'));
    const { result } = await setup();
    act(() => result.current.setTitle('Renamed'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(result.current.saveError).toBeTruthy());
  });

  it('reverts the inline-edit fields back to the loaded quiz', async () => {
    const { result } = await setup();
    act(() => result.current.setTitle('drifted'));
    act(() => result.current.handleRevert());
    expect(result.current.title).toBe('My Quiz');
  });

  it('deletes a question and clears the target on confirm', async () => {
    const { result } = await setup();
    act(() => result.current.setDeleteTarget(questions[0]));
    expect(result.current.deleteTarget).toBe(questions[0]);
    await act(async () => {
      await result.current.handleConfirmDelete();
    });
    expect(deleteQuestion).toHaveBeenCalledWith('100');
    expect(result.current.deleteTarget).toBeNull();
  });
});
