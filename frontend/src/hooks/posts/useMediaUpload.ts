/**
 * Hook for file selection, upload orchestration, and blob URL lifecycle
 * management of pending (not-yet-attached) media.
 *
 * Blob URL lifecycle: a `blobUrls` ref tracks every live `blob:` preview URL.
 * URLs are added when media is selected and removed (revoked exactly once)
 * whenever the preview is dropped or replaced. On unmount, any remaining live
 * blob URLs are revoked — no separate "mirror the state" ref is needed.
 *
 * Part of the post-media trio: `useMediaUpload` (this — local blob lifecycle
 * and the `uploadAllPending` handoff) is composed by `usePostMediaManager`
 * alongside `usePostMedia` (server-side CRUD). `uploadAllPending(postId)` is
 * the one place a pending item gains its `serverUrl`; afterwards the item
 * no longer depends on this hook's blob preview.
 */
import { useState, useCallback, useRef, useEffect } from 'react';
import type { PendingMedia } from '../../types';
import { media } from '../../api/media';
import { failedMediaError } from '../../utils/errors';

export interface UseMediaUploadReturn {
  /** Pending local media not yet uploaded */
  pendingMedia: PendingMedia[];
  /** Ref for the hidden file input */
  fileInputRef: React.RefObject<HTMLInputElement | null>;
  /** Whether media are currently being uploaded */
  isUploading: boolean;
  /** Add files from file input or drag-drop (adds as pending; no upload) */
  handleFileSelect: (files: FileList | null) => void;
  /** Remove a pending media by index */
  removePendingMedia: (index: number) => void;
  /** Update alt text for a pending media */
  updatePendingMediaAltText: (index: number, text: string) => void;
  /** Upload all pending media that don't have a serverUrl yet. Returns updated list. */
  uploadAllPending: (postId: string) => Promise<PendingMedia[]>;
  /** Clear all pending media and revoke their blob URLs */
  clearPendingMedia: () => void;
}

export function useMediaUpload(): UseMediaUploadReturn {
  const [pendingMedia, setPendingMedia] = useState<PendingMedia[]>([]);
  const [isUploading, setIsUploading] = useState(false);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  // Live `blob:` preview URLs. Tracks only what actually needs revoking.
  const blobUrls = useRef<Set<string>>(new Set());

  const isBlobUrl = (url: string) => url.startsWith('blob:');

  /** Revoke a preview URL (if it is a live blob URL) and forget it. */
  const revokeBlobUrl = useCallback((url: string) => {
    if (!isBlobUrl(url)) return;
    if (blobUrls.current.delete(url)) {
      URL.revokeObjectURL(url);
    }
  }, []);

  // Revoke any blob URLs still live when the component unmounts.
  useEffect(() => {
    const urls = blobUrls.current;
    return () => {
      urls.forEach((url) => URL.revokeObjectURL(url));
      urls.clear();
    };
  }, []);

  /**
   * Upload a single file to the backend and return the server URL.
   *
   * **Throws** on failure (with the file name in the message), per the
   * project's "API methods throw; the caller surfaces the failure" rule.
   */
  const uploadFile = useCallback(
    async (targetPostId: string, file: File, altText: string): Promise<string> => {
      const formData = new FormData();
      formData.append('file', file);
      formData.append('altText', altText || '');
      const result = await media.uploadPostMedia(targetPostId, formData);
      const url = result?.url;
      if (!url) {
        throw new Error(`Backend returned no URL for "${file.name}"`);
      }
      return url;
    },
    [],
  );

  /** Add files from file input or drag-drop (no upload — media stay pending) */
  const handleFileSelect = useCallback((files: FileList | null) => {
    if (!files) return;
    const newMedia: PendingMedia[] = [];
    for (let i = 0; i < files.length; i++) {
      const file = files[i];
      const preview = URL.createObjectURL(file);
      blobUrls.current.add(preview);
      newMedia.push({
        file,
        preview,
        altText: file.name,
        serverUrl: null,
      });
    }

    if (newMedia.length === 0) return;
    setPendingMedia((prev) => [...prev, ...newMedia]);
  }, []);

  /** Remove a pending media by index */
  const removePendingMedia = useCallback(
    (index: number) => {
      setPendingMedia((prev) => {
        const med = prev[index];
        if (med) revokeBlobUrl(med.preview);
        return prev.filter((_, i) => i !== index);
      });
    },
    [revokeBlobUrl],
  );

  /** Update alt text for a pending media */
  const updatePendingMediaAltText = useCallback((index: number, text: string) => {
    setPendingMedia((prev) =>
      prev.map((med, i) => (i === index ? { ...med, altText: text } : med)),
    );
  }, []);

  /** Clear all pending media and revoke their blob URLs */
  const clearPendingMedia = useCallback(() => {
    setPendingMedia((prev) => {
      prev.forEach((med) => revokeBlobUrl(med.preview));
      return [];
    });
  }, [revokeBlobUrl]);

  /**
   * Upload all pending media that don't have a `serverUrl` yet.
   *
   * Throws a single `Error` naming every failed file if **any** upload fails.
   * Successful uploads still revoke their blob previews before the throw.
   */
  const uploadAllPending = useCallback(
    async (targetPostId: string): Promise<PendingMedia[]> => {
      setIsUploading(true);
      try {
        const failures: string[] = [];
        const updated: PendingMedia[] = [];
        for (const med of pendingMedia) {
          if (med.serverUrl) {
            updated.push(med);
            continue;
          }
          try {
            const serverUrl = await uploadFile(targetPostId, med.file, med.altText);
            revokeBlobUrl(med.preview);
            // Keep `preview` as the ORIGINAL blob URL: the markdown content
            // references that blob URL (inserted via drag/insert before the
            // upload), and `rewriteMediaReferences` needs it to map each
            // reference onto `serverUrl`. The blob is already revoked and the
            // pending list is cleared right after the upload, so nothing
            // renders from the stale preview anymore.
            updated.push({ ...med, serverUrl });
          } catch (err) {
            failures.push(med.file.name);
            console.error(
              `Failed to upload media file "${med.file.name}" to post ${targetPostId}:`,
              err,
            );
          }
        }
        if (failures.length > 0) {
          throw failedMediaError(failures);
        }
        return updated;
      } finally {
        setIsUploading(false);
      }
    },
    [pendingMedia, uploadFile, revokeBlobUrl],
  );

  // Return a plain object: every member is already referentially stable on
  // its own (state, ref, or a useCallback), so consumers that destructure a
  // specific member keep a stable reference without this wrapper needing to
  // be memoized. `usePostMediaManager` depends on the individual stable
  // members, not on the identity of this object.
  return {
    pendingMedia,
    fileInputRef,
    isUploading,
    handleFileSelect,
    removePendingMedia,
    updatePendingMediaAltText,
    uploadAllPending,
    clearPendingMedia,
  };
}
