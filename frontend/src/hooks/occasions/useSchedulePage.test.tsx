// @vitest-environment happy-dom
/**
 * Tests for the Schedule page controller (`useSchedulePage`).
 *
 * Both read surfaces travel the 5-table API (refactor plan step 5.3): the
 * occasions are the `kind=occasion` product rows narrowed to the legacy
 * `Occasion` shape by the `utils/mapping/` adapter, and "my errands"
 * (slice 7) are the assignment rows narrowed to the legacy `Errand` shape by
 * `toErrands` — both staff-only, gated on EDITOR+, and both keeping the
 * adapter's bridge ids for navigation, detail and the write flows.
 * `useFetchResource` / `useScheduleView` run REAL; only the api adapters are
 * mocked.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter } from 'react-router-dom';
import { UserContext } from '../../context/UserContext';
import { products } from '../../api/products';
import { assignments } from '../../api/assignments';
import { users } from '../../api/users';
import { useSchedulePage } from './useSchedulePage';
import type { Assignment, PagedResponse, Product, UserRef } from '../../types';

vi.mock('../../api/products', () => ({
  products: {
    getProducts: vi.fn(),
  },
}));

vi.mock('../../api/assignments', () => ({
  assignments: {
    getAssignments: vi.fn(),
  },
}));

vi.mock('../../api/users', () => ({
  users: {
    getStaffUsers: vi.fn(),
  },
}));

const getProducts = products.getProducts as unknown as ReturnType<typeof vi.fn>;
const getAssignments = assignments.getAssignments as unknown as ReturnType<typeof vi.fn>;
const getStaffUsers = users.getStaffUsers as unknown as ReturnType<typeof vi.fn>;

const SUBJECT_UUID = '11111111-1111-4111-8111-111111111111';

const occasionRow: Product = {
  id: '99999999-9999-4999-8999-999999999999',
  kinds: ['occasion'],
  name: 'Family dinner',
  body: 'Bring dessert.',
  authors: [1],
  subjects: [SUBJECT_UUID],
  references: null,
  specs: {
    start: '2026-11-16T12:00:00Z',
    end: '2026-11-16T14:00:00Z',
    allDay: false,
    color: '#4a90d9',
    location: 'Kitchen',
  },
  legacyId: '3',
  created: '2026-11-01T00:00:00Z',
  updated: '2026-11-01T00:00:00Z',
};

const subjectRow: Product = {
  id: SUBJECT_UUID,
  kinds: ['subject'],
  name: 'Home',
  body: null,
  authors: [1],
  subjects: null,
  references: null,
  specs: { color: '#f59e0b', order: 1, parent: false },
  legacyId: '5',
  created: '2025-12-31T00:00:00Z',
  updated: '2025-12-31T00:00:00Z',
};

// The errand's post base product: its `legacyId` is the errand id (7), and the
// body is what the errand's `description` is bridged from.
const postBaseRow: Product = {
  id: '22222222-2222-4222-8222-222222222222',
  kinds: ['post'],
  name: 'Chapter 3',
  body: 'Work through the exercises.',
  authors: [1],
  subjects: [SUBJECT_UUID],
  references: null,
  specs: null,
  legacyId: '7',
  created: '2026-11-01T00:00:00Z',
  updated: '2026-11-01T00:00:00Z',
};

// "My errands" — the viewer is id 1, so the owner case is authors [1] and the
// assignee case is assignee 1.
const myOwnerAssignment: Assignment = {
  id: '33333333-3333-4333-8333-333333333333',
  legacyId: '7',
  kinds: ['task-do'],
  name: 'Chapter 3 exercises',
  authors: [1],
  references: ['22222222-2222-4222-8222-222222222222'],
  assignee: 2,
  specs: { due: '2026-11-18T00:00:00Z' },
  created: '2026-11-01T00:00:00Z',
  updated: '2026-11-01T00:00:00Z',
};

const myAssigneeAssignment: Assignment = {
  id: '44444444-4444-4444-8444-444444444444',
  legacyId: '8',
  kinds: ['habit'],
  name: 'Daily reading',
  authors: [2],
  references: null,
  assignee: 1,
  specs: { due: '2026-11-19T00:00:00Z' },
  created: '2026-11-01T00:00:00Z',
  updated: '2026-11-01T00:00:00Z',
};

// Someone else's ticket — `isMyErrand` must keep it out of the grid.
const someoneElsesAssignment: Assignment = {
  id: '55555555-5555-4555-8555-555555555555',
  legacyId: '9',
  kinds: ['quiz-take'],
  name: 'Pop quiz',
  authors: [2],
  references: null,
  assignee: 2,
  specs: { due: '2026-11-18T00:00:00Z' },
  created: '2026-11-01T00:00:00Z',
  updated: '2026-11-01T00:00:00Z',
};

// A ticket with no due date — nothing to anchor to a day.
const noDueAssignment: Assignment = {
  id: '66666666-6666-4666-8666-666666666666',
  legacyId: '10',
  kinds: ['task-do'],
  name: 'Someday task',
  authors: [1],
  references: null,
  assignee: 2,
  specs: {},
  created: '2026-11-01T00:00:00Z',
  updated: '2026-11-01T00:00:00Z',
};

const occasionPage: PagedResponse<Product> = {
  items: [occasionRow],
  page: 0,
  size: 100,
  total: 1,
  hasMore: false,
};
const subjectPage: PagedResponse<Product> = {
  items: [subjectRow],
  page: 0,
  size: 100,
  total: 1,
  hasMore: false,
};
const postPage: PagedResponse<Product> = {
  items: [postBaseRow],
  page: 0,
  size: 100,
  total: 1,
  hasMore: false,
};
const emptyPage: PagedResponse<Assignment> = {
  items: [],
  page: 0,
  size: 100,
  total: 0,
  hasMore: false,
};
const errandPage: PagedResponse<Assignment> = {
  items: [myOwnerAssignment, myAssigneeAssignment, someoneElsesAssignment, noDueAssignment],
  page: 0,
  size: 100,
  total: 4,
  hasMore: false,
};

const staff: UserRef[] = [
  { id: 1, username: 'alice', role: 'ADMIN' },
  { id: 2, username: 'carol', role: 'EDITOR' },
];

function wrapperFor(role: 'EDITOR' | 'READER') {
  const value = {
    user: { id: 1, username: role === 'READER' ? 'reader' : 'alice', email: 'x@example.com', role },
    role,
    onLogout: vi.fn(),
    login: vi.fn(),
  };
  return ({ children }: { children: ReactNode }) => (
    <UserContext.Provider value={value}>
      <MemoryRouter initialEntries={['/schedule']}>{children}</MemoryRouter>
    </UserContext.Provider>
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  getProducts.mockImplementation(async (kind?: string) =>
    kind === 'occasion' ? occasionPage : kind === 'post' ? postPage : subjectPage,
  );
  getAssignments.mockResolvedValue(emptyPage);
  getStaffUsers.mockResolvedValue(staff);
});

async function setup(role: 'EDITOR' | 'READER' = 'EDITOR') {
  const view = renderHook(() => useSchedulePage(), { wrapper: wrapperFor(role) });
  await waitFor(() => expect(view.result.current.loading).toBe(false));
  return view;
}

describe('useSchedulePage', () => {
  it('reads the occasion + subject product rows and expands them into grid events', async () => {
    const { result } = await setup();

    // the occasion reads are the two kind-filtered product pages (not the legacy /occasion)
    expect(getProducts).toHaveBeenCalledWith('occasion', undefined, 0, 100);
    expect(getProducts).toHaveBeenCalledWith('subject', undefined, 0, 100);
    // slice 7: the errand strip's reads are the assignment page, the post-base
    // rows (the description bridge) and the staff list
    expect(getAssignments).toHaveBeenCalledWith(undefined, undefined, 0, 100);
    expect(getProducts).toHaveBeenCalledWith('post', undefined, 0, 100);
    expect(getStaffUsers).toHaveBeenCalled();

    const event = result.current.timeEvents.find((e) => e.title === 'Family dinner');
    expect(event).toBeDefined();
    expect(event?.occasionId).toBe('3'); // the bridge id — the schedule navigates by it
    expect(event?.location).toBe('Kitchen');
    expect(event?.color).toBe('#4a90d9');
    expect(event?.description).toBe('Bring dessert.');
    // the same local-day mapping occasionToTimeEvents applies to the legacy shape
    expect(event?.date).toBe(new Date('2026-11-16T12:00:00Z').toLocaleDateString('en-CA'));
    expect(result.current.readOnly).toBe(false);
  });

  it('shows my errands (owner OR assignee) with a due date at the top of that day', async () => {
    getAssignments.mockResolvedValue(errandPage);
    const { result } = await setup('EDITOR');

    const owner = result.current.timeEvents.find(
      (e) => e.title === '⚑ Errand: Chapter 3 exercises',
    );
    expect(owner).toBeDefined();
    expect(owner?.errandId).toBe('7'); // the legacyId bridge — the grid navigates by it
    expect(owner?.description).toBe('Work through the exercises.'); // the post base's body
    expect(owner?.date).toBe(new Date('2026-11-18T00:00:00Z').toLocaleDateString('en-CA'));
    expect(owner?.startHour).toBe(6); // date-only due → top slot of the day

    const assignee = result.current.timeEvents.find((e) => e.title === '⚑ Errand: Daily reading');
    expect(assignee).toBeDefined();
    expect(assignee?.errandId).toBe('8');

    // the legacy client-side rule: someone else's ticket stays out, and a
    // ticket without a due date has nothing to anchor to a day
    expect(result.current.timeEvents.some((e) => e.errandId === '9')).toBe(false);
    expect(result.current.timeEvents.some((e) => e.errandId === '10')).toBe(false);
  });

  it('is read-only and skips the staff-only errand fetches for a READER', async () => {
    const { result } = await setup('READER');

    expect(result.current.readOnly).toBe(true);
    expect(getAssignments).not.toHaveBeenCalled();
    expect(getStaffUsers).not.toHaveBeenCalled();
    // the occasions still render for the read-only viewer
    expect(result.current.timeEvents.some((e) => e.title === 'Family dinner')).toBe(true);
  });
});
