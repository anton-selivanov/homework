// @vitest-environment happy-dom
/**
 * Tests for the comments section hook (`useComments`).
 *
 * `useFetchResource` runs real; only the API adapters and the `UserContext` are
 * mocked. The read travels the 5-table product API (refactor plan step 5.3, the
 * comment slice) — `products.getComments` returns the raw comment rows and the
 * hook narrows them with the shared `toPosts` adapter — while the writes
 * (create/reply/delete) stay on the legacy posts endpoints. Covers the initial
 * fetch, the write-permission flag, the comment/reply/delete flows (success +
 * failure), and the derived values (newCommentPrefix, defaultCommentTitle,
 * fullEditorUrl).
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import { posts as postsApi } from '../../api/posts';
import { products as productsApi } from '../../api/products';
import { subjects as subjectsApi } from '../../api/subjects';
import { useComments } from './useComments';
import type { PagedResponse, Product } from '../../types';

// Mutable user holder so individual tests can swap the role.
const userHolder: { user: { id: number; username: string; role: string } | null } = {
  user: { id: 9, username: 'Carol', role: 'EDITOR' },
};

vi.mock('../../api/posts', () => ({
  posts: {
    createPost: vi.fn(),
    deletePost: vi.fn(),
  },
}));

vi.mock('../../api/products', () => ({
  products: {
    getComments: vi.fn(),
  },
}));

vi.mock('../../api/subjects', () => ({
  subjects: { getSubjects: vi.fn() },
}));

vi.mock('../../context/UserContext', () => ({
  useUser: () => ({ user: userHolder.user, role: userHolder.user?.role ?? null }),
}));

// A raw comment row as the product read API serves it (the `legacyId` bridge
// re-binds the legacy id the comment UI deletes and navigates by).
const sampleCommentRow: Product = {
  id: '11111111-1111-4111-8111-111111111111',
  kinds: ['post'],
  name: 'Re: Homework',
  body: '[Re](/posts/42)\n\nGreat question!',
  authors: [9],
  authorName: 'Carol',
  subjects: ['22222222-2222-4222-8222-222222222222'],
  references: null,
  specs: {},
  legacyId: '1',
  created: '2025-01-01T00:00:00Z',
  updated: '2025-01-01T00:00:00Z',
};

const sampleCommentPage: PagedResponse<Product> = {
  items: [sampleCommentRow],
  page: 0,
  size: 10,
  total: 1,
  hasMore: false,
};

beforeEach(() => {
  vi.resetAllMocks();
  userHolder.user = { id: 9, username: 'Carol', role: 'EDITOR' };
  (productsApi.getComments as ReturnType<typeof vi.fn>).mockResolvedValue(sampleCommentPage);
  // The comment's subject fallback: the first subject in the system (the hook fetches it).
  (subjectsApi.getSubjects as ReturnType<typeof vi.fn>).mockResolvedValue([
    { id: '1', name: 'Fallback' },
  ]);
  (postsApi.createPost as ReturnType<typeof vi.fn>).mockResolvedValue({ id: '99' });
  (postsApi.deletePost as ReturnType<typeof vi.fn>).mockResolvedValue(undefined);
});

describe('useComments — initial state', () => {
  it('starts loading and resolves to the mapped comment list', async () => {
    const { result } = renderHook(() => useComments('post', '42', 'Homework', '7'));
    expect(result.current.loading).toBe(true);
    expect(result.current.comments).toEqual([]);

    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(productsApi.getComments).toHaveBeenCalledWith('post', '42');
    expect(result.current.comments).toEqual([
      {
        id: '1', // the legacyId bridge re-binds the legacy id
        title: 'Re: Homework',
        content: '[Re](/posts/42)\n\nGreat question!',
        subjectId: undefined,
        subjectName: '',
        authorId: 9,
        authorName: 'Carol',
        excerpt: 'Re Great question!',
        createdAt: '2025-01-01T00:00:00Z',
        updatedAt: '2025-01-01T00:00:00Z',
        isErrandReport: false,
        isComment: true,
        commentParentKind: 'post',
        commentParentId: '42',
      },
    ]);
    expect(result.current.error).toBeNull();
  });

  it('exposes the correct derived values for a post parent', () => {
    const { result } = renderHook(() => useComments('post', '42', 'Homework', '7'));
    expect(result.current.parentKind).toBe('post');
    expect(result.current.parentId).toBe('42');
    expect(result.current.newCommentPrefix).toBe('[Re](/posts/42)');
    expect(result.current.defaultCommentTitle).toBe('Re: Homework');
    expect(result.current.fullEditorUrl).toBe('/posts/new?parent=post:42');
    expect(result.current.parentSubjectId).toBe('7');
  });

  it('builds the occasion-style Re link for occasion parents', () => {
    const { result } = renderHook(() => useComments('occasion', '9', 'Exam Week', undefined));
    expect(result.current.newCommentPrefix).toBe('[Re](/schedule/occasion?occasionId=9)');
    expect(result.current.defaultCommentTitle).toBe('Re: Exam Week');
  });

  it('falls back to "Comment" when parentTitle is omitted', () => {
    const { result } = renderHook(() => useComments('post', '42', undefined, undefined));
    expect(result.current.defaultCommentTitle).toBe('Comment');
  });

  it('defaults parentSubjectId to 1 when not provided', async () => {
    const { result } = renderHook(() => useComments('post', '42', undefined, undefined));
    await waitFor(() => expect(result.current.loading).toBe(false));
    await act(async () => {
      await result.current.handlePostComment('hello');
    });
    expect(postsApi.createPost).toHaveBeenCalledWith('Comment', '[Re](/posts/42)\n\nhello', '1');
  });
});

describe('useComments — canWrite', () => {
  it('is true for EDITOR', () => {
    userHolder.user = { id: 9, username: 'Carol', role: 'EDITOR' };
    const { result } = renderHook(() => useComments('post', '42'));
    expect(result.current.canWrite).toBe(true);
  });

  it('is false for READER', () => {
    userHolder.user = { id: 10, username: 'reader', role: 'READER' };
    const { result } = renderHook(() => useComments('post', '42'));
    expect(result.current.canWrite).toBe(false);
  });

  it('is false for a null (guest) user', () => {
    userHolder.user = null;
    const { result } = renderHook(() => useComments('post', '42'));
    expect(result.current.canWrite).toBe(false);
  });
});

describe('useComments — handlePostComment', () => {
  it('creates the post with the Re link prefix and refetches', async () => {
    const { result } = renderHook(() => useComments('post', '42', 'Homework', '7'));
    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.handlePostComment('  I agree.  ');
    });

    expect(postsApi.createPost).toHaveBeenCalledWith(
      'Re: Homework',
      '[Re](/posts/42)\n\nI agree.',
      '7',
    );
    expect(productsApi.getComments).toHaveBeenCalledTimes(2);
  });

  it('sets postError on failure and clears it on dismiss', async () => {
    (postsApi.createPost as ReturnType<typeof vi.fn>).mockRejectedValueOnce(
      new Error('Server error'),
    );
    const { result } = renderHook(() => useComments('post', '42', 'Homework'));
    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.handlePostComment('test');
    });
    expect(result.current.postError).toBe('Server error');
    expect(result.current.posting).toBe(false);

    act(() => {
      result.current.dismissPostError();
    });
    expect(result.current.postError).toBeNull();
  });
});

describe('useComments — handleReplyToComment', () => {
  it('creates a reply with the comment Re link', async () => {
    const { result } = renderHook(() => useComments('post', '42', 'Homework', '7'));
    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.handleReplyToComment('11', '  Nice reply  ');
    });

    expect(postsApi.createPost).toHaveBeenCalledWith(
      'Re: Homework',
      '[Re](/posts/11)\n\nNice reply',
      '7',
    );
  });

  it('falls back to "Reply" as the title when no parent title', async () => {
    const { result } = renderHook(() => useComments('post', '42', undefined, '7'));
    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.handleReplyToComment('11', 'hello');
    });

    expect(postsApi.createPost).toHaveBeenCalledWith('Reply', '[Re](/posts/11)\n\nhello', '7');
  });

  it('surfaces the error on failure', async () => {
    (postsApi.createPost as ReturnType<typeof vi.fn>).mockRejectedValueOnce(
      new Error('Network down'),
    );
    const { result } = renderHook(() => useComments('post', '42', 'Homework'));
    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.handleReplyToComment('11', 'hello');
    });
    expect(result.current.postError).toBe('Network down');
  });
});

describe('useComments — handleDeleteComment', () => {
  it('deletes the post and refetches', async () => {
    const { result } = renderHook(() => useComments('post', '42', 'Homework'));
    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.handleDeleteComment('5');
    });

    expect(postsApi.deletePost).toHaveBeenCalledWith('5');
    expect(productsApi.getComments).toHaveBeenCalledTimes(2);
  });

  it('surfaces the error on failure', async () => {
    (postsApi.deletePost as ReturnType<typeof vi.fn>).mockRejectedValueOnce(new Error('Forbidden'));
    const { result } = renderHook(() => useComments('post', '42', 'Homework'));
    await waitFor(() => expect(result.current.loading).toBe(false));

    await act(async () => {
      await result.current.handleDeleteComment('5');
    });
    expect(result.current.postError).toBe('Forbidden');
    expect(result.current.posting).toBe(false);
  });
});

describe('useComments — fetch error', () => {
  it('exposes the fetch error and keeps comments empty', async () => {
    (productsApi.getComments as ReturnType<typeof vi.fn>).mockRejectedValue(new Error('500'));
    const { result } = renderHook(() => useComments('post', '42'));
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.error?.message).toBe('500');
    expect(result.current.comments).toEqual([]);
  });
});
