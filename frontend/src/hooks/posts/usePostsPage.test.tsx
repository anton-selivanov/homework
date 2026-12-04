// @vitest-environment happy-dom
/**
 * Tests for the posts page controller (`usePostsPage`).
 *
 * The reads (refactor plan step 5.3, home-feed slice) travel the product API —
 * the posts are the `kind=post` rows (server-filtered by the subject id), the
 * badges resolve against the `kind=subject` rows — and the `utils/mapping/`
 * adapter narrows them into the legacy `Post`/`Subject` shapes (errand reports and
 * comments dropped by default, the toggles applied client-side). The delete still
 * travels the legacy endpoint (the id comes from the adapter's bridge).
 * `useFetchResource`/`usePagedResource`/`useConfirmDelete` run REAL; only the api
 * adapters are mocked.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter } from 'react-router-dom';
import { UserContext } from '../../context/UserContext';
import { SettingsContext } from '../../context/SettingsContext';
import { products } from '../../api/products';
import { posts } from '../../api/posts';
import { usePostsPage } from './usePostsPage';
import type { PagedResponse, Product } from '../../types';

vi.mock('../../api/products', () => ({
  products: {
    getProducts: vi.fn(),
  },
}));

vi.mock('../../api/posts', () => ({
  posts: {
    deletePost: vi.fn(),
  },
}));

const getProducts = products.getProducts as unknown as ReturnType<typeof vi.fn>;
const deletePost = posts.deletePost as unknown as ReturnType<typeof vi.fn>;

const SUBJECT_UUID = '11111111-1111-4111-8111-111111111111';

const postRow: Product = {
  id: '77777777-7777-4777-8777-777777777777',
  kinds: ['post'],
  name: 'Homework',
  body: 'Do chapter 3.',
  authors: [1],
  authorName: 'Carol',
  subjects: [SUBJECT_UUID],
  references: null,
  specs: {},
  legacyId: '12',
  created: '2026-01-05T00:00:00Z',
  updated: '2026-01-05T00:00:00Z',
};

const reportRow: Product = {
  ...postRow,
  id: '88888888-8888-4888-8888-888888888888',
  body: '<!-- errand-report:5 -->\n## report',
  legacyId: '33',
};

const subjectRow: Product = {
  id: SUBJECT_UUID,
  kinds: ['subject'],
  name: 'Physics',
  body: null,
  authors: [1],
  subjects: null,
  references: null,
  specs: { color: '#f59e0b', order: 1, parent: false },
  legacyId: '5',
  created: '2025-12-31T00:00:00Z',
  updated: '2025-12-31T00:00:00Z',
};

const postPage: PagedResponse<Product> = {
  items: [postRow, reportRow],
  page: 0,
  size: 10,
  total: 2,
  hasMore: false,
};
const subjectPage: PagedResponse<Product> = {
  items: [subjectRow],
  page: 0,
  size: 100,
  total: 1,
  hasMore: false,
};

const userContextValue = {
  user: { id: 1, username: 'alice', email: 'alice@example.com', role: 'EDITOR' as const },
  role: 'EDITOR' as const,
  onLogout: vi.fn(),
  login: vi.fn(),
};

const settingsContextValue = {
  isParent: false,
  settings: { defaultSubjectId: null, layoutColumns: 2 },
  saveSettings: vi.fn(),
};

const wrapper = ({ children }: { children: ReactNode }) => (
  <UserContext.Provider value={userContextValue}>
    <SettingsContext.Provider value={settingsContextValue}>
      <MemoryRouter initialEntries={['/']}>{children}</MemoryRouter>
    </SettingsContext.Provider>
  </UserContext.Provider>
);

beforeEach(() => {
  vi.clearAllMocks();
  getProducts.mockImplementation(async (kind?: string) =>
    kind === 'post' ? postPage : subjectPage,
  );
  deletePost.mockResolvedValue(undefined);
});

async function setup() {
  const view = renderHook(() => usePostsPage(), { wrapper });
  await waitFor(() => expect(view.result.current.loading).toBe(false));
  return view;
}

describe('usePostsPage', () => {
  it('reads the post + subject product rows and renders the legacy shapes', async () => {
    const { result } = await setup();
    // the list reads are the two kind-filtered product pages
    expect(getProducts).toHaveBeenCalledWith('post', undefined, 0, 10, true);
    expect(getProducts).toHaveBeenCalledWith('subject', undefined, 0, 100);
    // the adapter narrows the raw rows; the errand report is dropped by default
    expect(result.current.posts.map((p) => p.id)).toEqual(['12']);
    expect(result.current.posts[0]).toMatchObject({
      id: '12',
      title: 'Homework',
      subjectId: '5',
      subjectName: 'Physics',
      authorName: 'Carol',
      isErrandReport: false,
    });
    expect(result.current.subjects).toEqual([
      { id: '5', name: 'Physics', color: '#f59e0b', orderNumber: 1, parent: false },
    ]);
  });

  it('shows errand reports when the toggle is on (client-side, no refetch)', async () => {
    const { result } = await setup();
    expect(getProducts).toHaveBeenCalledTimes(2);

    act(() => result.current.setShowErrandReports(true));
    expect(result.current.posts.map((p) => p.id)).toEqual(['12', '33']);
    expect(result.current.posts[1].isErrandReport).toBe(true);
    expect(getProducts).toHaveBeenCalledTimes(2); // the toggles filter the rows already loaded
  });

  it('filters by subject on the server (the legacy id travels the product API)', async () => {
    const { result } = await setup();

    act(() => result.current.setSelectedSubjectId('5'));
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(getProducts).toHaveBeenCalledWith('post', '5', 0, 10, true);
  });

  it('deletes the confirmed post by its legacy id, clears the dialog, and refetches', async () => {
    const { result } = await setup();
    expect(getProducts).toHaveBeenCalledTimes(2);

    act(() => result.current.setDeleteTarget(result.current.posts[0]));
    expect(result.current.deleteTarget).toBe(result.current.posts[0]);

    await act(async () => {
      await result.current.handleConfirmDelete();
    });
    expect(deletePost).toHaveBeenCalledWith('12'); // the bridge id, not the product uuid
    expect(result.current.deleteTarget).toBeNull();
    expect(getProducts).toHaveBeenCalledTimes(3); // refetch after delete
  });

  it('keeps the confirm open and reports an error when delete fails', async () => {
    deletePost.mockRejectedValue(new Error('nope'));
    const { result } = await setup();

    act(() => result.current.setDeleteTarget(result.current.posts[0]));
    await act(async () => {
      await result.current.handleConfirmDelete();
    });
    expect(result.current.deleteTarget).toBe(result.current.posts[0]);
    expect(result.current.deleteError).toBeTruthy();
  });
});
