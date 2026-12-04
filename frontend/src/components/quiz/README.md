# Quiz UI (`components/quiz/`)

The quiz building blocks: the shared quiz create/edit fields, and the
QUIZ errand section (link a quiz to an errand + take/retake the quiz).

## Files

| File                       | Role                                                                                                                                                                                                                                                                                                                                                                                                                                                       |
| -------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `QuizFormFields.tsx`       | The shared quiz create/edit fields (title + subject picker) — one implementation for the create page (`QuizNew`) and the inline edit on `QuizDetail`, both driven by the shared `useQuizForm` hook.                                                                                                                                                                                                                                                        |
| `QuizSection.tsx`          | Link a quiz to a QUIZ errand + re-point it (edit mode only, via `canLink`). Its first row is the section's unified header — `Quiz: <name>` + question/submission stats + the 🧩/✏️/⤢/🚀 actions on one line (it replaces the separate "Quiz" card title + "Linked quiz:" label); below it: the 🚀 inline submit button, "⤢ Take fullscreen" (to `/quiz/take/:id`), and the inline `QuizTakeForm` (see `SealedErrandView.tsx` for the sealed assignee view) |
| `QuizTakeForm.tsx`         | Shared “answer the quiz” form — presentational over its host's `useTakeQuiz` slice: question cards (CHOICE / ORDER / MATCH / SORT / TEXT) + per-question answers; the host owns submitting (the section row's 🚀, the take page header's 🚀). Inline on the errand page and full-page on `QuizTake` — both pass the user's `usePageLayout` column count, so the cards render in that many masonry columns                                                  |
| `QuestionMatch.tsx`        | Interactive MATCH question UI: two item sets connected by clicking (with SVG connector lines) — presentational over the `useTakeQuiz` `matches` map (a side-pairing, like the errand page's tasks).                                                                                                                                                                                                                                                        |
| `QuestionOptionEditor.tsx` | The question form's options / items / pairs field: CHOICE options, TEXT keywords (0–1 weight), ORDER items (reorderable correct sequence), MATCH/SORT pairs — presentational over the `useQuizQuestionEdit` slice (the page owns the hook + save), extracted from `pages/QuizQuestionEdit` so the five per-type editors don't inline there (the page passes the whole `form`, like `QuizTakeForm` does with `take`).                                       |
| `QuestionSort.tsx`         | Interactive SORT question UI: a card stack plus target areas, placed by HTML5 drag-and-drop or click-to-place (one area can hold several cards) — presentational over the `useTakeQuiz` `sortPlacements` map.                                                                                                                                                                                                                                              |
| `QuestionList.tsx`         | The quiz's question list shown on the detail page — each row with its type, scoring strategy, prompt, (CHOICE) scored options / (ORDER) the correct sequence, and per-question Edit / Delete behind the shared `ui/MoreMenu` ⋯ menu (like the list pages). Presentational — driven by `useQuizDetail` via the `QuizDetail` page.                                                                                                                           |

## Invariants

- **Presentational over the hook contracts** — the quiz form lives in
  `useQuizForm`, the link/re-link flow in `useQuizLink`. No business logic
  in these components.
- **Sealed rules** come from `domain/permissions.ts`
  (`isSealedErrandAssignee`) — the component receives a resolved `sealed` flag.

## Pointers

- The QUIZ errand surface that hosts `QuizSection`: `pages/ErrandDetail.tsx`
  (via `errands/ErrandKindContent`) and `errands/SealedErrandView`.
- Quiz list/create/detail pages: `hooks/quiz/` + `pages/README.md`.
