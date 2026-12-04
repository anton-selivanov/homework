# Post Editor (`components/post-editor/`)

The create/edit-post surface: a **standalone form** (`PostEditorForm`) that
owns the **title**, **subject**, a **markdown body**, and its **media**, then
persists the result. It is the only place that wires the form hooks, the
media manager, and the editor UI together.

It is hosted on the wide page layouts (the same idiom as the quiz/errand
editors — **no modal**):

- **Edit** — inline on `PostDetail` (`/posts/:id`), toggled by the ✏️
  button; the list page's ✏️ deep-links with `?edit=1` so it opens directly.
- **Create** — `PostNew` (`/posts/new`).

## Files

| File                  | Role                                                                                                                                                                                                                                                                                                                  |
| --------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `PostEditorForm.tsx`  | Top of the cluster. Provides `MediaContentProvider` (the shared markdown text), then renders `PostEditorFormBody`, which wires `usePostMediaManager` + `usePostForm` into the title/subject fields and the `MarkdownEditor`.                                                                                          |
| `MarkdownEditor.tsx`  | Composite editor: `MarkdownToolbar` + an **inline `MediaPanel` drawer** (opened by the toolbar's `🖼 Media` button) + markdown `textarea` + live preview, all in one card. Owns the `textareaRef` + `applyMarkdown` (resolves toolbar transforms against the live caret) and is the **drop target** for dragged media. |
| `MarkdownToolbar.tsx` | Formatting toolbar (bold/italic/strike/code, heading, lists, quote, code-block, rule, link, table, media). Thin over the pure transforms in `utils/markdownFormatting.ts`; reuses `ui/IconButton`.                                                                                                                    |
| `MediaPanel.tsx`      | Media tray: upload (file input), pending-image previews, per-image alt-text editing, **drag source** for pending items, and delete/alt-text for already-saved (`postMedia`) items. Each item's visual is rendered by the shared `markdown/MediaPreview` (tile variant).                                               |
| `*.module.css`        | Per-file styling (CSS Modules — no global classes).                                                                                                                                                                                                                                                                   |

## Data ownership

- **Markdown text** — single source of truth in `MediaContentContext`
  (provided by `PostEditorForm`). The textarea binds to `{ content, setContent }`
  from `useMediaContent()`, and the media layer reads/rewrites that _same_
  string. See the ADR in `ARCHITECTURE.md` for why this is a context and not a
  prop.
- **Media state** — `usePostMediaManager(postId)` is the composition root:
  - `.pending` — in-browser uploads (blob URLs): `addFiles`, `removeAt`,
    `updateAltText`, `uploadAllPending`.
  - `.server` — already-saved media CRUD: list, `delete`, `updateAltText`.
  - `.cursor` — insertion position for drag-and-drop (`setPosition`,
    `insertMedia(url, alt)`).
- **Form + save** — `usePostForm(post, subjects, mediaManager, onSuccess)`:
  title/subject state, `canSave` / `saving` / `mediaUploadLoading` flags, and
  the `persistPost` orchestration (see `services/persistContent.ts`).
  `onSuccess(createdPostId)` receives the created post's id (`null` when
  editing) so the create flow can navigate to the new post.

## Save flow

1. `PostEditorForm` seeds `MediaContentContext` with `getEditableText(post)`
   (or `''` for a new post).
2. The user edits title/subject/markdown and adds or manages media.
3. On submit, `usePostForm` calls `persistPost`:
   - uploads any pending media,
   - rewrites the `![](blob:…)` references in the content to the returned server
     URLs (`rewriteMediaReferences`),
   - then creates the post (new) and updates it with the final content, or
     updates directly (existing).
4. `onSuccess(createdPostId)` fires: the detail page exits edit mode and
   refetches; the create page navigates to `/posts/:id`.

## Invariants

- Content is **markdown**; the `content` field is authoritative. Rendering is
  done only by `MarkdownPreview` / `MarkdownMediaRenderer` (render-only — they
  never mutate the text).
- Media insertion is **caret** driven: drag a tile onto the textarea, or click
  a tile's **Insert** (now available on every device, not just mobile). The
  drag-and-drop DataTransfer contract (`text/uri-list`, `text/plain`,
  `application/x-alt-text`) lives in `utils/media/.ts`
  (`writeMediaDragData` in the panel, `readMediaDragData` in the editor).
- `MediaPanel` renders **inside** the editor card as a drawer (toggled by the
  toolbar's `🖼 Media` button with a count badge) — not as a separate field
  above it. Text formatting lives in the pure, testable
  `utils/markdownFormatting.ts` transforms (driven by `MarkdownToolbar`).
- Blob URLs are **preview-only**. `persistPost` swaps them for server URLs
  before anything is saved; a partial upload (missing `serverUrl`) throws
  rather than silently saving a dangling `blob:` reference.

## Note on the internal split

`PostEditorForm` → `PostEditorFormBody` is a **provider-scoping** split:
`MediaContentProvider` must wrap `PostEditorFormBody` so the body and the media
layer share one markdown string. This is _not_ the generic
"presentational + data-container" pattern the app avoids elsewhere (see the
"page is a single default-export component" convention in `ARCHITECTURE.md`).
Don't collapse it into one component without re-reading that ADR.
