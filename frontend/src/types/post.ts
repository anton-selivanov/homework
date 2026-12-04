// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.
export interface PostMedia {
  id: number;
  /** Canonical URL for the media file (relative or absolute). */
  mediaUrl: string;
  altText?: string;
}

/**
 * A media file the user has selected but that may not yet be fully
 * attached to a server-side post.
 */
export interface PendingMedia {
  file: File;
  /** Local `blob:` preview URL (replaced by `serverUrl` after successful upload). */
  preview: string;
  altText: string;
  /** Permanent server URL (set immediately after upload to backend). */
  serverUrl?: string | null;
}

/**
 * A study post (homework / assignment / announcement).
 *
 * Wire notes:
 *   - `content` is the raw markdown body — the single source of truth
 *     (the backend sends the body as markdown, not rendered HTML).
 *   - The subject's display name arrives as `subjectName` (not `subject`).
 *   - The media list is NOT part of this payload; it is loaded separately
 *     via the post-media API (`api/media.ts`) when a post is opened for edit.
 */
export interface Post {
  id: string;
  title: string;
  /** Raw markdown body — the single source of truth (maps to backend `content`). */
  content: string;
  /** Display name of the post's subject (maps to backend `subjectName`). */
  subjectName?: string;
  /** Subject id — preferred over name-based lookup when present. */
  subjectId?: string;
  /** The author's user id (last editor, per backend semantics). */
  authorId?: number;
  /** Display name of the post's author (resolved server-side from `author_id`). */
  authorName?: string;
  /** Optional short excerpt for previews (maps to backend `excerpt`). */
  excerpt?: string;
  createdAt: string;
  updatedAt?: string;
  /**
   * True when this post is a system-generated errand auto-report (the author is
   * the errand's assignee; the body carries an invisible machine marker).
   */
  isErrandReport?: boolean;
  /** True when this post is a comment (content starts with a `[Re](...)` parent link). */
  isComment?: boolean;
  /** The parent entity's type ("post" | "errand" | "occasion") when this post is a comment. */
  commentParentKind?: string;
  /** The parent entity's id when this post is a comment. */
  commentParentId?: string;
}

/**
 * A comment on a detail page. A comment is a `Post` that carries a parent
 * (`commentParentId` / `commentParentKind`) and a leading `[Re](...)` link; this
 * alias documents that intent so the comment UI reads as comments rather than
 * "a kind of post". Structurally identical to `Post`.
 */
export type Comment = Post;

/** Response shape for media uploads (POST /post/{id}/media). */
export interface UploadResponse {
  url?: string;
}
