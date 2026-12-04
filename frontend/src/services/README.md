# Services

Pure **async** business logic with **no React imports** — the home for multi-step
operations that call the `api/` layer and are worth unit-testing in isolation
from any hook or component.

## `services/` vs `utils/` — the one rule that separates them

Both are React-free and unit-testable. The difference is **synchronicity**:

| Folder      | Rule                                                                                              | Calls `api/`? |
| ----------- | ------------------------------------------------------------------------------------------------- | ------------- |
| `utils/`    | **Synchronous** pure functions — pure transforms, parsing, formatting, URL building.              | No            |
| `services/` | **Asynchronous** pure functions — orchestrate one or more `api/` calls into a single testable op. | Yes           |

**If it doesn't `await` anything, it belongs in `utils/`.** If it `await`s
`api/` calls and combines them into a single operation (e.g. "upload the
pending media, then save the post"), it belongs here. Anything that needs React
state or hooks belongs in `hooks/` (or `pages/`).

## Files

| File                | What it does                                                                                                                                                                                                                                                                                                                                                                                               |
| ------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `persistContent.ts` | `persistContentWithMedia` — the shared create-or-update dance (uploading any pending media first) used by every content‑bearing editor (posts, errands, occasions); each caller binds its own `create`/`update` to its domain `api/` client. The reference rewrite it relies on, `rewriteMediaReferences`, is synchronous and lives in `utils/media/.ts`. React‑free, covered by `persistContent.test.ts`. |

## Conventions

- **No React imports** — a hard rule (matches `utils/`). The React-aware
  composition layer that _calls_ these lives in `hooks/` (see
  `hooks/posts/usePostMediaManager` → `persistPost`).
- **Throw on failure** — like `api/`, a service never swallows an error or
  returns a silent `[]`/empty fallback; the consuming hook surfaces it via
  `useActionError` / `useFormLifecycle`.
- **Unit-testable** — every file has a colocated `*.test.ts` that drives the
  async flow against a mocked `api/` layer.
