// @vitest-environment happy-dom
/**
 * Tests for the post-media composition root (`usePostMediaManager`).
 *
 * The two sub-hooks (`useMediaUpload`, `usePostMedia`), the editor
 * `MediaContentContext`, and the `persistContentWithMedia` service are mocked
 * so each test isolates the *wiring* the manager adds on top of them:
 *   - `uploadAll`'s call sequence + the content-rewrite contract,
 *   - the persist args the manager builds (hasPendingMedia / uploadPendingMedia / create / update),
 *   - the cursor insert-at-position,
 *   - `totalMediaCount`.
 *
 * `rewriteMediaReferences` (pure) is left REAL so the "return content with
 * references rewritten" behaviour is exercised for real, while
 * `persistContentWithMedia` is mocked so we can assert on the args the manager
 * passes.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act } from '@testing-library/react';
import type { RefObject } from 'react';

vi.mock('../../context/MediaContentContext', () => ({
  useMediaContent: vi.fn(),
}));
vi.mock('./useMediaUpload', () => ({
  useMediaUpload: vi.fn(),
}));
vi.mock('./usePostMedia', () => ({
  usePostMedia: vi.fn(),
}));
// Keep the pure helpers real; only stub the top-level persist service.
vi.mock('../../services/persistContent', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../services/persistContent')>();
  return { ...actual, persistContentWithMedia: vi.fn() };
});

import { usePostMediaManager } from './usePostMediaManager';
import { useMediaUpload, type UseMediaUploadReturn } from './useMediaUpload';
import { usePostMedia, type UsePostMediaReturn } from './usePostMedia';
import { useMediaContent } from '../../context/MediaContentContext';
import { persistContentWithMedia } from '../../services/persistContent';
import type { PendingMedia, PostMedia } from '../../types';

// --- Stub helpers for the two sub-hooks -----------------------------------

const mockFileInputRef: RefObject<HTMLInputElement | null> = { current: null };

function stubUpload(overrides: Partial<UseMediaUploadReturn> = {}) {
  const base: UseMediaUploadReturn = {
    pendingMedia: [],
    fileInputRef: mockFileInputRef,
    isUploading: false,
    handleFileSelect: vi.fn(),
    removePendingMedia: vi.fn(),
    updatePendingMediaAltText: vi.fn(),
    uploadAllPending: vi.fn().mockResolvedValue([]),
    clearPendingMedia: vi.fn(),
  };
  vi.mocked(useMediaUpload).mockReturnValue({ ...base, ...overrides });
}

function stubPost(overrides: Partial<UsePostMediaReturn> = {}) {
  const base: UsePostMediaReturn = {
    postMedia: [],
    deletePostMedia: vi.fn().mockResolvedValue(undefined),
    updatePostMediaAltText: vi.fn().mockResolvedValue(undefined),
    reloadPostMedia: vi.fn().mockResolvedValue(undefined),
  };
  vi.mocked(usePostMedia).mockReturnValue({ ...base, ...overrides });
}

function makePending(overrides: Partial<PendingMedia> = {}): PendingMedia {
  return {
    file: new File(['x'], 'pic.png', { type: 'image/png' }),
    preview: 'blob:preview',
    altText: '',
    serverUrl: null,
    ...overrides,
  };
}

function setEditorContent(content: string): ReturnType<typeof vi.fn> {
  const setContent = vi.fn();
  vi.mocked(useMediaContent).mockReturnValue({ content, setContent });
  return setContent;
}

beforeEach(() => {
  vi.clearAllMocks();
  setEditorContent('');
});

// ---------------------------------------------------------------------------
// uploadAll — delegation, content rewrite, ordering, failure
// ---------------------------------------------------------------------------

describe('usePostMediaManager.uploadAll', () => {
  it('returns the content unchanged and does nothing when there is no pending media', async () => {
    const uploadAllPending = vi.fn();
    const clearPendingMedia = vi.fn();
    const reloadPostMedia = vi.fn();
    stubUpload({ pendingMedia: [], uploadAllPending, clearPendingMedia });
    stubPost({ postMedia: [], reloadPostMedia });

    const { result } = renderHook(() => usePostMediaManager('1'));

    const out = await result.current.pending.uploadAll('BODY', '1');

    expect(out).toBe('BODY');
    expect(uploadAllPending).not.toHaveBeenCalled();
    expect(clearPendingMedia).not.toHaveBeenCalled();
    expect(reloadPostMedia).not.toHaveBeenCalled();
  });

  it('uploads, rewrites references, clears pending, then reloads — in that order', async () => {
    const order: string[] = [];
    const uploadAllPending = vi.fn().mockImplementation(async () => {
      order.push('upload');
      return [
        makePending({ altText: 'cat', serverUrl: '/uploads/cat.png', preview: 'blob:preview' }),
      ];
    });
    const clearPendingMedia = vi.fn(() => order.push('clear'));
    const reloadPostMedia = vi.fn(async () => {
      order.push('reload');
    });
    stubUpload({
      pendingMedia: [makePending({ altText: 'cat' })],
      uploadAllPending,
      clearPendingMedia,
    });
    stubPost({ postMedia: [], reloadPostMedia });

    const { result } = renderHook(() => usePostMediaManager('1'));

    const out = await result.current.pending.uploadAll('see ![cat](blob:preview)', '1');

    expect(order).toEqual(['upload', 'clear', 'reload']);
    expect(out).toContain('![cat](/uploads/cat.png)');
    expect(out).not.toContain('blob:preview');
  });

  it('propagates an upload failure and does not clear pending or reload', async () => {
    const uploadAllPending = vi
      .fn()
      .mockRejectedValue(new Error('Some media failed to upload: pic.png'));
    const clearPendingMedia = vi.fn();
    const reloadPostMedia = vi.fn();
    stubUpload({ pendingMedia: [makePending()], uploadAllPending, clearPendingMedia });
    stubPost({ postMedia: [], reloadPostMedia });

    const { result } = renderHook(() => usePostMediaManager('1'));

    await expect(result.current.pending.uploadAll('body', '1')).rejects.toThrow(
      /failed to upload/i,
    );
    expect(clearPendingMedia).not.toHaveBeenCalled();
    expect(reloadPostMedia).not.toHaveBeenCalled();
  });
});

// ---------------------------------------------------------------------------
// persistPost — manager wires hasPendingMedia + uploadPendingMedia
// ---------------------------------------------------------------------------

describe('usePostMediaManager.persistPost', () => {
  it('passes hasPendingMedia=true and an uploadPendingMedia fn when media is pending', async () => {
    (persistContentWithMedia as unknown as ReturnType<typeof vi.fn>).mockResolvedValue(null);
    stubUpload({ pendingMedia: [makePending()] });
    stubPost({ postMedia: [] });

    const { result } = renderHook(() => usePostMediaManager(null));
    await result.current.persistPost({ title: 'T', content: 'C', subjectId: '1', postId: null });

    expect(persistContentWithMedia).toHaveBeenCalledTimes(1);
    const arg = (persistContentWithMedia as unknown as ReturnType<typeof vi.fn>).mock.calls[0][0];
    expect(arg.hasPendingMedia).toBe(true);
    expect(typeof arg.uploadPendingMedia).toBe('function');
    expect(arg.id).toBeNull();
    expect(typeof arg.create).toBe('function');
    expect(typeof arg.update).toBe('function');
  });

  it('passes hasPendingMedia=false when there is no pending media', async () => {
    (persistContentWithMedia as unknown as ReturnType<typeof vi.fn>).mockResolvedValue(null);
    stubUpload({ pendingMedia: [] });
    stubPost({ postMedia: [] });

    const { result } = renderHook(() => usePostMediaManager('5'));
    await result.current.persistPost({ title: 'T', content: 'C', subjectId: '1', postId: '5' });

    const arg = (persistContentWithMedia as unknown as ReturnType<typeof vi.fn>).mock.calls[0][0];
    expect(arg.hasPendingMedia).toBe(false);
    expect(arg.id).toBe('5');
  });
});

// ---------------------------------------------------------------------------
// cursor + totalMediaCount
// ---------------------------------------------------------------------------

describe('usePostMediaManager cursor + totalMediaCount', () => {
  it('inserts a media reference at the tracked cursor via the content setter', () => {
    const setContent = setEditorContent('abc');
    stubUpload({ pendingMedia: [] });
    stubPost({ postMedia: [] });

    const { result } = renderHook(() => usePostMediaManager('1'));

    act(() => result.current.cursor.setPosition(1));
    act(() => result.current.cursor.insertMedia('/uploads/cat.png', 'cat'));

    expect(setContent).toHaveBeenCalledTimes(1);
    expect(setContent.mock.calls[0][0]).toContain('![cat](/uploads/cat.png)');
  });

  it('exposes totalMediaCount as pending + server items', () => {
    stubUpload({ pendingMedia: [makePending(), makePending()] });
    stubPost({ postMedia: [{ id: 1, mediaUrl: '/uploads/a.png' } satisfies PostMedia] });

    const { result } = renderHook(() => usePostMediaManager('1'));
    expect(result.current.totalMediaCount).toBe(3);
  });
});
