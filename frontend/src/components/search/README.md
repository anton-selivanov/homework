# Search UI (`components/search/`)

The unified search-result card — one row shape for every searchable domain
(post / errand / occasion), so the results list never drifts per domain.

## Files

| File                   | Role                                                                                                                                                           |
| ---------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `SearchResultCard.tsx` | One hit: the domain badge, subject pill (the shared `ui/SubjectBadge`), snippet, and date; the whole card is a single in-app link to the result's detail page. |

## Invariants

- **One card for every domain** — the per-domain accent comes from
  `utils/search.TYPE_META`, not from a second component.
- Navigation stays in-app via `useNavigate` (the same SPA-link rule as
  `markdown/SmartLink`).

## Pointers

- Search controller (debounce, domain filter, layout): `hooks/pages/useSearchPage.ts`.
- The domain metadata (labels/icons): `utils/search.ts`.
