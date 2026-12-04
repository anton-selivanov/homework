/**
 * Domain‑agnostic "persist a content‑bearing resource with optional pending
 * media" — the single create→upload→update / update→upload dance shared by
 * every content‑bearing editor (posts, errands, occasions). The post editor
 * reaches it through `usePostMediaManager.persistPost`; the errand and
 * occasion editors call it directly. Each caller binds its own `create`/
 * `update` to its domain `api/` client.
 *
 * No React imports — plain async, so it is unit‑testable without a render tree.
 */

export interface PersistContentWithMediaArgs<Id extends string | number> {
  /** The resource's existing id (update path), or `null` to create. */
  id: Id | null;
  /**
   * The current markdown body — the single source of truth read from
   * `MediaContentContext` at submit time.
   */
  content: string;
  /** Whether there is local (pending) media to upload before persisting. */
  hasPendingMedia: boolean;
  /**
   * Upload the pending media against `targetId` and return the body with every
   * reference rewritten to its server URL.
   */
  uploadPendingMedia: (content: string, targetId: Id) => Promise<string>;
  /** Create the resource with `content` as its body; return the new id. */
  create: (content: string) => Promise<Id>;
  /** Set the resource's body to `content`. */
  update: (id: Id, content: string) => Promise<unknown>;
  /** Optional: report the upload phase (drives the save button's loading state). */
  onUploadProgress?: (uploading: boolean) => void;
}

/**
 * Persist a content‑bearing resource, uploading any pending media first.
 *
 * - **Update** (id set): upload the pending media (if any) against that id,
 *   then write the rewritten body.
 * - **Create** (id null): create with the current body, then — only if there
 *   is pending media — upload against the new id and re‑write the body with
 *   the server URLs (the media upload needs a target id, so a create‑then‑
 *   update is required).
 *
 * Returns the new id on create, `null` on update. Throws on any failure.
 */
export async function persistContentWithMedia<Id extends string | number>(
  args: PersistContentWithMediaArgs<Id>,
): Promise<Id | null> {
  const { id, content, hasPendingMedia, uploadPendingMedia, create, update, onUploadProgress } =
    args;

  // --- Update (id is set) ---------------------------------------------------
  if (id != null) {
    const finalContent = hasPendingMedia
      ? await withProgress(() => uploadPendingMedia(content, id), onUploadProgress)
      : content;
    await update(id, finalContent);
    return null;
  }

  // --- Create (id is null) --------------------------------------------------
  const createdId = await create(content);
  if (hasPendingMedia) {
    // Upload against the new id, then re‑write the body with the server URLs.
    await withProgress(async () => {
      const finalContent = await uploadPendingMedia(content, createdId);
      await update(createdId, finalContent);
    }, onUploadProgress);
  }
  return createdId;
}

async function withProgress<T>(
  fn: () => Promise<T>,
  onProgress?: (uploading: boolean) => void,
): Promise<T> {
  onProgress?.(true);
  try {
    return await fn();
  } finally {
    onProgress?.(false);
  }
}
