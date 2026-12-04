# Post UI (`components/posts/`)

Post **display** + feed controls (the read path). Authoring — the editor and
media management — lives in `post-editor/`.

## Files

| File                    | Role                                                                                                                                                                                                         |
| ----------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `PostCard.tsx`          | One post in a feed: title, markdown body, date, author. Whole-card click is a mouse convenience only — the accessible control is the title button.                                                           |
| `PostsControlPanel.tsx` | Feed controls: subject filter, layout columns (1–4, the shared `usePageLayout` preference), the errand-reports toggle, and the "New post" CTA (EDITOR+). Presentational — the state lives in `usePostsPage`. |

## Invariants

- **Presentational over the feed controller** — state + actions live in
  `hooks/posts/usePostsPage`; the panel receives values + callbacks.
- The markdown body renders through the shared `markdown/MarkdownMediaRenderer`
  (one render pipeline for all surfaces).

## Pointers

- Feed controller: `hooks/posts/usePostsPage.ts`.
- Authoring (editor + media): `components/post-editor/README.md`.
- The read-only render pipeline: `components/markdown/README.md`.
