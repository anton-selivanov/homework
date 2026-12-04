# UI Primitives

Shared, low-level components in `src/components/ui/`. Each primitive solves **one**
problem and is intentionally framework-agnostic (no app-specific imports).

**Props live with the code** (one owner per prop): each prop is documented on the
component's props interface in the component file — the IDE hover shows the full
type + description. This README keeps what the code can't say: the decision guide,
each component's role, and a usage example.

## Decision Guide

| Need                                                                                                                | Use                      |
| ------------------------------------------------------------------------------------------------------------------- | ------------------------ |
| Two-button confirmation (e.g. "Delete?")                                                                            | `ConfirmDialog`          |
| Deleting an entity — the fixed "Delete X?" destructive pattern (name + "cannot be undone")                          | `DeleteConfirm`          |
| Inline action notice — error (`tone="error"`) or success (`tone="success"`)                                         | `InlineBanner`           |
| "Loading…" / "Error + Retry" for a one-shot fetch                                                                   | `ResourceState`          |
| Color swatch picker (fixed palette)                                                                                 | `ColorPicker`            |
| A button — `primary` / `secondary` / `danger` / `ghost` (quiet), `md` / `sm` sizes, `<button>` or a router `<Link>` | `Button`                 |
| Move a list item earlier / later (↑ / ↓ reorder pair)                                                               | `ReorderButtons`         |
| The "Cancel + Save" form-footer row (editor forms)                                                                  | `FormActions`            |
| Icon action button (✏️ edit / 🗑️ delete / 💾 save)                                                                  | `IconButton`             |
| Tuck actions (Edit/Delete) behind a quiet "⋯" menu                                                                  | `MoreMenu`               |
| "Nothing yet" empty (list/detail) + "that item is gone" not-found (detail/edit) block                               | `EmptyState`             |
| A content section's top row — `<h2>` title + "(N)" count + right-hand actions                                       | `SectionHeader`          |
| A list card's header row — `<h3>` title + subject pill + right-hand actions (post / errand / quiz cards)            | `CardHeader`             |
| A card/detail "meta line" — the hairline-topped muted row (Author · Created · Due · Kind; sealed notes)             | `MetaRow`                |
| The "open the report post" indigo link (⚡ Report → / View proof →)                                                 | `ReportLink`             |
| Small labelled pill flagging a card (⚑ report, 💬 comment)                                                          | `Badge`                  |
| Subject-name pill (auto-colored by the subject's own color)                                                         | `SubjectBadge`           |
| Floating "+" create button (mobile)                                                                                 | `Fab`                    |
| 1–4 "layout columns" select (shared list preference)                                                                | `LayoutColumnsSelect`    |
| Labelled on/off toggle (checkbox) in a form                                                                         | `CheckboxField`          |
| Labelled single-line text input (name/email/number/…)                                                               | `TextField`              |
| A "type to search" box with a leading 🔍 icon (search field)                                                        | `SearchField`            |
| Labelled `<select>` with options (+ a placeholder)                                                                  | `SelectField`            |
| Labelled filter `<select>` with per-option counts + "All (N)"                                                       | `FilterSelect`           |
| Labelled multi-line `<textarea>` (description, notes)                                                               | `TextAreaField`          |
| Labelled custom control (e.g. a `ColorPicker`) + hint                                                               | `Field`                  |
| Page top bar — list / edit / detail (`layout="detail"`); back + selector + title + actions                          | `PageHeader`             |
| The "+" create button (domain glyph + a blue "+" badge)                                                             | `CreateButton`           |
| Star toggle on a detail page (add / remove a favourite)                                                             | `FavouriteButton`        |
| Admin 🌱 toggle on a detail page (add / remove an entity to the active seeder)                                      | `SeederToggleButton`     |
| A segmented "pick one of N" switch (edit/preview; Week/Month/Year)                                                  | `SegmentedControl`       |
| A "list of cards" — empty state + masonry/flex + optional infinite scroll                                           | `CardGrid`               |
| A multi-column masonry (tetris) layout                                                                              | `MasonryGrid`            |
| An infinite-scroll trigger (`onLoadMore` when it scrolls into view)                                                 | `InfiniteScrollSentinel` |
| The detail-page "main content + 360px aside" grid                                                                   | `DetailSplit`            |
| Copy the page's app path to the clipboard (🔗 → ✓)                                                                  | `CopyLinkButton`         |
| An icon on/off toggle with `aria-pressed` (⚑ reports / 💬 comments / 🗄️ archived)                                   | `ToggleIconButton`       |
| Catch render errors in a subtree (fallback + retry)                                                                 | `ErrorBoundary`          |

> **Rule of thumb:** if the problem is "ask the user yes/no", reach for
> `ConfirmDialog`. Don't build a bespoke control — compose these instead.
> Cards with a generic white-box shell add the global `ui-card` class
> (`styles/card.css`) instead of re-declaring the shell.

---

## `ConfirmDialog`

Lightweight two-button confirmation. Replaces `window.confirm()`.
Focuses the confirm button on mount; closes on `Escape`.

### Example

```tsx
<ConfirmDialog
  title="Delete Post"
  message={`Are you sure you want to delete "${post.title}"?`}
  confirmLabel="Delete"
  variant="destructive"
  onConfirm={handleDelete}
  onCancel={() => setDeleteTarget(null)}
/>
```

> **Convention:** use `DeleteConfirm` (below) for deleting an entity — it
> fixes the "Delete X?" title, the "Delete" label, the destructive variant,
> and the "This cannot be undone." suffix, so every delete dialog in the app
> reads the same.

---

## `DeleteConfirm`

The destructive delete pattern shared by every surface that deletes an entity
(post, occasion, errand, quiz, question, comment, subject). Wraps
`ConfirmDialog` with the fixed delete defaults, so callers only supply the
variable parts — the entity name, the question text, and the handlers. The
" This cannot be undone." suffix is appended automatically. Renders nothing
when `open` is `false` (replaces the `{open && <…/>}` guard at call sites).

### Example

```tsx
{
  deleteTarget && (
    <DeleteConfirm
      entity="Subject"
      message={`Delete "${deleteTarget.name}"? Posts, occasions and errands under it keep their data but lose the link.`}
      onConfirm={handleConfirmDelete}
      onCancel={cancelDelete}
    />
  );
}
```

---

## `InlineBanner`

Inline, in-flow notification for a just-happened action — one control for both
an **error** (`tone="error"`) and a **success** (`tone="success"`). Replaces the
former `ActionErrorBanner` + `SuccessBanner` (the same control in two colors).

- `tone="error"` → red, `role="alert"` (an assertive ARIA live region); pairs
  with `useActionError`.
- `tone="success"` → green, `role="status"` (a polite ARIA live region).

The dismiss "×" only renders when `onDismiss` is supplied, so a purely
informational banner can omit it. Colors and radius come from the design tokens
(`styles/tokens.css`) and match `Toast`, so inline banners and toasts read as the
same visual family.

### Examples

```tsx
const action = useActionError('Failed to save');
action.run(() => api.save().then(refetch));
{
  action.error && <InlineBanner tone="error" message={action.error} onDismiss={action.clear} />;
}

const [ok, setOk] = useState(false);
// … on success: setOk(true)
{
  ok && <InlineBanner tone="success" message="Quiz linked." />;
}
```

> **Distinction from `ResourceState`:** use `InlineBanner tone="error"` for
> **mutations** (POST/PUT/DELETE) that fail. Use `ResourceState` for **reads**
> (GET) that fail.

---

## `ResourceState`

Shared "Loading…" / "Error + Retry" for one-shot data loads — the natural
companion to `useFetchResource`. Renders **nothing** on success, so it composes
cleanly inside any layout.

### Example

```tsx
const { data, loading, error, refetch } = useFetchResource(() => api.getList(), []);

if (loading || error) {
  return (
    <ResourceState
      loading={loading}
      error={error}
      onRetry={refetch}
      errorFallback="Failed to load items"
    />
  );
}
// …render data…
```

---

## `ColorPicker`

Fixed-palette color swatch picker (6 colors: Blue, Red, Green, Orange,
Purple, Teal). Displays a checkmark on the selected swatch.

### Example

```tsx
<ColorPicker color={form.color} onColorChange={form.setColor} />
```

> **Note:** the palette is hardcoded in this component. If a different set of
> colors is needed, extend the `COLORS` array or create a variant.

---

## `Button`

The canonical button primitive — the single source of truth for the app's CTA
look. Four tones (`primary` / `secondary` / `danger` / `ghost`) × two sizes
(`md` / `sm`), rendered as a `<button>` or a router `<Link>` (when `to` is
set). `ghost` is the quiet "Clear / Reset / Retry" text tier; `sm` the compact
inline/toolbar tier. For a form's primary action pass `type="submit"` (with
`loading` / `loadingLabel`).

### Example

```tsx
<Button variant="secondary" onClick={onCancel}>Cancel</Button>
<Button onClick={onSave} loading={saving} loadingLabel="Saving…">Save</Button>
<Button to={`/posts/new?habitErrand=${id}`}>Write proof to complete</Button>
<Button variant="ghost" size="sm" onClick={resetFilters}>Reset</Button>
```

---

## `FormActions`

The shared "Cancel + Save" form-footer row (right-aligned, `nowrap`, 10px gap).
Cancel renders through `ui/Button` (`secondary`); the primary `type="submit"`
`ui/Button` is passed as `children`, so the caller owns its label / loading
state.

### Example

```tsx
<FormActions onCancel={onCancel} cancelDisabled={saving}>
  <Button type="submit" loading={saving} disabled={!canSave}>
    {isEditing ? 'Update' : 'Create'}
  </Button>
</FormActions>
```

> **Convention:** editor forms render their action row through `FormActions`
> instead of a local `.actions` block; pass a `className` for host-specific
> chrome (the post editor's sticky mobile bar is the reference case).

---

## `Fab`

Floating action button — the primary "create" affordance on small viewports.
Visually a circular icon; `label` is used for `aria-label` only.

### Example

```tsx
<Fab label="Post" icon="+" onClick={() => navigate('/posts/new')} />
```

---

## `ErrorBoundary`

Class component that catches render-time errors in a subtree and shows a
friendly fallback (with "Try again") instead of a blank screen. Wraps
`AppRoutes` in `AppShell`.

### Example

```tsx
<ErrorBoundary>
  <AppRoutes />
</ErrorBoundary>
```

---

## `SubjectBadge`

A pill for a subject's name. With a hex `color` it paints the pill in that
color with auto-picked readable text (see `utils/subjectColor`); otherwise it
keeps the caller's fallback swatch (`className`, or the base).

### Example

```tsx
<SubjectBadge
  name={quiz.subjectName ?? 'No subject'}
  color={subjectColor}
  className={styles.badge}
/>
```

> **Convention:** use `SubjectBadge` for subject-name pills instead of
> hand-rolling a `<span>` + inline `background`/`color` + `readableTextOn(...)`.

## `IconButton`

The small, accessible icon action button — the "✏️ edit / 🗑️ delete / 💾 save"
control shared across the detail and list surfaces. Owns the sizing, the
hover/active/focus/disabled states, the 44px mobile touch target, and (via
`label`) both `aria-label` and the `title` tooltip.

### Example

```tsx
<IconButton icon="✏️" label="Edit" onClick={onEdit} />
<IconButton icon="🗑️" label="Delete" onClick={onDelete} disabled={deleting} />
<IconButton icon="💾" label="Save" onClick={save} tone="inverse" />
<IconButton icon="✕" label="Remove" tone="destructive" onClick={onRemove} />
```

> **Convention:** use `IconButton` for icon action buttons instead of
> hand-rolling `<button className={styles.iconBtn}>✏️</button>` per page.

## `CreateButton`

The shared "+" create button — a domain glyph (📄 / 🧩 / 👤 / 📚 / 📋 / 💡) with a
small blue "+" badge — the single "new X" affordance for the Posts, Quizzes,
Users, Subjects and Errands surfaces. Presentational: the caller supplies the
glyph and the action.

### Example

```tsx
<CreateButton icon={'📄\uFE0F'} label="New post" onClick={() => navigate('/posts/new')} />;
{
  /* An open "new errand" form toggles to a close (✕) state: */
}
<CreateButton
  icon={'📋\uFE0F'}
  label="New errand"
  active={open}
  onClick={() => setOpen((o) => !o)}
/>;
```

> **Convention:** use `CreateButton` for "create a new …" actions instead of
> hand-rolling a glyph + badge `<button>` per surface. Mobile-hiding is the
> caller's job (pass a `className`).

## `FavouriteButton`

The shared favourite toggle — a star (☆ → ★) button on the detail pages. A thin
wrapper around `IconButton` that centralises the star glyph + the "Add / Remove
from favourites" label logic.

> **Note:** the Favourites _page_ uses its own borderless card star (a "remove"
> action, a different interaction) and does not use this.

### Example

```tsx
<FavouriteButton isFavourite={fav.has(post.id)} onToggle={() => fav.toggle(post.id)} />
```

> **Convention:** use `FavouriteButton` for the detail-page favourite star
> instead of hand-rolling the star `IconButton` per page.

## `SeederToggleButton`

The shared admin 🌱 seeder toggle — a **stateful** sprout button (on top of
`ToggleIconButton`, `dim` model: greyscaled + faded = not captured, full colour
= captured, with `aria-pressed`) used on the detail pages and the admin menus.
Callers render it only when `useSeederToggle` reports `canToggle` (an ADMIN
with an active-editable seeder), so it is invisible to everyone else.

> **Convention:** use `SeederToggleButton` for the detail-page 🌱 toggle instead of
> hand-rolling the sprout button per page.

## `LayoutColumnsSelect`

The shared 1–4 "layout columns" control on the list surfaces and the detail /
edit pages. Presentational: `value` in, `onChange` out — wire it to
`usePageLayout().setColumns` so the choice persists to settings and applies
app-wide. Hidden below the mobile breakpoint (the layout is forced to 1 column
there).

> **Structure note (don't "simplify" this):** the visible control (⊞ glyph,
> number, chevron) is drawn by plain spans; the real `<select>` is a full-size
> overlay at `opacity: 0`. Browsers are inconsistent about the native frame
> they draw on a `<select>` (some show their own border despite
> `appearance:none; border:none` — a double border, offset from the wrapper's),
> so the element is hidden outright. Opacity never disables hit-testing, so
> the invisible `<select>` still owns clicks, keyboard selection, the option
> popup, and the accessible name/value. If you restructure this, keep the
> interaction on a real `<select>` (or replace it with an accessible listbox)
> — don't just make the select visible again.

### Example

```tsx
const layout = usePageLayout();
<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />;
```

> **Convention:** use `LayoutColumnsSelect` for the 1–4 layout control instead
> of hand-rolling a `<select>` per list page.

## `PageHeader`

The shared page header — the one top bar every list and edit page uses. The
right-hand actions are a slot (`children`) so each page keeps its own
`CreateButton` / Save / Cancel / filter group.

Three layouts:

- `'center'` (default) — the 3-column grid the admin + edit pages use: `[back + slot] · title · [actions]`, title centred.
- `'spread'` — the flex space-between row: `[back + slot] · title · [actions]`.
- `'list'` — the top-level list pages (no back button): `title · [toolbar] · [actions]`, title left, an optional centred filter toolbar, actions right.

### Example

```tsx
<PageHeader
  title="Users"
  onBack={() => navigate('/admin')}
  backAriaLabel="Back to Admin"
  leadingSlot={<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />}
>
  <CreateButton icon={'👤\uFE0F'} label="New user" onClick={() => navigate('/users/new')} />
</PageHeader>
```

> **Convention:** use `PageHeader` for a page's top bar — back + layout select +
> title + actions on the back-button pages, or the `list` variant (title +
> filter toolbar + actions) on the top-level list pages — instead of
> hand-rolling `.header` / `.leftWrap` / `.title` per page.

## `MoreMenu`

A quiet "⋯" trigger button that opens a small popover of actions — tucks
secondary actions (e.g. Edit / Delete on a card) behind one low-key dot so a
list reads as content first, actions second.

The popup follows the WAI-ARIA **menu** pattern: a real `<button>` trigger
(`aria-haspopup="menu"` + `aria-expanded`), a `role="menu"` popup with
`role="menuitem"` choices; opening focuses the first item, `Escape` / an
outside press close it and return focus to the trigger, Arrow ↑/↓ and Home/End
walk the items, and `destructive` items render in the danger color.

`MoreMenuItem` is `{ icon: ReactNode; label: string; onClick: () => void; destructive?: boolean }`.

### Example

```tsx
<MoreMenu
  items={[
    { icon: '✏️', label: 'Edit', onClick: onEdit },
    { icon: '🗑️', label: 'Delete', onClick: onDelete, destructive: true },
  ]}
/>
```

> **Convention:** use `MoreMenu` to group secondary card/list actions instead of
> a row of `IconButton`s — keep exactly one always-visible control (the ⋯).

## `CheckboxField`

The shared "toggle one setting on/off" field (user flags, subject visibility,
an errand's "Recurring" flag, the Settings toggles, …) — one component, one
look for the whole app. The native input stays focusable and in the
accessibility tree (visually hidden, **not** `display:none`) with a 20px
branded box drawn in its place; an optional muted `hint` rides along on the
same line, and clicking anywhere on the row toggles the box (the input is
wrapped by the `<label>`).

### Example

```tsx
<CheckboxField
  label="Parent subject (hidden from kids)"
  hint="(only staff can unhide)"
  checked={form.parent}
  onChange={form.setParent}
/>
```

> **Convention:** use `CheckboxField` for any labelled on/off toggle in a form
> instead of hand-rolling `<label>` + `<input type="checkbox">` per page — one
> shared component keeps the checkbox look and behaviour consistent (it replaces
> the per-page `.radioRow` / `.toggle` / `.parentRow` / `.checkLabel` blocks).

## `Field`

The labelled form-field **shell** — a stacked `label` → control → `hint`, with
an optional red required `*` and an optional muted inline `labelAside` (e.g.
"(optional)"). `TextField`, `SelectField` and `TextAreaField` are thin
wrappers around it; use `Field` directly when the control isn't a plain text
control (e.g. the `ColorPicker` on the subject form). All four share one CSS
module (`Field.module.css`) so the label, hint and control look can't drift.

### Example

```tsx
<Field label="Color">
  <ColorPicker color={form.color} onColorChange={form.setColor} />
</Field>
```

---

## `TextField`

A labelled single-line `<input>` — the shared "type a value" field (name, email,
nickname, search, a number, a password). Built on `Field`. `onChange` receives the
**normalised string value** (not the event), matching `CheckboxField`.

### Example

```tsx
<TextField
  id="user-email"
  label="Email"
  type="email"
  value={form.email}
  onChange={form.setEmail}
  placeholder="e.g. reader@family.com"
/>
```

---

## `SearchField`

The shared "type to search" box with a leading 🔍 icon — the same labelled-field
look as `TextField` (input, focus ring, hint) plus the magnifier icon and its
left padding. `onChange` receives the **normalised string value** (not the
event). `label` is optional — search boxes usually rely on the placeholder + a
hint, so omit it to render just the box.

### Example

```tsx
<SearchField
  id="global-search"
  placeholder="Search posts, errands and occasions..."
  value={query}
  onChange={setQuery}
  hint="Type at least two characters to search."
/>
```

---

## `SelectField`

A labelled `<select>` — the shared "pick one" field (role, subject, a strategy).
Built on `Field`; the native bezel is reset and the app's custom chevron drawn.
`onChange` receives the selected value **as a string** (the DOM normalises option
values) — the caller coerces as needed (e.g. `Number(v)`).

### Example

```tsx
<SelectField
  id="user-role"
  label="Role"
  value={form.role}
  onChange={(v) => form.setRole(v as Role)}
  options={ROLES}
/>
```

---

## `TextAreaField`

A labelled multi-line `<textarea>` — the shared "write some text" field
(description, notes). Built on `Field`. `onChange` receives the normalised string
value (not the event), matching `CheckboxField`.

### Example

```tsx
<TextAreaField
  id="subject-description"
  label="Description"
  labelAside="(optional)"
  value={form.description}
  onChange={form.setDescription}
  placeholder="A short description"
  rows={3}
/>
```

---

## FilterSelect

The count-bearing sibling of `SelectField` — a labelled filter `<select>` for
the list pages (Author/Assignee on `ErrandList`, Subject on the posts page):
an "All (N)" leading option plus one option per entry, each showing its
per-item count. Presentational only — the page owns the selected id, the
option list, and the counts (so label-building logic like `staffLabel` stays
with the caller).

### Example

```tsx
<FilterSelect
  id="subjectFilter"
  label="Subject"
  value={selectedSubjectId ?? null}
  onChange={(v) => onSubjectFilterChange(v ?? undefined)}
  allLabel="All Subjects"
  options={subjects.map((s) => ({ value: s.id, label: s.name, count: s.postCount ?? 0 }))}
/>
```

---

## SegmentedControl

A compact "pick one of N" button group — flat buttons in a pill container with
exactly one active; the shared home for the editor's ✏️ / 👁️ switch and the
schedule's Week / Month / Year switch (`inverse` tone). Presentational +
controlled — the parent owns `value` and receives the next choice via
`onChange`.

### Example

```tsx
<SegmentedControl
  ariaLabel="Markdown view"
  value={view}
  onChange={(next) => setView(next as FieldView)}
  options={[
    { value: 'edit', label: '✏️', title: 'Markdown source view' },
    { value: 'preview', label: '👁️', title: 'Rendered preview' },
  ]}
/>
```

> **A11y:** the group is a single `role="tablist"` with `role="tab"` children
> and `aria-selected`, so the whole app uses one accessible model for a view
> switcher. Icon-only segments carry their name via `title` (wired to
> `aria-label` + the `title` tooltip); text segments are named by their label.

---

## EmptyState

The shared "nothing here yet" / "that item is gone" block — one component for
both the empty state (a list / detail view with no items yet) and the not-found
state (a detail / edit page whose target no longer exists), the empty /
not-found counterpart to `ResourceState` (loading / error). One centred look
across the whole app: an optional glyph, the message, and an optional action
slot (e.g. a `Button` CTA). `variant` picks the padding / type scale —
not-found is `variant="notFound"`.

### Example

```tsx
<EmptyState icon={'\u{1F9E9}'} message="No quizzes yet — create one using the button above." />
<EmptyState variant="notFound" message="Errand not found." action={<Button to="/errands">Go to errands</Button>} />
```

---

## MetaRow

The shared "card footer / meta line" — the hairline-topped, muted row of small
items (Author · Created · Due · Kind) shared by list cards and detail pages, so
the app's quiet metadata rows can't drift. Two tiers: the default detail look
(13px, secondary text) and `compact` (the 12px, muted list-card look); `spread`
spaces the items to the edges. Presentational only — the caller passes its own
items or a single note.

### Example

```tsx
<MetaRow compact spread>
  <span>Due: 12 May</span>
  <span>HABIT</span>
</MetaRow>

<MetaRow>Sealed — take it as many times as you like, but you can't edit it here.</MetaRow>
```

---

## ReportLink

The "open the report post" link — the indigo ⚡ Report → / View proof → control
shared by the errand surfaces (`ErrandInfoBar`, the habit "completed" row, the
sealed view). One look + one place for the app's auto-generated-report deep
link, so it can't drift. Presentational only — the caller supplies the label.

### Example

```tsx
<ReportLink postId={reportPostId}>⚡ Report →</ReportLink>
```

---

## SectionHeader

The shared section heading — the `<h2>` + optional "(N)" count badge +
optional right-hand actions, one look for a section's top row across the whole
app. The count badge renders only when `count > 0` (an empty section shows its
`EmptyState` instead, so "(0)" would be noise). Presentational only — the
caller keeps its own action nodes (links / buttons).

### Example

```tsx
<SectionHeader title="Questions" count={questions.length} />
<SectionHeader
  title={'💬 Comments'}
  count={comments.length}
  actions={canWrite ? <Link to={fullEditorUrl} className={styles.fullEditorLink}>Full editor ↗</Link> : undefined}
/>
```

---

## CardHeader

The shared list-card header row — the `<h3>` title + optional subject pill +
optional right-hand action cluster, one look for a card's top row across the
whole app. `title` may hold leading pills (the ⚑ report / 💬 comment `Badge`s
on PostCard) and/or a clickable title control; `subject` is usually a
`SubjectBadge`; `actions` is the right-aligned cluster (a `MoreMenu`, an
`IconButton`, …).

### Example

```tsx
<CardHeader
  title={quiz.title}
  subject={<SubjectBadge name={quiz.subjectName} color={subjectColor} className={styles.badge} />}
/>
<CardHeader
  title={errand.title}
  subject={<SubjectBadge name={errand.subjectName ?? '—'} color={subjectColor} />}
  actions={
    canArchive(errand) ? (
      <IconButton icon={errand.archivedAt ? '♻️' : '🗄️'} label="Archive" onClick={onArchive} />
    ) : undefined
  }
/>
```

> **Convention:** use `CardHeader` for a list card's header row instead of
> hand-rolling `.cardHeader` / `.cardTitle` per page — matching `PostCard`,
> `ErrandList`, and `QuizList`.

---

## Badge

A small labelled pill (glyph + text) for flagging a card's provenance among
otherwise identical cards — the ⚑ "report" / 💬 "comment" pills on `PostCard`
and the ⚑ "report" pill on `SearchResultCard`. `info` is the blue post-card
look; `neutral` is the quiet grey search-result look. `SubjectBadge` remains
the subject-specific, auto-coloured pill.

### Example

```tsx
<Badge icon="⚑" label="report" title="Auto-generated errand report" />
<Badge icon={'\u{1F4AC}'} label="comment" title="Comment on occasion 4" />
```

---

## `CardGrid`

The shared "list of cards" renderer — centralises the pattern repeated in PostsList,
QuizList, ErrandList, Favorites, and Search: an optional empty state, a masonry grid
(2+ columns) or plain flex (1 column), and an optional infinite-scroll sentinel.
The caller supplies the card elements + the scroll/empty state; the component owns
the column-count branching and the grid/scroll wrapper.

## `MasonryGrid`

A multi-column masonry (tetris) layout: items keep their natural height and are
distributed into equal-width columns by a greedy shortest-column pass. A
`ResizeObserver` re-measures and re-distributes whenever a card's height changes
(media aspect ratios applying, lazy markdown, a post growing after an in-page
edit), so the layout stays balanced.

## `InfiniteScrollSentinel`

An IntersectionObserver-based "sentinel" for infinite scroll: when it scrolls into
view (and is not `disabled`) it calls `onLoadMore` — pair it with `usePagedResource`
or `useVisibleWindow`, rendered right after the list. Safe when `IntersectionObserver`
is unavailable (the observer is simply skipped and the page doesn't auto-load).

## `DetailSplit`

The shared "main content + aside" grid used by all four detail pages (Post, Occasion,
Quiz, Errand): stacked at 1 column; at 2+ columns a fluid main track + a 360px side
track. The `active` flag (`columns > 1`) resets the stacked-mode divider that
`CommentSection` applies so the side panel sits flush with the content.

## `CopyLinkButton`

Copies the relative app path (e.g. `/posts/45`, `/errands/123`, or
`/schedule/occasion?occasionId=4`) to the clipboard — for pasting into a markdown
cross-reference elsewhere: `[⚑ Title](/errands/123)`. Wraps the shared
`ui/IconButton` (the one icon-button look), adding the 🔗→✓ "copied" state and the
clipboard logic.

## `ToggleIconButton`

An icon toggle button — a square ghost control with `aria-pressed` and a
two-state icon: the "⚑ show errand auto-reports" / "💬 show comment posts"
switches on the posts + search pages and the "🗄️ show archived" switch on the
errands list. Two on/off visual models — `tone="flag"` (a text glyph lit
grey→green) and `tone="dim"` (an emoji greyscaled→full) — both with the shared
36px sizing, 44px mobile touch target, hover halo and `:focus-visible` ring.

## Card base (shared shell)

**File:** `styles/card.css` (global, loaded via `index.css` after `tokens.css`)

The generic "white box with border, corners and a soft shadow" that pages
previously re-declared in their own modules (Admin, Settings, PostNew,
OccasionDetail, OccasionForm, QuizList). The canonical shell lives once in the
global `.ui-card` class; a card adds it alongside its own module class and
keeps only what's unique locally:

```tsx
<div className={`ui-card ${styles.card}`}>
```

```css
/* local .card keeps only the overrides */
.card {
  padding: 30px;
  border-radius: 8px;
}
```

Because `card.css` loads **before** every CSS module (it is imported in
`index.css` right after `tokens.css`), the local module rule always wins the
cascade when it overrides a shell property — no import-order fragility.
Cards with a bespoke shell (PostCard's tap affordance, the search card's left
accent border, the Login card's modal shadow) intentionally don't use
`.ui-card`.

---

## Conventions

- **Page top bars — back button + layout selector sit together.** On any page whose
  top bar has a back button, the shared `LayoutColumnsSelect` sits immediately to
  the right of the back button. For list / admin / edit pages use the shared
  `PageHeader` (which wraps this left cluster + the title + the right-hand
  actions) instead of hand-rolling `.header` / `.topBar` + `.leftWrap` + `.title`
  per page — matching `QuizList`, `AdminUsers`, `AdminSubjects`, `EditSubject`,
  `EditUser`, and `PostNew`. Detail pages whose title must grow/center (e.g.
  `PostDetail`, `OccasionDetail`, `SealedErrandView`) use the same shared
  `PageHeader` with `layout="detail"` (the same left cluster + a growing `<h1>`
  - the right-hand actions) instead of hand-rolling their own `.topBar`.
- **"Not found" — one shared block.** When a detail / edit page's target no
  longer exists, render the shared `EmptyState` with `variant="notFound"`
  (optionally with a `Button to=…` action) instead of a per-page
  `<p className={styles.notFound}>` / `.status` —
  matching `PostDetail`, `QuizDetail`, `QuizQuestionEdit`, `EditUser`,
  `EditSubject`, and `ErrandDetail`.
- **Section headings — one shared row.** A content section's top row (`<h2>`
  title + "(N)" count + right-hand actions) uses the shared `SectionHeader`
  instead of hand-rolling `.header` / `.sectionTitle` per section — matching
  `CommentSection` and `QuestionList`.
- **List-card headers — one shared row.** A list card's top row (`<h3>`
  title + subject pill + right-hand actions) uses the shared `CardHeader`
  instead of hand-rolling `.cardHeader` / `.cardTitle` per page — matching
  `PostCard`, `ErrandList`, and `QuizList`.
- **Lists — tuck per-item Edit/Delete behind a `MoreMenu`.** When a list renders
  one row or card per item and each item offers Edit and Delete, do not show a row
  of always-visible `IconButton`s. Group them in a single `MoreMenu` (⋯) trigger so
  exactly one control stays visible — matching `PostCard`, `QuestionList`, `QuizList`.
- **Labelled fields — one shell for the whole app.** Any `label` + `<input>` /
  `<select>` / `<textarea>` in a form uses `TextField` / `SelectField` /
  `TextAreaField` (or the `Field` shell for a non-text control like `ColorPicker`) —
  the text-field twin of `CheckboxField` — instead of hand-rolling `<label>` +
  `<input>` per page. It replaces the per-page `.field` / `.formGroup` / `.text` /
  `.select` / `.optional` blocks that had drifted.
- **No app-specific imports.** Primitives only import from `react`, CSS Modules,
  and `utils/` (pure functions). They never import from `api/`, `context/`,
  `hooks/`, or `pages/`.
- **CSS Modules.** Each primitive has a co-located `.module.css` file.
- **Accessible by default.** Dialogs use `role="dialog"` + `aria-modal`;
  errors use `role="alert"`; buttons have `aria-label` where text is icon-only.
- **Composition over configuration.** Primitives accept `ReactNode` slots
  (`children`, `actions`) rather than boolean flags that toggle built-in
  behavior. Add logic in the parent, not in the primitive.
- **Add a new primitive only when** the pattern is needed in ≥ 2 places.
  Otherwise, compose existing primitives.

---

## `ReorderButtons`

The shared ↑ / ↓ "move earlier / move later" pair for reordering a list item
(quiz editor + quiz take form). `ariaLabelPrefix` yields the two accessible
names ("… earlier" / "… later"); `canMoveUp` / `canMoveDown` disable the first
/ last item's direction. Both buttons are `type="button"` so they never submit
a surrounding form (the take form wraps its questions in one).

### Example

```tsx
<ReorderButtons
  onMoveUp={() => form.moveItem(i, -1)}
  onMoveDown={() => form.moveItem(i, 1)}
  canMoveUp={i !== 0}
  canMoveDown={i !== form.items.length - 1}
  ariaLabelPrefix={`Move option ${i + 1}`}
/>
```
