// @vitest-environment happy-dom
/**
 * Tests for the presentational `QuestionList` (the quiz's question list, shown
 * on the quiz detail page).
 *
 * Plain props (no hooks, no API): asserts the list renders each question (type
 * badge, scoring strategy, prompt, and CHOICE options with their scores), shows
 * the empty state, and that the per-question Edit / Delete actions live behind
 * the shared `ui/MoreMenu` — a labelled ⋯ trigger whose menu items are wired
 * to `onEdit` / `onDelete`.
 */
import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen, cleanup, fireEvent } from '@testing-library/react';
import QuestionList from './QuestionList';
import type { Question } from '../../types';

const choiceQuestion: Question = {
  id: '7',
  quizId: '1',
  prompt: 'What is the powerhouse of the cell?',
  type: 'CHOICE',
  options: [
    { text: 'The mitochondria', score: 1 },
    { text: 'The nucleus', score: 0 },
  ],
  scorerStrategy: 'BEST_PICK',
};

const textQuestion: Question = {
  id: '8',
  quizId: '1',
  prompt: 'Explain osmosis.',
  type: 'TEXT',
  scorerStrategy: 'PARTIAL_CREDIT',
};

afterEach(cleanup);

describe('QuestionList', () => {
  it('renders the count and each question (type, strategy, prompt, options)', () => {
    render(<QuestionList questions={[choiceQuestion]} onEdit={() => {}} onDelete={() => {}} />);
    // The count is a nested <span> badge, so assert it via the heading's
    // accessible name (getByText only sees direct text nodes).
    expect(screen.getByRole('heading', { level: 2, name: 'Questions (1)' })).toBeTruthy();
    expect(screen.getByText('CHOICE')).toBeTruthy();
    expect(screen.getByText('BEST PICK')).toBeTruthy();
    expect(screen.getByText('What is the powerhouse of the cell?')).toBeTruthy();
    expect(screen.getByText('The mitochondria')).toBeTruthy();
    expect(screen.getByText('1.00')).toBeTruthy();
  });

  it('shows the empty state when there are no questions', () => {
    render(<QuestionList questions={[]} onEdit={() => {}} onDelete={() => {}} />);
    // The shared `SectionHeader` omits the "(N)" badge when the count is 0 —
    // the `EmptyState` below carries the "no questions" meaning.
    expect(screen.getByText('Questions')).toBeTruthy();
    expect(screen.getByText(/No questions yet/)).toBeTruthy();
  });

  it('omits the score for a TEXT question with no options', () => {
    render(<QuestionList questions={[textQuestion]} onEdit={() => {}} onDelete={() => {}} />);
    expect(screen.queryByText('1.00')).toBeNull();
    expect(screen.getByText('PARTIAL CREDIT')).toBeTruthy();
  });

  it('wires the per-question Edit / Delete menu items to onEdit / onDelete', () => {
    const onEdit = vi.fn();
    const onDelete = vi.fn();
    render(<QuestionList questions={[choiceQuestion]} onEdit={onEdit} onDelete={onDelete} />);
    const trigger = () =>
      screen.getByRole('button', { name: `Question: ${choiceQuestion.prompt}` });
    fireEvent.click(trigger());
    fireEvent.click(screen.getByRole('menuitem', { name: 'Edit' }));
    expect(onEdit).toHaveBeenCalledWith(choiceQuestion);
    // The menu closes after a choice — reopen it for Delete.
    fireEvent.click(trigger());
    fireEvent.click(screen.getByRole('menuitem', { name: 'Delete' }));
    expect(onDelete).toHaveBeenCalledWith(choiceQuestion);
  });

  it('renders the actions as the shared MoreMenu: labelled ⋯ trigger + Edit/Delete items', () => {
    render(<QuestionList questions={[choiceQuestion]} onEdit={() => {}} onDelete={() => {}} />);
    const trigger = screen.getByRole('button', { name: `Question: ${choiceQuestion.prompt}` });
    expect(trigger.getAttribute('type')).toBe('button');
    expect(trigger.getAttribute('aria-haspopup')).toBe('menu');
    expect(trigger.getAttribute('title')).toBe(`Question: ${choiceQuestion.prompt}`);
    // Closed by default; the items appear once the menu is opened.
    expect(screen.queryByRole('menuitem', { name: 'Edit' })).toBeNull();
    fireEvent.click(trigger);
    expect(screen.getByRole('menuitem', { name: 'Edit' })).toBeTruthy();
    expect(screen.getByRole('menuitem', { name: 'Delete' })).toBeTruthy();
  });
});
