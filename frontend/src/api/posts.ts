// Posts domain: CRUD for study posts.
import type { PagedResponse, Post } from '../types';
import { request, requestOptional } from './http';

export const posts = {
  /**
   * GET /post — list posts (paged), optionally filtered by subject.
   * @param subjectId when provided, only posts for this subject are returned.
   * @param page the 0-based page (default 0).
   * @param size the page size (default 10, max 100).
   * @returns the page of posts (items + paging metadata for infinite scroll).
   */
  getPosts: (
    subjectId?: string,
    includeErrandReports?: boolean,
    includeComments?: boolean,
    page = 0,
    size = 10,
  ): Promise<PagedResponse<Post>> => {
    const params = new URLSearchParams();
    if (subjectId) params.set('subjectId', String(subjectId));
    if (includeErrandReports) params.set('includeErrandReports', 'true');
    if (includeComments) params.set('includeComments', 'true');
    params.set('page', String(page));
    params.set('size', String(size));
    return request<PagedResponse<Post>>(`/post?${params.toString()}`);
  },

  /**
   * GET /post/:id — fetch a single post.
   * Resolves `undefined` when the post does not exist (404); throws `ApiError`
   * for any other failure (same "fetch-by-id" contract as the other modules).
   * @param id the post id.
   * @returns the matching post, or `undefined` if it does not exist.
   */
  getPostById: (id: string): Promise<Post | undefined> => requestOptional<Post>(`/post/${id}`),

  /**
   * POST /post — create a new post (EDITOR+).
   * The author is always the authenticated user; the backend derives it
   * from the JWT and ignores any client-supplied author.
   * @param title the post title.
   * @param content the post body (markdown).
   * @param subjectId the subject the post belongs to.
   * @returns the created post.
   */
  createPost: (title: string, content: string, subjectId: string): Promise<Post> =>
    request<Post>('/post', {
      method: 'POST',
      body: JSON.stringify({ title, content, subjectId }),
    }),

  /**
   * PUT /post/:id — update an existing post (EDITOR+).
   * @param id the post id.
   * @param title the new title.
   * @param content the new body (markdown).
   * @param subjectId the subject; `undefined` leaves it unchanged.
   * @returns the updated post.
   */
  updatePost: (id: string, title: string, content: string, subjectId?: string): Promise<Post> =>
    request<Post>(`/post/${id}`, {
      method: 'PUT',
      body: JSON.stringify({ title, content, subjectId }),
    }),

  /**
   * DELETE /post/:id — delete a post (EDITOR+).
   * @param id the post id.
   */
  deletePost: (id: string): Promise<void> => request<void>(`/post/${id}`, { method: 'DELETE' }),

  /**
   * GET /post?parentKind=...&parentId=... — fetch comments for a parent entity.
   * @param parentKind the parent type: "post" | "errand" | "occasion".
   * @param parentId the parent entity's id.
   * @returns the list of comment posts, newest first.
   */
  getComments: (parentKind: string, parentId: string): Promise<Post[]> =>
    request<Post[]>(`/post?parentKind=${parentKind}&parentId=${parentId}`),
};
