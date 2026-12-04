/**
 * Unit tests for the pure `persistContentWithMedia` service function.
 *
 * `create` / `update` / `uploadPendingMedia` are passed in as callbacks (the
 * caller supplies its own domain API — occasion, errand, …), so each test
 * exercises one branch of the create/update × pending/no-pending matrix by
 * supplying mock callbacks and asserting on their calls. (The post editor's own save
 * path is covered by `usePostMediaManager.test.tsx`, which asserts the args it passes
 * to this service.)
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { persistContentWithMedia } from './persistContent';

/** Minimal no-op upload callback (simulates "no pending media to upload"). */
const noUpload = vi.fn().mockResolvedValue('content');
/** Upload callback that rewrites content. */
const rewriteUpload = vi.fn().mockResolvedValue('rewritten-content');

beforeEach(() => {
  vi.clearAllMocks();
});

// ---------------------------------------------------------------------------
// UPDATE path (id is set)
// ---------------------------------------------------------------------------

describe('persistContentWithMedia — update (id is set)', () => {
  it('writes the body directly when there is no pending media (returns null)', async () => {
    const create = vi.fn();
    const update = vi.fn().mockResolvedValue(undefined);

    const result = await persistContentWithMedia({
      id: 42,
      content: 'body',
      hasPendingMedia: false,
      uploadPendingMedia: noUpload,
      create,
      update,
    });

    expect(result).toBeNull();
    expect(create).not.toHaveBeenCalled();
    expect(update).toHaveBeenCalledWith(42, 'body');
    expect(noUpload).not.toHaveBeenCalled();
  });

  it('uploads pending media first, then writes the rewritten body', async () => {
    const create = vi.fn();
    const update = vi.fn().mockResolvedValue(undefined);

    await persistContentWithMedia({
      id: 7,
      content: 'body',
      hasPendingMedia: true,
      uploadPendingMedia: rewriteUpload,
      create,
      update,
    });

    expect(create).not.toHaveBeenCalled();
    expect(rewriteUpload).toHaveBeenCalledWith('body', 7);
    expect(update).toHaveBeenCalledWith(7, 'rewritten-content');
  });

  it('calls onUploadProgress(true) before upload and onUploadProgress(false) after', async () => {
    const progress = vi.fn();
    await persistContentWithMedia({
      id: 1,
      content: 'C',
      hasPendingMedia: true,
      uploadPendingMedia: rewriteUpload,
      create: vi.fn(),
      update: vi.fn().mockResolvedValue(undefined),
      onUploadProgress: progress,
    });

    expect(progress).toHaveBeenCalledTimes(2);
    expect(progress).toHaveBeenNthCalledWith(1, true);
    expect(progress).toHaveBeenNthCalledWith(2, false);
  });
});

// ---------------------------------------------------------------------------
// CREATE path (id is null)
// ---------------------------------------------------------------------------

describe('persistContentWithMedia — create (id is null)', () => {
  it('creates with the body and returns the new id (no media)', async () => {
    const create = vi.fn().mockResolvedValue(99);
    const update = vi.fn().mockResolvedValue(undefined);

    const createdId = await persistContentWithMedia({
      id: null,
      content: 'body',
      hasPendingMedia: false,
      uploadPendingMedia: noUpload,
      create,
      update,
    });

    expect(createdId).toBe(99);
    expect(create).toHaveBeenCalledWith('body');
    expect(update).not.toHaveBeenCalled();
    expect(noUpload).not.toHaveBeenCalled();
  });

  it('creates, then uploads media against the new id, then writes the body', async () => {
    const create = vi.fn().mockResolvedValue(50);
    const update = vi.fn().mockResolvedValue(undefined);

    const createdId = await persistContentWithMedia({
      id: null,
      content: 'body',
      hasPendingMedia: true,
      uploadPendingMedia: rewriteUpload,
      create,
      update,
    });

    expect(create).toHaveBeenCalledWith('body');
    expect(rewriteUpload).toHaveBeenCalledWith('body', 50);
    expect(update).toHaveBeenCalledWith(50, 'rewritten-content');
    expect(createdId).toBe(50);
  });

  it('calls onUploadProgress around the create-then-update block', async () => {
    const progress = vi.fn();
    await persistContentWithMedia({
      id: null,
      content: 'C',
      hasPendingMedia: true,
      uploadPendingMedia: rewriteUpload,
      create: vi.fn().mockResolvedValue(1),
      update: vi.fn().mockResolvedValue(undefined),
      onUploadProgress: progress,
    });

    expect(progress).toHaveBeenCalledTimes(2);
    expect(progress).toHaveBeenNthCalledWith(1, true);
    expect(progress).toHaveBeenNthCalledWith(2, false);
  });
});

// ---------------------------------------------------------------------------
// Edge cases
// ---------------------------------------------------------------------------

describe('persistContentWithMedia — edge cases', () => {
  it('does not throw when onUploadProgress is undefined and there is pending media', async () => {
    const create = vi.fn();
    const update = vi.fn().mockResolvedValue(undefined);
    // Should not throw.
    await expect(
      persistContentWithMedia({
        id: 1,
        content: 'C',
        hasPendingMedia: true,
        uploadPendingMedia: rewriteUpload,
        create,
        update,
      }),
    ).resolves.toBeNull();
  });
});
