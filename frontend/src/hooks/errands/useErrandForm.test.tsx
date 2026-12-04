// @vitest-environment happy-dom
/**
 * Tests for the shared errand create/edit form hook (`useErrandForm`).
 *
 * Create (`errand` omitted) and edit (`errand` provided) share this hook — the
 * same one `ErrandCreator` and the `ErrandDetail` page both drive. Covers the
 * create defaults, the edit seed, the local validation (incl. the 6-field cron
 * check), the save flows (createErrand / updateErrand), `canSave`, and `reset`.
 * `useFetchResource` / `useFormLifecycle` / `useSeedWhenLoaded` run REAL; only
 * the `../api/*` adapters are mocked.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import type { FormEvent, ReactNode } from 'react';
import { errands } from '../../api/errands';
import { subjects } from '../../api/subjects';
import { users } from '../../api/users';
import { useErrandForm } from './useErrandForm';
import { localDateStr } from '../../utils/timezone';
import type { Errand, UserRef, Subject } from '../../types';
import type { UsePostMediaManagerReturn } from '../posts/usePostMediaManager';
import { MediaContentProvider } from '../../context/MediaContentProvider';
import { useMediaContent } from '../../context/MediaContentContext';

vi.mock('../../api/errands', () => ({
  errands: {
    createErrand: vi.fn(),
    updateErrand: vi.fn(),
  },
}));
vi.mock('../../api/subjects', () => ({
  subjects: { getSubjects: vi.fn() },
}));
vi.mock('../../api/users', () => ({
  users: { getStaffUsers: vi.fn() },
}));

const errand: Errand = {
  id: '11',
  title: 'Groceries',
  description: 'Buy things',
  kind: 'SIMPLE',
  isRecurring: false,
  createdAt: '2024-01-01T00:00:00Z',
  updatedAt: '2024-01-01T00:00:00Z',
  tasks: [
    { id: '21', text: 'Milk', done: false },
    { id: '22', text: 'Eggs', done: true },
  ],
};
const staff: UserRef[] = [{ id: 5, username: 'Carol', role: 'EDITOR' }];
const subjectsList: Subject[] = [{ id: '7', name: 'Math' }];

const create = errands.createErrand as unknown as ReturnType<typeof vi.fn>;
const update = errands.updateErrand as unknown as ReturnType<typeof vi.fn>;
const getSubjects = subjects.getSubjects as unknown as ReturnType<typeof vi.fn>;
const getStaffUsers = users.getStaffUsers as unknown as ReturnType<typeof vi.fn>;

const formEvent = () => ({ preventDefault() {} }) as unknown as FormEvent;

// A mock media manager — only the members `useErrandForm` reads are exercised.
const makeMediaManager = () =>
  ({
    totalMediaCount: 0,
    pending: { items: [], uploadAll: vi.fn().mockResolvedValue('') },
    server: { reload: vi.fn() },
  }) as unknown as UsePostMediaManagerReturn;

// The description body lives in MediaContentContext — render hooks inside it.
const mediaWrapper = ({ children }: { children: ReactNode }) => (
  <MediaContentProvider>{children}</MediaContentProvider>
);

function renderForm(options: { errand?: Errand | null; onSaved?: () => void }) {
  return renderHook(
    () =>
      useErrandForm({
        errand: options.errand,
        onSaved: options.onSaved,
        mediaManager: makeMediaManager(),
      }),
    { wrapper: mediaWrapper },
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  create.mockResolvedValue({ id: 99 } as unknown as Errand);
  update.mockResolvedValue(errand);
  getSubjects.mockResolvedValue(subjectsList);
  getStaffUsers.mockResolvedValue(staff);
});

describe('useErrandForm (create)', () => {
  it('starts with the create defaults', async () => {
    const { result } = renderForm({});
    expect(result.current.isEditing).toBe(false);
    expect(result.current.title).toBe('');
    expect(result.current.kind).toBe('SIMPLE');
    expect(result.current.dueDate).toBe(localDateStr());
    await waitFor(() => expect(result.current.assignees).toStrictEqual(staff));
    await waitFor(() => expect(result.current.subjects).toStrictEqual(subjectsList));
  });

  it('requires a title and a subject before it is saveable', async () => {
    const { result } = renderForm({});
    await waitFor(() => expect(result.current.subjects).toStrictEqual(subjectsList));
    expect(result.current.canSave).toBe(false);
    act(() => result.current.setTitle('New errand'));
    expect(result.current.canSave).toBe(false); // title alone — a subject is still required on create
    act(() => result.current.setSubjectId('7'));
    expect(result.current.canSave).toBe(true);
  });

  it('blocks save when no subject is selected', () => {
    const { result } = renderForm({});
    act(() => result.current.setTitle('Solo'));
    act(() => result.current.handleSave(formEvent()));
    expect(create).not.toHaveBeenCalled();
    expect(result.current.saveError).toMatch(/subject/i);
  });

  it('blocks save when the title is blank', () => {
    const { result } = renderForm({});
    act(() => result.current.setSubjectId('7'));
    act(() => result.current.handleSave(formEvent()));
    expect(create).not.toHaveBeenCalled();
    expect(result.current.saveError).toMatch(/title/i);
  });

  it('creates the errand and fires onSaved', async () => {
    const onSaved = vi.fn();
    const { result } = renderForm({ onSaved });
    act(() => result.current.setTitle('New errand'));
    act(() => result.current.setSubjectId('7'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(create).toHaveBeenCalledTimes(1));
    expect(create).toHaveBeenCalledWith(
      expect.objectContaining({ title: 'New errand', subjectId: '7', kind: 'SIMPLE' }),
    );
    expect(onSaved).toHaveBeenCalledTimes(1);
  });
});

describe('useErrandForm (edit)', () => {
  it('seeds the form from the errand (incl. the description body in context)', async () => {
    const onSaved = vi.fn();
    const mediaManager = makeMediaManager();
    // The description body lives in MediaContentContext, so seed it (via
    // useErrandForm) and expose the live content from the same provider.
    function useSeeded() {
      const form = useErrandForm({ errand, onSaved, mediaManager });
      const { content } = useMediaContent();
      return { form, content };
    }
    const { result } = renderHook(() => useSeeded(), { wrapper: mediaWrapper });
    await waitFor(() => expect(result.current.form.title).toBe(errand.title));
    expect(result.current.form.isEditing).toBe(true);
    await waitFor(() => expect(result.current.content).toBe(errand.description));
    expect(result.current.form.kind).toBe(errand.kind);
    expect(result.current.form.isRecurring).toBe(false);
    await waitFor(() => expect(result.current.form.assignees).toStrictEqual(staff));
    await waitFor(() => expect(result.current.form.subjects).toStrictEqual(subjectsList));
  });

  it('saves the edit (updateErrand) and fires onSaved', async () => {
    const onSaved = vi.fn();
    const { result } = renderForm({ errand, onSaved });
    await waitFor(() => expect(result.current.title).toBe(errand.title));
    act(() => result.current.setTitle('Groceries v2'));
    act(() => result.current.setKind('QUIZ'));
    act(() => result.current.setAssigneeId(5));
    act(() => result.current.setSubjectId('7'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(update).toHaveBeenCalledTimes(1));
    expect(update).toHaveBeenCalledWith('11', expect.objectContaining({ title: 'Groceries v2' }));
    const payload = update.mock.calls[0][1];
    expect(payload.kind).toBe('QUIZ');
    expect(payload.assigneeId).toBe(5);
    expect(payload.subjectId).toBe('7');
    expect(onSaved).toHaveBeenCalledTimes(1);
  });

  it('blocks save when the title is blank', async () => {
    const { result } = renderForm({ errand, onSaved: vi.fn() });
    await waitFor(() => expect(result.current.title).toBe(errand.title));
    act(() => result.current.setTitle('   '));
    act(() => result.current.handleSave(formEvent()));
    expect(update).not.toHaveBeenCalled();
    expect(result.current.saveError).toBeTruthy();
  });

  it('blocks save when a recurring errand has a malformed cron', async () => {
    const { result } = renderForm({ errand, onSaved: vi.fn() });
    await waitFor(() => expect(result.current.title).toBe(errand.title));
    act(() => result.current.setIsRecurring(true));
    act(() => result.current.setRecurrenceRule('not a cron'));
    act(() => result.current.handleSave(formEvent()));
    expect(update).not.toHaveBeenCalled();
    expect(result.current.saveError).toContain('6-field');
  });

  it('reset re-seeds the loaded values', async () => {
    const { result } = renderForm({ errand, onSaved: vi.fn() });
    await waitFor(() => expect(result.current.title).toBe(errand.title));
    act(() => result.current.setTitle('Changed'));
    act(() => result.current.setIsRecurring(true));
    act(() => result.current.setRecurrenceRule('x'));
    act(() => result.current.reset());
    expect(result.current.title).toBe(errand.title);
    expect(result.current.isRecurring).toBe(false);
    expect(result.current.recurrenceRule).toBe('');
  });
});
