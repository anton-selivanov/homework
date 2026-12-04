# Comments (`components/comments/`)

The threaded comment surface — the family's study notes and replies — shown under
a post, an errand, or an occasion detail page. A comment is a post that carries a
parent (`parentPostId` / a `parentKind` + `parentId`), rendered as a flat list of
top-level comments with a reply tree under each.

## Files

| File                        | Role                                                                                                                                                                                                                                                                                  |
| --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `CommentSection.tsx`        | The thin section view: header, loading/empty states, the top-level thread list (each rendered by `CommentThread`), the new-comment form, and the delete `ConfirmDialog`. Driven by `hooks/posts/useCommentInteractions` (which wraps `useComments` for the network) — no local state. |
| `CommentThread.tsx`         | One comment card + its nested reply subtree (recursive). Presentational; renders each top-level and reply comment so the markup can't drift, and applies the per-branch connector color.                                                                                              |
| `CommentComposer.tsx`       | The shared "write a comment / reply" composer — the textarea plus the Clear (🗑️) + submit (💬) action row. Shared by `CommentSection` (new comment) and `CommentThread` (reply) so the action row can't drift; each host still supplies its state and the `onClear` side effects.     |
| `CommentSection.module.css` | Styling for the section, cards, reply-thread connector lines, and the forms.                                                                                                                                                                                                          |

## Invariants

- **Presentational over the view model** — `hooks/posts/useCommentInteractions`
  (which wraps `useComments` for the fetch/post/reply/delete network calls) owns
  all interaction state + the derived thread structure; `CommentSection` and
  `CommentThread` receive resolved state + callbacks. No business logic in the
  components.
- **Thread grouping is pure** — `utils/commentThreads.ts` (`groupComments`,
  `countDescendants`, re-link helpers) is unit-tested in isolation
  (`utils/commentThreads.test.ts`).
- **Branch colors are computed once** — `utils/commentThreads.ts →`
  `assignBranchColors` assigns each reply branch a connector color in pre-order
  (previously a mutable counter during render), so the assignment is pure +
  unit-tested.
- **Icon actions use the shared `ui/IconButton`** and destructive actions use the
  shared `ui/ConfirmDialog` (the project standard — no hand-rolled emoji buttons,
  no `window.confirm`).
- Markdown bodies render through `markdown/MarkdownMediaRenderer` (the shared
  renderer — media self-heal is the backend's concern, not this component's).

## Pointers

- The surfaces that host it: `pages/PostDetail.tsx`, `pages/ErrandDetail.tsx`,
  `pages/OccasionDetail.tsx`.
- The comment view model: `hooks/posts/useCommentInteractions.ts` (interaction
  state + the derived thread structure; wraps the data hook below).
- The comment data hook + tests: `hooks/posts/useComments.ts`
  (`hooks/posts/useComments.test.tsx`).
- The comment read API adapter: `api/products.ts` (`getComments` — the 5-table
  read, `GET /product/comments`; comments are post rows) and the legacy writes
  (create/delete) in `api/posts.ts`.
