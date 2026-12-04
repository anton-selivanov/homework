// @vitest-environment happy-dom
/**
 * Smoke tests for the shared errand form + task checklist components.
 *
 * Both are presentational over the documented `useErrandForm` / task-action
 * contracts, so a mock form instance (no API, no providers) is enough — the
 * tests guard the create/edit host differences and the three checklist modes
 * (sealed / view / edit).
 */
import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen, cleanup, fireEvent } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import ErrandForm from './ErrandForm';
import ErrandInfoBar from './ErrandInfoBar';
import ErrandTaskList from './ErrandTaskList';
import HabitSection from './HabitSection';
import SealedErrandView from './SealedErrandView';
import ErrandSection from './ErrandSection';
import ErrandCard from './ErrandCard';
import ErrandListToolbar from './ErrandListToolbar';
import ErrandFavouriteControls from './ErrandFavouriteControls';
import type { UseErrandFormReturn } from '../../hooks/errands/useErrandForm';
import type { Errand, ErrandTask } from '../../types';
import type { UsePostMediaManagerReturn } from '../../hooks/posts/usePostMediaManager';
import { MediaContentProvider } from '../../context/MediaContentProvider';
import { UserContext } from '../../context/UserContext';
import { SettingsProvider } from '../../context/SettingsProvider';

// No session in tests: a static user context (role null → the editor-only
// settings, e.g. items per page, stay pinned to their built-in defaults).
const userContextValue = { user: null, role: null, onLogout: vi.fn(), login: vi.fn() };

function makeForm(overrides: Partial<UseErrandFormReturn> = {}): UseErrandFormReturn {
  return {
    assignees: [{ id: 7, username: 'Carol', role: 'EDITOR' }],
    subjects: [{ id: '3', name: 'Biology', color: '#123456' }],
    title: '',
    setTitle: vi.fn(),
    kind: 'SIMPLE',
    setKind: vi.fn(),
    dueDate: '2026-01-01',
    setDueDate: vi.fn(),
    assigneeId: '',
    setAssigneeId: vi.fn(),
    subjectId: '',
    setSubjectId: vi.fn(),
    isRecurring: false,
    setIsRecurring: vi.fn(),
    recurrenceRule: '',
    setRecurrenceRule: vi.fn(),
    saving: false,
    canSave: true,
    saveError: '',
    clearErrors: vi.fn(),
    mediaUploadLoading: false,
    isEditing: false,
    handleSave: vi.fn(),
    reset: vi.fn(),
    ...overrides,
  };
}

// A mock media manager for the description editor (the real one is a React hook).
const makeMediaManager = () =>
  ({
    totalMediaCount: 0,
    pending: {
      items: [],
      isUploading: false,
      fileInputRef: { current: null },
      addFiles: vi.fn(),
      removeAt: vi.fn(),
      updateAltText: vi.fn(),
      uploadAll: vi.fn().mockResolvedValue(''),
    },
    server: { items: [], delete: vi.fn(), updateAltText: vi.fn(), reload: vi.fn() },
    cursor: { position: 0, setPosition: vi.fn(), insertMedia: vi.fn() },
    persistPost: vi.fn().mockResolvedValue(null),
  }) as unknown as UsePostMediaManagerReturn;

const mediaManager = makeMediaManager();

// `ErrandForm` reads the editor body from MediaContentContext, so render inside it.
// `SettingsProvider` reads the current role from UserContext, so it nests under
// the static user context above (no session needed in tests).
function renderForm(form: UseErrandFormReturn, onCancel?: () => void) {
  return render(
    <UserContext.Provider value={userContextValue}>
      <SettingsProvider>
        <MediaContentProvider>
          <ErrandForm form={form} mediaManager={mediaManager} onCancel={onCancel} />
        </MediaContentProvider>
      </SettingsProvider>
    </UserContext.Provider>,
  );
}

// `ErrandFavouriteControls` reads two feature hooks — mock both (no API, no
// providers): favourites enabled, an admin seeder active with the entity not yet
// captured.
vi.mock('../../hooks/favourites/useFavourite', () => ({
  useFavourite: () => ({ canFavourite: true, isFavourite: () => false, toggleFavourite: vi.fn() }),
}));
vi.mock('../../hooks/seeders/useSeederToggle', () => ({
  useSeederToggle: () => ({
    canToggle: true,
    isMember: () => false,
    toggle: vi.fn(),
    seederName: 'my-seeder',
    busy: false,
    refetch: vi.fn(),
  }),
}));

const tasks: ErrandTask[] = [
  { id: '1', text: 'Write flashcards', done: false },
  { id: '2', text: 'Review notes', done: true },
];

afterEach(cleanup);

describe('ErrandForm', () => {
  it('create mode: renders the "Create Errand" heading, all fields, and the Cancel/Save action row', () => {
    renderForm(makeForm(), () => {});
    expect(screen.getByRole('heading', { name: 'Create Errand' })).toBeTruthy();
    // `exact: false` — the shared `Field` shell appends a required `*` to the label in create mode.
    expect(screen.getByLabelText('Title', { exact: false })).toBeTruthy();
    expect(screen.getByText('Description (markdown)')).toBeTruthy();
    expect(screen.getByLabelText('Due date')).toBeTruthy();
    expect(screen.getByRole('option', { name: 'Checklist (SIMPLE)' })).toBeTruthy();
    expect(screen.getByRole('option', { name: '— default (you) —' })).toBeTruthy();
    expect(screen.getByRole('option', { name: '— select a subject —' })).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Cancel' })).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Save' })).toBeTruthy();
  });

  it('create mode: the title field is marked required (asterisk on its label)', () => {
    renderForm(makeForm());
    const input = screen.getByLabelText('Title', { exact: false }) as HTMLInputElement;
    const label = document.querySelector(`label[for="${input.id}"]`);
    // The shared `Field` shell marks a required field with a `*` on the label.
    // The form itself blocks an empty title (canSave disables Save + handleSave
    // shows a banner), so no native `required` attribute is needed on the input.
    expect(label?.textContent).toContain('*');
  });

  it('create mode: Cancel calls onCancel', () => {
    const onCancel = vi.fn();
    renderForm(makeForm(), onCancel);
    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(onCancel).toHaveBeenCalledTimes(1);
  });

  it('description: switching to the preview shows the empty-state note', () => {
    renderForm(makeForm({ isEditing: true }));
    const previewTab = screen.getByRole('tab', { name: 'Rendered preview' });
    // Source view by default: the preview tab is not yet selected.
    expect(previewTab.getAttribute('aria-selected')).toBe('false');
    // Preview view: the tab is selected and the empty-state note is shown
    // (no markdown to render yet).
    fireEvent.click(previewTab);
    expect(previewTab.getAttribute('aria-selected')).toBe('true');
    expect(screen.getByText(/Nothing to preview yet/)).toBeTruthy();
  });

  it('edit mode: heading "Edit Errand", no action row, "— none —" subject placeholder, no default-assignee option', () => {
    renderForm(makeForm({ isEditing: true, title: 'My errand' }));
    expect(screen.getByRole('heading', { name: 'Edit Errand' })).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Save' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Cancel' })).toBeNull();
    expect(screen.queryByRole('option', { name: '— default (you) —' })).toBeNull();
    expect(screen.getByRole('option', { name: '— none —' })).toBeTruthy();
    expect((screen.getByLabelText('Title') as HTMLInputElement).required).toBe(false);
  });

  it('shows the save error banner and dismisses it via clearErrors', () => {
    const clearErrors = vi.fn();
    renderForm(makeForm({ saveError: 'Give the errand a title.', clearErrors }));
    expect(screen.getByText('Give the errand a title.')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Dismiss' }));
    expect(clearErrors).toHaveBeenCalled();
  });

  it('reveals the cron input + hint when recurring is on', () => {
    renderForm(makeForm({ isRecurring: true, recurrenceRule: '0 0 8 * * *' }));
    expect(
      screen.getByLabelText('Recurrence rule (6-field cron: sec min hour day month weekday)'),
    ).toBeTruthy();
    expect(screen.getByText(/6-field cron — sec min hour day month weekday/)).toBeTruthy();
  });
});

describe('ErrandTaskList', () => {
  it('sealed mode: renders the tasks with enabled checkboxes, no delete buttons, no add row, and the note', () => {
    render(
      <ErrandTaskList
        tasks={tasks}
        checkboxEnabled
        manageable={false}
        onToggle={vi.fn()}
        emptyMessage="No tasks to complete."
        note="This checklist is sealed for you."
      />,
    );
    expect(screen.getByText('Write flashcards')).toBeTruthy();
    expect(screen.getByText('Review notes')).toBeTruthy();
    expect(screen.queryByLabelText(/^Delete task:/)).toBeNull();
    expect(screen.queryByRole('button', { name: 'Add' })).toBeNull();
    expect(screen.getByText('This checklist is sealed for you.')).toBeTruthy();
  });

  it('toggles a task when its checkbox is clicked', () => {
    const onToggle = vi.fn();
    render(
      <ErrandTaskList
        tasks={tasks}
        checkboxEnabled
        manageable={false}
        onToggle={onToggle}
        emptyMessage="none"
      />,
    );
    fireEvent.click(screen.getByRole('checkbox', { name: 'Write flashcards' }));
    expect(onToggle).toHaveBeenCalledWith(tasks[0]);
  });

  it('view mode: checkboxes are disabled and there is no delete or add row', () => {
    render(
      <ErrandTaskList
        tasks={tasks}
        checkboxEnabled={false}
        manageable={false}
        onToggle={vi.fn()}
        emptyMessage="No tasks yet."
      />,
    );
    expect(
      (screen.getByRole('checkbox', { name: 'Write flashcards' }) as HTMLInputElement).disabled,
    ).toBe(true);
    expect(screen.queryByLabelText(/^Delete task:/)).toBeNull();
    expect(screen.queryByRole('button', { name: 'Add' })).toBeNull();
  });

  it('renders the empty message when there are no tasks', () => {
    render(
      <ErrandTaskList
        tasks={[]}
        checkboxEnabled
        manageable={false}
        onToggle={vi.fn()}
        emptyMessage="No tasks yet."
      />,
    );
    expect(screen.getByText('No tasks yet.')).toBeTruthy();
  });

  it('edit mode: shows the delete buttons and the add-a-task row, and submits it', () => {
    const onRemove = vi.fn();
    const onAddTask = vi.fn();
    render(
      <ErrandTaskList
        tasks={tasks}
        checkboxEnabled
        manageable
        onToggle={vi.fn()}
        onRemove={onRemove}
        taskText=""
        onTaskTextChange={vi.fn()}
        onAddTask={onAddTask}
        emptyMessage="No tasks yet — add the first one below."
      />,
    );
    fireEvent.click(screen.getByLabelText('Delete task: Write flashcards'));
    expect(onRemove).toHaveBeenCalledWith(tasks[0]);
    expect(screen.getByRole('button', { name: 'Add' })).toBeTruthy();
    fireEvent.submit(screen.getByPlaceholderText('Add a task…').closest('form')!);
    expect(onAddTask).toHaveBeenCalled();
  });
});

describe('SealedErrandView', () => {
  function makeErrand(overrides: Partial<Errand> = {}): Errand {
    return {
      id: '123',
      title: 'Study for bio',
      description: '',
      kind: 'SIMPLE',
      isRecurring: false,
      createdAt: '2026-01-01T00:00:00Z',
      updatedAt: '2026-01-01T00:00:00Z',
      tasks: [
        { id: '1', text: 'Review notes', done: false },
        { id: '2', text: 'Quiz myself', done: true },
      ],
      ...overrides,
    };
  }

  const slots = {
    onBack: () => {},
    backLabel: 'Back',
    subjectBadge: <span>Biology</span>,
    previewToggle: null,
    previewBanner: null,
    progressPercent: 50,
    progressLabel: '1/2 tasks',
    // The `useErrandTasks` slice (the sealed view only reads the SIMPLE members).
    tasks: {
      taskText: '',
      setTaskText: vi.fn(),
      adding: false,
      taskError: '',
      dismissTaskError: vi.fn(),
      toggleTask: vi.fn(),
      removeTask: vi.fn(),
      addTask: vi.fn(),
      updateTaskWeight: vi.fn(),
      linkTaskProof: vi.fn(),
      unlinkTaskProof: vi.fn(),
    },
  };

  function renderSealed(errand: Errand) {
    return render(
      <MemoryRouter>
        <SealedErrandView errand={errand} sealedFor="you" {...slots} />
      </MemoryRouter>,
    );
  }

  it('SIMPLE: shows the title, the sealed task note, and the tasks', () => {
    renderSealed(makeErrand());
    expect(screen.getByRole('heading', { name: 'Study for bio' })).toBeTruthy();
    expect(screen.getByText(/^SIMPLE$/)).toBeTruthy();
    expect(screen.getByText('Review notes')).toBeTruthy();
    expect(screen.getByText(/This checklist is sealed for you/)).toBeTruthy();
  });

  it('HABIT: shows the habit intro + sealed note', () => {
    renderSealed(makeErrand({ kind: 'HABIT', tasks: [] }));
    expect(screen.getByText('Habit')).toBeTruthy();
    expect(screen.getByText(/This habit is sealed for you/)).toBeTruthy();
  });

  it('renders the "Report" link when the errand has one', () => {
    renderSealed(makeErrand({ reportPostId: '45' }));
    expect(screen.getByRole('link', { name: /Report/ })).toBeTruthy();
  });

  it('shows the owner-preview banner when the page provides one', () => {
    render(
      <MemoryRouter>
        <SealedErrandView
          errand={makeErrand()}
          sealedFor="Carol"
          onBack={() => {}}
          backLabel="Back"
          subjectBadge={<span>Biology</span>}
          previewToggle={null}
          progressPercent={50}
          progressLabel="1/2 tasks"
          previewBanner={<div>Preview — this is exactly what Carol sees</div>}
          tasks={slots.tasks}
        />
      </MemoryRouter>,
    );
    expect(screen.getByText(/Preview — this is exactly what/)).toBeTruthy();
  });
});

describe('HabitSection', () => {
  it('not done today: shows the streak stats and the "Write proof" CTA', () => {
    render(
      <MemoryRouter>
        <HabitSection
          errandId="55"
          habit={{ currentStreak: 3, longestStreak: 10 }}
          reportPostId="9"
        />
      </MemoryRouter>,
    );
    expect(screen.getByText(/Streak: 3 day\(s\) · Best: 10 day\(s\)/)).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Write proof to complete' })).toBeTruthy();
  });

  it('done today: shows the completion, links the proof post, and hides the CTA', () => {
    render(
      <MemoryRouter>
        <HabitSection errandId="55" habit={{ doneToday: true, proofPostId: '77' }} />
      </MemoryRouter>,
    );
    expect(screen.getByText('✓ Completed today')).toBeTruthy();
    expect(screen.getByRole('link', { name: 'View proof →' })).toBeTruthy();
    expect(screen.queryByRole('link', { name: 'Write proof to complete' })).toBeNull();
  });

  it('done today without a proof post: falls back to the report link', () => {
    render(
      <MemoryRouter>
        <HabitSection errandId="55" habit={{ doneToday: true }} reportPostId="9" />
      </MemoryRouter>,
    );
    expect(screen.getByRole('link', { name: 'View report →' })).toBeTruthy();
  });

  it('sealed: renders the sealed note', () => {
    render(
      <MemoryRouter>
        <HabitSection errandId="55" habit={null} sealedFor="Carol" />
      </MemoryRouter>,
    );
    expect(screen.getByText(/This habit is sealed for Carol/)).toBeTruthy();
  });
});

describe('ErrandInfoBar', () => {
  it('shows the due date, the progress, and the report link when present', () => {
    render(
      <MemoryRouter>
        <ErrandInfoBar
          dueAt="2026-02-03T09:00:00Z"
          progressPercent={50}
          progressLabel="2/4 tasks"
          reportPostId="45"
        />
      </MemoryRouter>,
    );
    expect(screen.getByText('Due:')).toBeTruthy();
    expect(screen.getByText('Progress: 50%')).toBeTruthy();
    expect(screen.getByText('2/4 tasks')).toBeTruthy();
    expect(screen.getByRole('link', { name: /Report/ })).toBeTruthy();
  });

  it('omits the report link when there is none and shows a dash for the due date', () => {
    render(<ErrandInfoBar dueAt={null} progressPercent={0} progressLabel="0/1 tasks" />);
    expect(screen.queryByRole('link')).toBeNull();
    expect(screen.getByText('—')).toBeTruthy();
  });
});

describe('ErrandSection', () => {
  it('renders a titled card that wraps its children', () => {
    render(
      <ErrandSection title="Tasks">
        <span>task body</span>
      </ErrandSection>,
    );
    expect(screen.getByRole('heading', { name: 'Tasks' })).toBeTruthy();
    expect(screen.getByText('task body')).toBeTruthy();
  });
});

const sampleErrand: Errand = {
  id: 'e-1',
  title: 'Read chapter 3',
  description: 'Read and annotate the chapter.',
  kind: 'SIMPLE',
  subjectName: 'English',
  dueAt: '2026-02-14T00:00:00.000Z',
  isRecurring: false,
  createdAt: '2026-01-01T00:00:00.000Z',
  updatedAt: '2026-01-01T00:00:00.000Z',
  tasks: [],
};

describe('ErrandCard', () => {
  it('renders the title, the subject pill, and the Due / Kind footer', () => {
    render(
      <MemoryRouter>
        <ErrandCard
          errand={sampleErrand}
          archived={false}
          canArchive={false}
          archiving={false}
          onArchive={vi.fn()}
          onUnarchive={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(screen.getByRole('heading', { name: 'Read chapter 3' })).toBeTruthy();
    expect(screen.getByText('English')).toBeTruthy();
    expect(screen.getByText(/Due:/)).toBeTruthy();
    expect(screen.getByText('SIMPLE')).toBeTruthy();
  });

  it('shows the archive toggle when the viewer can archive, and reports the click without navigating', () => {
    const onArchive = vi.fn();
    render(
      <MemoryRouter initialEntries={['/errands']}>
        <ErrandCard
          errand={sampleErrand}
          archived={false}
          canArchive
          archiving={false}
          onArchive={onArchive}
          onUnarchive={vi.fn()}
        />
      </MemoryRouter>,
    );
    fireEvent.click(screen.getByRole('button', { name: /Archive this instance/ }));
    expect(onArchive).toHaveBeenCalledWith(sampleErrand);
  });

  it('hides the archive toggle when the viewer cannot archive', () => {
    render(
      <MemoryRouter>
        <ErrandCard
          errand={sampleErrand}
          archived={false}
          canArchive={false}
          archiving={false}
          onArchive={vi.fn()}
          onUnarchive={vi.fn()}
        />
      </MemoryRouter>,
    );
    expect(screen.queryByRole('button', { name: /Archive this instance/ })).toBeNull();
  });
});

describe('ErrandListToolbar', () => {
  const staff = [
    { id: 1, username: 'alice', nickname: 'Al', role: 'EDITOR' },
    { id: 2, username: 'bob', nickname: null, role: 'EDITOR' },
  ];

  it('renders the Author + Assignee filters (per-person counts), the reset (disabled at default), and the archived toggle', () => {
    render(
      <ErrandListToolbar
        staff={staff}
        nameDisplay="USERNAMES"
        ownerFilter={null}
        assigneeFilter={2}
        ownerCounts={{ 1: 3, 2: 1 }}
        assigneeCounts={{ 1: 1, 2: 3 }}
        onOwnerFilterChange={vi.fn()}
        onAssigneeFilterChange={vi.fn()}
        onResetFilters={vi.fn()}
        filtersAtDefault
        layoutColumns={2}
        onLayoutColumnsChange={vi.fn()}
        showArchived={false}
        onShowArchivedChange={vi.fn()}
      />,
    );
    expect(screen.getByText('Author')).toBeTruthy();
    expect(screen.getByText('Assignee')).toBeTruthy();
    expect(screen.getByRole('option', { name: 'alice (3)' })).toBeTruthy();
    const reset = screen.getByRole('button', {
      name: 'Reset author/assignee filters to your defaults',
    });
    expect((reset as HTMLButtonElement).disabled).toBe(true);
    expect(
      screen.getByRole('button', { name: 'Showing active — switch to archived' }),
    ).toBeTruthy();
  });

  it('toggles the archived state through onShowArchivedChange', () => {
    const onShowArchivedChange = vi.fn();
    render(
      <ErrandListToolbar
        staff={staff}
        nameDisplay="USERNAMES"
        ownerFilter={null}
        assigneeFilter={null}
        ownerCounts={{}}
        assigneeCounts={{}}
        onOwnerFilterChange={vi.fn()}
        onAssigneeFilterChange={vi.fn()}
        onResetFilters={vi.fn()}
        filtersAtDefault
        layoutColumns={1}
        onLayoutColumnsChange={vi.fn()}
        showArchived={false}
        onShowArchivedChange={onShowArchivedChange}
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: 'Showing active — switch to archived' }));
    expect(onShowArchivedChange).toHaveBeenCalledWith(true);
  });
});

describe('ErrandFavouriteControls', () => {
  it('renders the favourite star and the admin seeder toggle (both feature flags on)', () => {
    render(<ErrandFavouriteControls errandId="e-1" errandTitle="Read chapter 3" />);
    expect(screen.getByRole('button', { name: 'Add to favourites' })).toBeTruthy();
    expect(screen.getByRole('button', { name: "Add to 'my-seeder'" })).toBeTruthy();
  });
});
