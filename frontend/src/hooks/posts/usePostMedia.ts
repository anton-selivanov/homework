/**
 * Hook for server-side post media CRUD operations:
 * listing, deleting, and updating alt text of already-uploaded media.
 *
 * Content that references a media item is read/written through the
 * `MediaContentContext` rather than received as arguments, so callers don't
 * have to thread the editor's text (and its setter) down through the tree.
 *
 * Error idiom: mutating operations (`deletePostMedia`, `updatePostMediaAltText`)
 * **throw** on failure — they do not swallow errors or return a success flag.
 * The consuming component (MediaPanel) decides how to surface the failure.
 * `reloadPostMedia` is best-effort: it logs and keeps the form usable.
 */
import { useState, useCallback } from 'react';
import type { PostMedia } from '../../types';
import { media } from '../../api/media';
import { removeMediaFromContent, updateAltInContent } from '../../utils/media/mediaContent';
import { useMediaContent } from '../../context/MediaContentContext';

export interface UsePostMediaReturn {
  /** Server-stored post media */
  postMedia: PostMedia[];
  /** Delete an uploaded post media from server and remove from markdown content. Throws on failure. */
  deletePostMedia: (mediaId: number) => Promise<void>;
  /** Update alt text of an uploaded post media on server and in markdown content. Throws on failure. */
  updatePostMediaAltText: (mediaId: number, newAltText: string) => Promise<void>;
  /** Reload post media from server (best-effort; logs on failure) */
  reloadPostMedia: (targetPostId: string) => Promise<void>;
}

export function usePostMedia(postId: string | null): UsePostMediaReturn {
  const [postMedia, setPostMedia] = useState<PostMedia[]>([]);
  const { content, setContent } = useMediaContent();

  /** Reload post media from server */
  const reloadPostMedia = useCallback(async (targetPostId: string): Promise<void> => {
    try {
      const allMedia = await media.getPostMedia(targetPostId);
      setPostMedia(allMedia);
    } catch (err) {
      // Non-blocking refresh: log for diagnosis, keep the form usable.
      console.error(`Failed to reload media for post ${targetPostId}:`, err);
    }
  }, []);

  /** Delete an uploaded post media from server and remove from markdown content. Throws on failure. */
  const deletePostMedia = useCallback(
    async (mediaId: number): Promise<void> => {
      if (!postId) return;
      await media.deletePostMedia(postId, mediaId);

      // Remove its markdown reference from content using pure utility
      const mediaToDelete = postMedia.find((med) => med.id === mediaId);
      if (mediaToDelete && content) {
        setContent(removeMediaFromContent(content, mediaToDelete.mediaUrl));
      }

      setPostMedia((prev) => prev.filter((med) => med.id !== mediaId));
    },
    [postId, postMedia, content, setContent],
  );

  /** Update alt text of an uploaded post media on server and in markdown content. Throws on failure. */
  const updatePostMediaAltText = useCallback(
    async (mediaId: number, newAltText: string): Promise<void> => {
      if (!postId) return;
      await media.updatePostMediaAltText(postId, mediaId, newAltText);

      // Update alt text in postMedia state
      setPostMedia((prev) =>
        prev.map((med) => (med.id === mediaId ? { ...med, altText: newAltText } : med)),
      );

      // Update alt text in markdown content using pure utility
      const mediaToUpdate = postMedia.find((med) => med.id === mediaId);
      if (mediaToUpdate && content) {
        const newContent = updateAltInContent(content, mediaToUpdate.mediaUrl, newAltText);
        if (newContent !== content) setContent(newContent);
      }
    },
    [postId, postMedia, content, setContent],
  );

  // Return a plain object: each member is already referentially stable on
  // its own (state or a useCallback), so `usePostMediaManager` can depend on
  // the specific members it uses without needing the wrapper to be memoized.
  return {
    postMedia,
    deletePostMedia,
    updatePostMediaAltText,
    reloadPostMedia,
  };
}
