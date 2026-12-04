import { createContext, useContext } from 'react';

/**
 * The markdown content being edited for the current post, plus its setter.
 *
 * This is the single owner of the editor's text. Media operations that need
 * to read or rewrite the content (delete a media reference, change alt text,
 * insert at cursor) consume this context instead of receiving
 * `currentContent` / `onContentChange` threaded through components — which
 * keeps `MediaPanel`, `MarkdownEditor`, and the media hooks from depending on
 * the form's content prop surface.
 *
 * Do not inline content into the media hooks without re-evaluating the
 * coupling costs (4–5 level prop threading). See
 * `ARCHITECTURE.md` → "ADR — why editor content lives in MediaContentContext".
 *
 * Provided by `MediaContentProvider` (see `components/post-editor/PostEditorForm.tsx`).
 */
export interface MediaContentValue {
  content: string;
  setContent: (value: string) => void;
}

export const MediaContentContext = createContext<MediaContentValue | null>(null);

/** Read the current editor content and its setter. */
export const useMediaContent = () => {
  const ctx = useContext(MediaContentContext);
  if (!ctx)
    throw new Error(
      'useMediaContent must be used within a <MediaContentProvider> (see PostEditorForm)',
    );
  return ctx;
};
