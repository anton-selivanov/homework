/**
 * Helpers for extracting the authoritative text from a Post.
 *
 * The backend sends the body as raw markdown in `content`. This module
 * provides a single entry point so callers don't repeat that lookup.
 */
import type { Post } from '../types';

/**
 * Return the editable text for a post.
 *
 * `content` is the single source of truth (raw markdown from the backend);
 * there is no separate `markdownContent` field.
 */
export function getEditableText(post: Post): string {
  return post.content;
}
