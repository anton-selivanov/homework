# Occasion UI (`components/occasions/`)

The occasion (calendar event) building blocks used outside the weekly grid:
the shared create/edit form, the detail-page card, and the 12-hour datetime
field row.

## Files

| File               | Role                                                                                                                                                                                                                                                                                                                                                                       |
| ------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `OccasionForm.tsx` | The shared occasion create/edit form (title, subject, start/end, location, color, description). Presentational — takes the `useOccasionForm` hook + media manager (mirrors `errands/ErrandForm`). Rendered by the `EditOccasion` page.                                                                                                                                     |
| `OccasionCard.tsx` | The presentational occasion detail card (description, location, start/end, color). Pure UI — the `OccasionDetail` page owns the fetch and passes the occasion in.                                                                                                                                                                                                          |
| `DateTimeRow.tsx`  | Reusable date + time field pair for occasion forms, rendered on the shared `TextField` primitives (a `type="date"` + a `type="time"`, so it keeps the kit's one labelled-field look); presentational — the parent owns the `DateTimeField` value and passes an `onChange` patch (the row only converts between the 12-hour field model and the native 24-hour time input). |

## Invariants

- **Presentational only** — the fetch lives in the page controllers
  (`hooks/occasions/`), the datetime state lives in `useOccasionDateTime`.
- Datetime formatting goes through `utils/timezone` (`formatLocalDate/Time`) —
  never `Date.toISOString()` for API datetimes.

## Pointers

- The weekly grid (the other occasion surface): `components/schedule/`.
- The occasion form contract: `hooks/occasions/useOccasionForm.ts`, rendered by
  `OccasionForm.tsx` (the shared form, mirroring `errands/ErrandForm`).
