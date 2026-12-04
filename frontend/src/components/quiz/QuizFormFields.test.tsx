// @vitest-environment happy-dom
/**
 * Smoke tests for the shared quiz create/edit fields (`QuizFormFields`).
 *
 * Presentational over the `useQuizForm` field contract, so plain props
 * (no hooks, no API) are enough. Guards the required subject picker (a
 * disabled "Select a subject…" placeholder in both create and edit — no
 * "(optional)" hint, no "No subject" option) and the field wiring.
 */
import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen, cleanup, fireEvent } from '@testing-library/react';
import QuizFormFields from './QuizFormFields';
import type { Subject } from '../../types';

const subjects: Subject[] = [{ id: '3', name: 'Biology', color: '#123456' }];

function renderFields(overrides: Partial<Record<string, unknown>> = {}) {
  const props = {
    subjects,
    title: '',
    setTitle: vi.fn(),
    subjectId: '' as string,
    setSubjectId: vi.fn(),
    ...overrides,
  };
  return render(<QuizFormFields {...props} />);
}

afterEach(cleanup);

describe('QuizFormFields', () => {
  it('renders the title input and the subject picker with the subject options', () => {
    renderFields();
    expect(screen.getByLabelText('Title')).toBeTruthy();
    expect(screen.getByRole('option', { name: 'Biology' })).toBeTruthy();
  });

  it('create: shows a disabled "Select a subject…" placeholder and no "(optional)" hint', () => {
    renderFields({ isCreate: true });
    expect(screen.getByRole('option', { name: 'Select a subject…' })).toBeTruthy();
    expect(screen.queryByRole('option', { name: 'No subject' })).toBeNull();
    expect(screen.queryByText('(optional)')).toBeNull();
  });

  it('edit (default): the subject stays required — placeholder, no "No subject" option, no "(optional)" hint', () => {
    renderFields();
    expect(screen.getByRole('option', { name: 'Select a subject…' })).toBeTruthy();
    expect(screen.queryByRole('option', { name: 'No subject' })).toBeNull();
    expect(screen.queryByText('(optional)')).toBeNull();
  });

  it('wires the title input and the subject select to the setters', () => {
    const setTitle = vi.fn();
    const setSubjectId = vi.fn();
    renderFields({ setTitle, setSubjectId });
    fireEvent.change(screen.getByLabelText('Title'), { target: { value: 'Biology — unit 1' } });
    expect(setTitle).toHaveBeenCalledWith('Biology — unit 1');
    fireEvent.change(screen.getByRole('combobox', { name: /Subject/ }), { target: { value: '3' } });
    expect(setSubjectId).toHaveBeenCalledWith('3');
  });
});
