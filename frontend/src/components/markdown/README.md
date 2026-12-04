# Markdown Rendering (`components/markdown/`)

The **read-only** rendering pipeline for markdown content that embeds media.
It turns a markdown string (a post body, an errand description, an occasion
description, a report) into React: text fragments render through
`react-markdown`, and `![alt](url)` references render as an image, video,
YouTube embed, inline audio, inline PDF, or file link.

**Render-only.** These components never mutate the markdown string — authoring
(insert / delete / alt-text / rewrite references) lives in `utils/media/`

- `utils/media/` + `utils/media/`, driven by `post-editor/` and
  `services/persistContent`. See the ADR in `ARCHITECTURE.md` and `post-editor/README.md`.

## Files

| File                        | Role                                                                                                                                                                                                                                                                                                         |
| --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `MarkdownMediaRenderer.tsx` | The renderer. Splits the string into text / media segments, renders each. The low-level entry (no chrome). With `lightbox` on, inline images open the `MediaLightbox` and inline PDFs gain a ⤢ expand button that opens it.                                                                                  |
| `MarkdownPreview.tsx`       | High-level wrapper for the editor: adds a "Preview" header and passes pending (`blob:`) media into the renderer.                                                                                                                                                                                             |
| `MarkdownToggleField.tsx`   | A labelled markdown field with a unified edit/preview toggle (one card, two views sharing the same box — source textarea ↔ rendered preview via this pipeline). The one authoring surface here: shared by the occasion editor + the errand form, which edit a plain markdown description (no media manager). |
| `MediaPreview.tsx`          | The single "media → element" mapper: image / video / audio / YouTube / PDF / file. Shared by the read path and the editor grid; `onImageClick` turns an image into a "click to enlarge" hook and `onPdfClick` adds a ⤢ expand button to an inline PDF.                                                       |
| `MediaLightbox.tsx`         | Full-screen media presentation. Arrows / ← → step through the body's viewable media — images (as `<img>`) and PDFs (as an `<iframe>`) — in content order (wrapping); Esc / ✕ / backdrop return to the post. Controls fade out while the mouse is idle.                                                       |
| `YouTubeRenderer.tsx`       | The 16:9 YouTube embed (cover + player). Used by `MediaPreview` for `kind === 'youtube'`.                                                                                                                                                                                                                    |
| `PlantUmlRenderer.tsx`      | A PlantUML diagram: a fenced ```plantuml block's source is encoded and served as an `<img>` from a PlantUML server (see `utils/plantuml`); falls back to the readable source if the image can't load.                                                                                                        |
| `MermaidRenderer.tsx`       | A Mermaid diagram: a fenced ```mermaid block's source is rendered **client-side** by the `mermaid` library (lazy-loaded) into inline SVG (see `utils/mermaid`); falls back to the readable source if it can't render.                                                                                        |
| `SmartLink.tsx`             | The markdown `<a>` renderer: internal SPA links stay in-app; external links open in a new tab.                                                                                                                                                                                                               |
| `*.module.css`              | Per-file styling (CSS Modules — no global classes).                                                                                                                                                                                                                                                          |

## Render pipeline

`MarkdownMediaRenderer` runs the string through this fixed sequence:

1. **Strip machine markers** — `utils/stripHtmlComments` removes `<!-- … -->`
   (e.g. `<!-- errand-report:17 -->`) that `react-markdown` would otherwise
   print as visible text.
2. **Inline standalone `blob:` URLs** (editor only) — when pending media is
   passed in, `utils/media/.inlineBlobMedia` rewrites bare `blob:`
   URLs into `![alt](url)` so the tokenizer sees them uniformly.
3. **Segment** — `utils/media/.parseMediaSegments` yields an ordered
   list of `text` and `media` segments. Both it and the write-path alt-mutator
   build on the **single** `![alt](url` grammar in `utils/media/.parseMediaRefs`.
4. **Render each segment** —
   - `text` → `react-markdown` (+ `remark-gfm`), with `SmartLink` for links and
     a GFM task-list tweak (checkbox items drop the bullet).
   - `media` → `MediaPreview`, after resolving its `kind` (see below).
   - **```plantuml block** → `PlantUmlRenderer`: a fenced code block whose language is
     `plantuml` is intercepted by the renderer's `pre` override (which unwraps the
     `<pre>`), its source is encoded and shown as a diagram `<img>` (see `utils/plantuml`).

```
 markdown string
   │  stripHtmlComments → inlineBlobMedia (pending) → parseMediaSegments
   │
   ├─ text fragments ────────────► ReactMarkdown  ──► SmartLink / GFM task lists
   │
   └─ ![alt](url) refs ─────────► MediaPreview (kind = youtube|video|audio|image|pdf|file)
                                    ├─ youtube ──► YouTubeRenderer  (16:9 iframe)
                                    ├─ video   ──► <video>
                                    ├─ audio   ──► <audio>
                                    ├─ image   ──► <img>
                                    ├─ pdf     ──► <iframe>            (read path only)
                                    └─ file    ──► <a download> + shared FileGlyph
```

## Kind resolution

`MarkdownMediaRenderer.resolveMediaKind` decides each segment's `kind` before
handing it to `MediaPreview` (and filters the lightbox image collection), so
both classify identically:

- **`blob:` (pending) URLs** — the MIME type comes from the pending-media list
  (`getKindFromMime`); a pending PDF is flagged via `application/pdf`.
- **Server URLs** — the extension decides (`utils/media/.getMediaKind`); a
  PDF is flagged via `utils/media/.isPdfUrl`.

`MediaPreview` then maps `(variant, kind)` → element. `variant="inline"` is the
read path (PDFs open inline, files are download links, videos are muted/looping
previews); `variant="tile"` is the editor's management grid (square tiles,
draggable, PDF shown as a tile). See `post-editor/MediaPanel.tsx`.

## Media lightbox (full-screen presentation)

Pass `lightbox` to `MarkdownMediaRenderer` to make the body's viewable media —
inline images **and** inline PDFs — openable full-screen (used by the post
detail page and `PostCard`):

- Clicking an image (or Enter/Space on it), or an inline PDF's **⤢ expand**
  button, opens `MediaLightbox` presenting that item full-screen over a dark
  stage — an image as an `<img>`, a PDF as an `<iframe>` using the browser's
  native viewer (zoom / scroll / select / download).
- **‹ / › buttons** and **← / → keys** step through the body's viewable media
  (images + PDFs) in content order (wrapping at the ends); **Esc / ✕ / backdrop
  click** return to the post.
- The controls fade out while the mouse is idle and reappear on mouse move.
- Body scroll is locked while open; focus moves to the close button.
- The overlay is **portaled to `<body>`** (`createPortal`): any ancestor with a
  `transform` (e.g. `PostCard`'s `.clickable:active` tap affordance) would
  otherwise become its containing block and break the fixed layout / button
  hit-areas when opened from inside a card.

The renderer owns the index state and the ordered item list (computed from the
same segments via `resolveMediaKind`); `MediaLightbox` is presentational.

## Invariants

- **Render-only.** If a component here writes to the markdown string, it is in
  the wrong place — move it to `utils/media/` (write) / `mediaSegments` (parse).
- **One `![alt](url` grammar** — it lives in `utils/media/.ts`. Don't add a
  second regex for the image-reference shape.
- **One media→element mapper** — per-kind markup lives in `MediaPreview`. Don't
  re-implement `<img>` / `<video>` / YouTube / PDF / file blocks per surface;
  pass your own CSS `classes` instead (that's what keeps the read path and the
  editor grid from drifting).
- **Links go through `SmartLink`.** Internal cross-references (`/posts/1`,
  `/errands/1`, `/schedule/occasion?occasionId=1`) stay in-app; external links
  open in a new tab.
- **PDFs render inline in the read path only.** The editor grid shows a PDF as a
  tile — that is intentional, not a bug.

## Pointers

- Write path (insert / upload / rewrite refs / persist): `post-editor/README.md` → "Save flow", `services/persistContent.ts`.
- The media-string grammar + pure helpers: `utils/README.md` (`mediaRef`, `mediaSegments`, `mediaContent`, `mediaUrl`).
- Why editor content is a context, not a prop: `ARCHITECTURE.md` → "ADR — why editor content lives in `MediaContentContext`".
