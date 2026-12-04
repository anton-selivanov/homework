import { useState } from 'react';
import { MediaContentContext } from './MediaContentContext';

interface MediaContentProviderProps {
  children: React.ReactNode;
  /**
   * Initial markdown content for the editor. Defaults to `''`.
   *
   * Pass the post's editable text here when editing an existing post so
   * the content is seeded synchronously on first render — no `useEffect`
   * needed to call `setContent(getEditableText(post))`.
   */
  initialContent?: string;
}

/**
 * Provides the editor's markdown text (and its setter) to the subtree.
 *
 * Lives in its own file so the component-only export satisfies the
 * `react-refresh/only-export-components` rule, matching the
 * `UserProvider` / `UserContext` split used elsewhere in this app.
 */
export function MediaContentProvider({ children, initialContent = '' }: MediaContentProviderProps) {
  const [content, setContent] = useState(initialContent);
  return (
    <MediaContentContext.Provider value={{ content, setContent }}>
      {children}
    </MediaContentContext.Provider>
  );
}
