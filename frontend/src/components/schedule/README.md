# Schedule Grid (`components/schedule/`)

The schedule ("occasion view"), now shown in three views: **Week** (the time
grid), **Month** (a calendar with per-day occasion chips), and **Year** (a
12-tile "year at a glance"). The week view keeps the desktop 7-day grid (phones
≤ 768px get the single-day view with a day-chip selector). This directory is
**presentational + interaction wiring only**; date, overlap, and pixel
calculations live in the pure, unit-tested `utils/schedule/.ts` (week) and
`utils/schedule/.ts` (month/year). Editing is unchanged across views — it
happens in the week grid + occasion pages (drill down: Year → Month → Week).

## Files

| File                       | Role                                                                                                                                                                                                      |
| -------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `WeeklyGrid.tsx`           | Composition root. Desktop (7-day) or mobile (single-day) body, week nav wiring.                                                                                                                           |
| `WeekNavBar.tsx`           | Prev / Today / Next + "Add" — shared by all views; the nav unit is a day (mobile) / week / month / year, with an optional `title` heading and an optional `viewSwitcher` rendered before the nav buttons. |
| `DayHeaderCell.tsx`        | One day-of-week header cell (name + number + "today" highlight).                                                                                                                                          |
| `DayChipRow.tsx`           | Mobile-only: the horizontal day-selector chips.                                                                                                                                                           |
| `DayColumn.tsx`            | One day's vertical slot column; renders its `EventBlock`s and the "now" line.                                                                                                                             |
| `TimeColumn.tsx`           | The 06:00–19:00 hour rail down the left edge.                                                                                                                                                             |
| `EventBlock.tsx`           | One positioned event block (title + time). Pure — takes its `style` in.                                                                                                                                   |
| `CurrentTimeIndicator.tsx` | The "now" line across the grid.                                                                                                                                                                           |
| `ScheduleViewSwitcher.tsx` | The Week / Month / Year segmented control, rendered in the title/nav row. Controlled — the parent owns `value`.                                                                                           |
| `MonthlyGrid.tsx`          | Month view: 6×7 calendar with per-day occasion chips; day → Week view, chip → detail.                                                                                                                     |
| `YearlyGrid.tsx`           | Year view: 12 month tiles (count + hint); month → Month view.                                                                                                                                             |

## Data flow

All the math is pure (`utils/schedule/.ts`); the components just render and
wire clicks. `occasions`/`errands` become `TimeEvent`s first, then are grouped
per day, then positioned.

```
 Occasion[] / Errand[]
   │   utils/schedule/.ts · utils/schedule/.ts  (clamp to the grid window)
   ▼
 TimeEvent[]
   │   hooks/useWeekGrid  (memoized: weekDates, eventsByDate, weekLabel)
   ▼
 { weekDates, eventsByDate, weekLabel }
   │
   ▼
 WeeklyGrid  ──────────────────────────────┬────────────────────────────┐
   │                                       │                            │
   WeekNavBar                       (desktop) 7× DayHeaderCell      (mobile) DayChipRow
   │                                       │
   TimeColumn        +      DayColumn × 7  (or × 1 on mobile)
                                        └──► EventBlock (per event, from getEventLayout)
                                            + CurrentTimeIndicator (the "now" line)
```

## Invariants

- **Pure logic stays in `utils/schedule/.ts`.** Grid-window constants
  (`GRID_START_HOUR`…`GRID_END_HOUR`, `HOUR_PX`), week dates, overlap detection,
  column layout (`getEventLayout`), px positioning, and click→hour all live there
  and are unit-tested (`scheduleLayout.test.ts`). A component that re-derives any
  of this belongs in the util instead.
- **One grid window.** 06:00–20:00 is defined once in `scheduleLayout.ts` and is
  shared with `utils/schedule/` (event clamping) — so the two can't drift.
- **One mobile/desktop boundary.** `WeeklyGrid` switches via `useScheduleGrid()`
  (`hooks/useMediaQuery`), which stays in sync with `utils/breakpoints.ts` —
  enforced by `breakpoints.test.ts` (it fails if the CSS `@media` boundary drifts).
- **Week navigation is controlled.** The parent owns `currentWeekStart` and gets
  the new value back via `onWeekChange`; `WeeklyGrid` does not own the week.
- **"Now" is computed at render time** (`new Date()` in `WeeklyGrid`), not
  memoized — so the "today" highlight and the "now" line stay correct if the
  component is mounted across midnight. `useWeekGrid` deliberately does not
  return `today` / `todayStr` for this reason.
- **`EventBlock` stops click propagation** (`e.stopPropagation()`) so clicking an
  event does not also fire the day-column slot handler (which opens Add Occasion).

## Pointers

- The occasion fetch + view (week/month/year) state: `pages/Schedule.tsx` and `hooks/occasions/useSchedulePage.ts`.
- Month/year pure helpers (dates, labels, shift, per-month counts): `utils/schedule/.ts`.
- Building a `/schedule/edit?...` URL: `utils/schedule/.ts`.
- Clickable slot → new occasion draft: `utils/schedule/.createDraftEvent` + `WeeklyGrid.onAddEvent`.
