// @vitest-environment happy-dom
/**
 * Tests for the `QuizSection` quiz panel (a QUIZ errand):
 *   - sealed (assignee): the picker + link form are hidden; the summary +
 *     the 🚀 submit icon button + the ⤢ fullscreen icon button + the inline take form
 *     remain;
 *   - canLink (edit mode): the picker + link/re-link form is shown and the
 *     quiz list is fetched; view mode (no canLink) hides it and skips the
 *     fetch;
 *   - the inline 🚀 submit posts the answers, calls `onSubmitted`, and the
 *     form resets for a retake.
 * `useFetchResource` runs real; only `../../api/quiz` is mocked.
 */
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { render, screen, cleanup, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter, Routes, Route, useLocation } from 'react-router-dom';
import { quiz } from '../../api/quiz';
import QuizSection from './QuizSection';
import type { ErrandQuiz } from '../../types';

vi.mock('../../hooks/core/usePageLayout', () => ({
  usePageLayout: () => ({
    columns: 2,
    maxWidth: 1200,
    style: { maxWidth: '1200px' },
    setColumns: vi.fn(),
  }),
}));
vi.mock('../../api/quiz', () => ({
  quiz: {
    getQuizzes: vi.fn(),
    linkQuiz: vi.fn(),
    takeQuestions: vi.fn(),
    submitQuiz: vi.fn(),
  },
}));

const getQuizzes = quiz.getQuizzes as unknown as ReturnType<typeof vi.fn>;
const takeQuestions = quiz.takeQuestions as unknown as ReturnType<typeof vi.fn>;
const submitQuiz = quiz.submitQuiz as unknown as ReturnType<typeof vi.fn>;

const linkedQuiz: ErrandQuiz = {
  quizId: '3',
  quizTitle: 'Biology',
  questionCount: 1,
  submissionCount: 0,
  lastSubmission: null,
};

const question = {
  id: '1',
  prompt: 'Pick the cell',
  type: 'CHOICE',
  options: ['nucleus', 'ribosome'],
};

beforeEach(() => {
  vi.clearAllMocks();
  getQuizzes.mockResolvedValue([]);
  takeQuestions.mockResolvedValue([question]);
  submitQuiz.mockResolvedValue(undefined);
});

afterEach(() => cleanup());

/** Reports the current router path so a navigation assertion has something to read. */
function LocationSpy() {
  const { pathname } = useLocation();
  return <span data-testid="loc">{pathname}</span>;
}

/** Render the section under a router + a path spy (navigation assertions). */
function renderAt(opts: { initialQuiz: ErrandQuiz | null; sealed?: boolean; canLink?: boolean }) {
  return render(
    <MemoryRouter initialEntries={['/errands/11']}>
      <Routes>
        <Route
          path="*"
          element={
            <>
              <QuizSection
                errandId="11"
                initialQuiz={opts.initialQuiz}
                sealed={opts.sealed}
                canLink={opts.canLink}
              />
              <LocationSpy />
            </>
          }
        />
      </Routes>
    </MemoryRouter>,
  );
}

describe('QuizSection', () => {
  it('sealed: shows summary + 🚀 submit + fullscreen + inline form, hides the picker', async () => {
    render(
      <MemoryRouter>
        <QuizSection errandId="11" initialQuiz={linkedQuiz} sealed />
      </MemoryRouter>,
    );
    expect(await screen.findByRole('button', { name: 'Take fullscreen' })).toBeTruthy();
    expect(screen.queryByLabelText('Select a quiz')).toBeNull();
    // The inline take form loaded the errand's question.
    const firstCard = await screen.findByText('1. Pick the cell');
    // The inline cards honor the user's layout columns (mocked to 2) and
    // render in the shared masonry grid (a [data-mg-idx] wrapper per card).
    const grid = firstCard.closest('[data-mg-idx]')?.parentElement?.parentElement;
    expect(grid?.children.length).toBe(2);
    expect(takeQuestions).toHaveBeenCalledWith('11');
    // The 🚀 submit icon button (like the take page header) is present,
    // disabled until every question is answered.
    const submitBtn = (await screen.findByRole('button', {
      name: 'Submit answers',
    })) as HTMLButtonElement;
    expect(submitBtn.disabled).toBe(true);
  });

  it('sealed with prior submissions: labels it "Retake fullscreen"', async () => {
    render(
      <MemoryRouter>
        <QuizSection
          errandId="11"
          initialQuiz={{
            ...linkedQuiz,
            submissionCount: 2,
            lastSubmission: {
              id: '1',
              submittedAt: '2026-01-01T00:00:00Z',
              totalCount: 5,
              score: 0.8,
            },
          }}
          sealed
        />
      </MemoryRouter>,
    );
    expect(await screen.findByRole('button', { name: 'Retake fullscreen' })).toBeTruthy();
  });

  it('edit mode (canLink): shows the quiz picker + link form', async () => {
    getQuizzes.mockResolvedValue([{ id: 3, title: 'Biology', questionCount: 1 }]);
    render(
      <MemoryRouter>
        <QuizSection errandId="11" initialQuiz={linkedQuiz} canLink />
      </MemoryRouter>,
    );
    expect(await screen.findByLabelText('Select a quiz')).toBeTruthy();
    expect(await screen.findByText('Re-link quiz')).toBeTruthy();
    expect(getQuizzes).toHaveBeenCalled();
  });

  it('view mode (no canLink): hides the picker + link form', async () => {
    render(
      <MemoryRouter>
        <QuizSection errandId="11" initialQuiz={linkedQuiz} canLink={false} />
      </MemoryRouter>,
    );
    // The linked-quiz summary + inline form are still there…
    expect(await screen.findByRole('button', { name: 'Take fullscreen' })).toBeTruthy();
    // …but the picker / re-link form is an edit-mode thing.
    expect(screen.queryByLabelText('Select a quiz')).toBeNull();
    expect(screen.queryByText('Re-link quiz')).toBeNull();
    expect(getQuizzes).not.toHaveBeenCalled();
  });

  it('no linked quiz: says so', async () => {
    render(
      <MemoryRouter>
        <QuizSection errandId="11" initialQuiz={null} sealed />
      </MemoryRouter>,
    );
    expect(await screen.findByText('No quiz linked yet.')).toBeTruthy();
    expect(screen.queryByLabelText('Select a quiz')).toBeNull();
    expect(takeQuestions).not.toHaveBeenCalled();
  });

  it('inline 🚀 submit: posts the answers, refreshes, resets for a retake', async () => {
    const onSubmitted = vi.fn();
    render(
      <MemoryRouter>
        <QuizSection
          errandId="11"
          initialQuiz={linkedQuiz}
          canLink={false}
          onSubmitted={onSubmitted}
        />
      </MemoryRouter>,
    );

    const checkbox = await screen.findByLabelText('nucleus');
    fireEvent.click(checkbox);
    fireEvent.click(await screen.findByRole('button', { name: 'Submit answers' }));

    await waitFor(() => {
      expect(submitQuiz).toHaveBeenCalledWith('11', [{ questionId: '1', answer: '["nucleus"]' }]);
      expect(onSubmitted).toHaveBeenCalledTimes(1);
    });
    expect(await screen.findByText(/Quiz submitted/)).toBeTruthy();
  });

  it('staff: offers links to the quiz list and the linked quiz edit page', async () => {
    renderAt({ initialQuiz: linkedQuiz });
    expect(await screen.findByRole('button', { name: 'Manage quizzes' })).toBeTruthy();
    expect(await screen.findByRole('button', { name: 'Edit this quiz' })).toBeTruthy();
    // The unified header row: the section title (`Quiz:`) + the linked quiz name.
    expect(await screen.findByText('Quiz:')).toBeTruthy();
    expect(screen.getByText('Biology')).toBeTruthy();
  });

  it('staff: "Edit this quiz" navigates to the linked quiz edit page', async () => {
    renderAt({ initialQuiz: linkedQuiz });
    fireEvent.click(await screen.findByRole('button', { name: 'Edit this quiz' }));
    await waitFor(() => {
      expect(screen.getByTestId('loc').textContent).toBe('/quiz/3');
    });
  });

  it('staff: "Manage quizzes" navigates to the quiz list (even with no quiz linked)', async () => {
    renderAt({ initialQuiz: null });
    // No linked quiz, so there's no "Edit this quiz" target — only the quiz list.
    expect(screen.queryByRole('button', { name: 'Edit this quiz' })).toBeNull();
    fireEvent.click(await screen.findByRole('button', { name: 'Manage quizzes' }));
    await waitFor(() => {
      expect(screen.getByTestId('loc').textContent).toBe('/quiz');
    });
  });

  it('sealed: hides the quiz-list / edit navigation', () => {
    renderAt({ initialQuiz: linkedQuiz, sealed: true });
    expect(screen.queryByRole('button', { name: 'Manage quizzes' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Edit this quiz' })).toBeNull();
  });
});
