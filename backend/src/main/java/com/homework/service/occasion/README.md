# `service/occasion` — the occasion service

An occasion is a `post` base row with the `["occasion"]` kind and an occasion window
(`startAt` / `endAt` / `color` / `location`) in its registry-governed `OccasionSpec`. This
package is the occasion's wire-facing service over that shape.

> The full design — the 5-table model, the occasion spec, the calendar grid — is owned by
> [`../../ARCHITECTURE.md`](../../../../../../../ARCHITECTURE.md). This README only lists
> the package and its local rules.

## Layout

| File             | Role |
| ---------------- | ---- |
| `OccasionService`| The occasion CRUD + window validation over the wire-shaped `Occasion` contract (create / update / delete / list / by-id), delegating the 5-table rows to `service/product` (the `OccasionRow` carrier now lives in `carrier/`). |

## Local rules

- **An occasion is a base row, not its own table.** The row lives in `product` with the
  `["occasion"]` kind; the window / color / location live in `OccasionSpec`. Do not add an
  occasion-specific table or a second storage path.
- **Window validation.** `startAt` must precede `endAt`; the service owns that rule.
- **The carrier is `carrier.OccasionRow`.** The read source (`ProductSource`) and write
  path (`ProductWrites`) share it — keep the occasion-specific window fields there.
