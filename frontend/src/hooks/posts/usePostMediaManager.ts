/**
 * Central manager for a post's media (images + videos).
 *
 * This is a thin composition layer that delegates to:
 *   - `useMediaUpload`  — file selection, upload, blob URL lifecycle
 *   - `usePostMedia`    — server-side media CRUD
 *   - `utils/media/.ts` — pure markdown string manipulation
 *
 * The editor's markdown text is shared via `MediaContentContext`, so
 * content-aware operations (insert-at-cursor, delete, alt-text) read/write it
 * there rather than taking `content` / `onContentUpdate` arguments.
 *
 * The return is grouped by domain to mirror the two underlying hooks and the
 * cursor concern:
 *   - `pending` — local files not yet uploaded (selection, removal, alt text, upload)
 *   - `server`  — already-uploaded media (delete, alt text, reload)
 *   - `cursor`  — editor cursor position + insert-at-cursor
 *   - plus `persistPost` (the top-level save) and `totalMediaCount`.
 */
import { useState, useCallback } from 'react';
import type { PendingMedia, PostMedia } from '../../types';
import { posts } from '../../api/posts';
import { useMediaUpload } from './useMediaUpload';
import { usePostMedia } from './usePostMedia';
import { insertMediaAtPosition, rewriteMediaReferences } from '../../utils/media/mediaContent';
import { persistContentWithMedia } from '../../services/persistContent';
import { useMediaContent } from '../../context/MediaContentContext';

/** Local files selected but not yet uploaded, plus their operations. */
export interface PendingMediaGroup {
  /** The pending items (with local blob `preview` URLs). */
  items: PendingMedia[];
  /** Whether an upload is currently in flight. */
  isUploading: boolean;
  /** Ref for the hidden file input. */
  fileInputRef: React.RefObject<HTMLInputElement | null>;
  /** Add files (adds as pending; does not upload). */
  addFiles: (files: FileList | null) => void;
  /** Remove a pending item by index. */
  removeAt: (index: number) => void;
  /** Update alt text for a pending item by index. */
  updateAltText: (index: number, text: string) => void;
  /** Upload pending items and return content with references rewritten. */
  uploadAll: (currentContent: string, targetPostId: string) => Promise<string>;
}

/** Already-uploaded (server-stored) media, plus their operations. */
export interface ServerMediaGroup {
  /** The server items. */
  items: PostMedia[];
  /** Delete a server item and remove its markdown reference. Throws on failure. */
  delete: (mediaId: number) => Promise<void>;
  /** Update a server item's alt text (server + markdown content). Throws on failure. */
  updateAltText: (mediaId: number, newAltText: string) => Promise<void>;
  /** Re-fetch the server items for a post. */
  reload: (targetPostId: string) => Promise<void>;
}

/** Editor cursor tracking used by drag-and-drop insert-at-cursor. */
export interface CursorGroup {
  /** Current cursor offset in the editor. */
  position: number;
  /** Update the tracked cursor offset. */
  setPosition: React.Dispatch<React.SetStateAction<number>>;
  /** Insert `![alt](url)` markdown at the tracked cursor (content via context). */
  insertMedia: (mediaUrl: string, altText: string) => void;
}

/**
 * The post editor's save input — the post's own fields plus the shared body
 * text. Relocated here from the (now-removed) `services/postService.ts`, of
 * which this manager is the only consumer.
 */
export interface PersistPostInput {
  title: string;
  content: string;
  subjectId: string;
  /** Existing post id (update) or `null` (create). */
  postId: string | null;
  /** Optional: report the upload phase (drives the save button's loading state). */
  onUploadProgress?: (uploading: boolean) => void;
}

export interface UsePostMediaManagerReturn {
  pending: PendingMediaGroup;
  server: ServerMediaGroup;
  cursor: CursorGroup;
  /**
   * Persist a post (create or update) together with any pending media.
   * Returns the created post's id (create flow) or `null` (update).
   */
  persistPost: (args: PersistPostInput) => Promise<string | null>;
  /** Total count of pending + server media. */
  totalMediaCount: number;
}

export function usePostMediaManager(postId: string | null): UsePostMediaManagerReturn {
  const [cursorPosition, setCursorPosition] = useState<number>(0);
  const { content, setContent } = useMediaContent();

  // Destructure the upload hook into its stable members (each is a useCallback
  // or state) so the callbacks below can depend on them directly instead of
  // on the whole hook object (which is a fresh reference every render).
  const {
    pendingMedia,
    isUploading,
    fileInputRef,
    handleFileSelect,
    removePendingMedia,
    updatePendingMediaAltText,
    uploadAllPending,
    clearPendingMedia,
  } = useMediaUpload();
  const { postMedia, deletePostMedia, updatePostMediaAltText, reloadPostMedia } =
    usePostMedia(postId);

  /** Insert media markdown at the cursor position, writing back via context. */
  const insertMedia = useCallback(
    (mediaUrl: string, altText: string) => {
      const newContent = insertMediaAtPosition(content, cursorPosition, mediaUrl, altText);
      setContent(newContent);
    },
    [content, cursorPosition, setContent],
  );

  /**
   * Upload pending media and return new content with all references
   * rewritten to canonical server URLs.
   *
   * Throws if any pending media item fails to upload (ends up with no
   * `serverUrl`), so the caller can surface the failure to the user instead
   * of silently dropping the media.
   */
  const uploadAll = useCallback(
    async (currentContent: string, targetPostId: string): Promise<string> => {
      if (pendingMedia.length === 0) return currentContent;

      const uploaded = await uploadAllPending(targetPostId);
      const newContent = rewriteMediaReferences(currentContent, uploaded);

      // Clear pending media (revokes blob URLs)
      clearPendingMedia();

      await reloadPostMedia(targetPostId);
      return newContent;
    },
    [pendingMedia.length, uploadAllPending, clearPendingMedia, reloadPostMedia],
  );

  /**
   * Persist a post (create or update) together with any pending media.
   * Delegates to the shared, domain-agnostic `persistContentWithMedia` service
   * (the same one the errand and occasion editors use), binding the `posts`
   * API's create/update as its `create`/`update` callbacks.
   */
  const persistPostCb = useCallback(
    async (args: PersistPostInput): Promise<string | null> => {
      const { title, content, subjectId, postId } = args;
      return persistContentWithMedia({
        id: postId,
        content,
        hasPendingMedia: pendingMedia.length > 0,
        uploadPendingMedia: uploadAll,
        create: (c) => posts.createPost(title, c, subjectId).then((p) => p.id),
        update: (id, c) => posts.updatePost(id, title, c, subjectId),
        onUploadProgress: args.onUploadProgress,
      });
    },
    [pendingMedia.length, uploadAll],
  );

  // Return a plain object: every leaf member is already referentially stable
  // on its own (state, ref, or a useCallback), so consumers that destructure a
  // specific member (e.g. `persistPost`, `server.reload`) keep a stable
  // reference for their own `useCallback`/`useEffect` dependency lists. The
  // nested group objects are rebuilt each render, but no consumer depends on
  // their identity.
  return {
    pending: {
      items: pendingMedia,
      isUploading,
      fileInputRef,
      addFiles: handleFileSelect,
      removeAt: removePendingMedia,
      updateAltText: updatePendingMediaAltText,
      uploadAll,
    },
    server: {
      items: postMedia,
      delete: deletePostMedia,
      updateAltText: updatePostMediaAltText,
      reload: reloadPostMedia,
    },
    cursor: {
      position: cursorPosition,
      setPosition: setCursorPosition,
      insertMedia,
    },
    persistPost: persistPostCb,
    totalMediaCount: pendingMedia.length + postMedia.length,
  };
}
