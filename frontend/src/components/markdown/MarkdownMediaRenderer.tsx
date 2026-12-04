import React, { Fragment, useState } from 'react';
import ReactMarkdown, { type Components } from 'react-markdown';
import remarkGfm from 'remark-gfm';
import styles from './MarkdownMediaRenderer.module.css';
import SmartLink from './SmartLink';
import {
  parseMediaSegments,
  inlineBlobMedia,
  hasMediaSegment,
  type MediaSegment,
  type ParsedMedia,
} from '../../utils/media/mediaSegments';
import { normalizeUrl, getMediaKind, getKindFromMime, isPdfUrl } from '../../utils/media/mediaUrl';
import type { PendingMedia } from '../../types';
import MediaPreview, { type MediaKind } from './MediaPreview';
import MediaLightbox, { type LightboxItem } from './MediaLightbox';
import { stripHtmlComments } from '../../utils/stripHtmlComments';
import PlantUmlRenderer from './PlantUmlRenderer';
import { isPlantUmlClass } from '../../utils/plantuml';
import MermaidRenderer from './MermaidRenderer';
import { isMermaidClass } from '../../utils/mermaid';

export interface MarkdownMediaRendererProps {
  content: string;
  /**
   * Pending (not-yet-uploaded) media, used to rewrite standalone `blob:` URLs
   * in the content into `![alt](url)` markdown before parsing.
   */
  media?: PendingMedia[];
  textFragmentClassName?: string;
  /**
   * Opt in to the full-screen media presentation: inline images become
   * clickable ("enlarge") and inline PDFs gain a ⤢ expand button; either opens
   * the {@link MediaLightbox} over the dark stage, and the arrows / ← → keys
   * step through this body's viewable media (images + PDFs) in order; Escape
   * returns here. Off by default so other surfaces (editor preview, …) keep
   * the plain `<img>` / inline `<iframe>`.
   */
  lightbox?: boolean;
}

/**
 * Renders markdown content with embedded media displayed inline.
 *
 * Parsing / tokenization is delegated to the pure helpers in
 * `utils/media/.ts` (unit-testable); this component only handles
 * React rendering. Text fragments render via `ReactMarkdown`, and
 * `![alt](url)` references render as `<img>`, `<video>`, or YouTube embeds.
 */
export default function MarkdownMediaRenderer({
  content,
  media = [],
  textFragmentClassName,
  lightbox = false,
}: MarkdownMediaRendererProps): React.ReactNode {
  // Which image of this body the lightbox is presenting (null = closed).
  const [lightboxIndex, setLightboxIndex] = useState<number | null>(null);
  // Internal cross-reference links ([text](/errands/1) / [text](/posts/1) /
  // [text](/schedule/occasion?occasionId=1)) render as styled SPA links;
  // external links open in a new tab.
  const markdownComponents: Components = {
    a: SmartLink,
    input: (props) => <input type="checkbox" disabled checked={props.checked} />,
    li: ({ children, node: _node, ...rest }) => {
      // GFM task list: remove the bullet when the item contains a checkbox
      const hasCheckbox = React.Children.toArray(children).some(
        (child) =>
          React.isValidElement(child) &&
          (child.props as Record<string, unknown>)?.type === 'checkbox',
      );
      return (
        <li {...rest} style={hasCheckbox ? { listStyle: 'none' } : undefined}>
          {children}
        </li>
      );
    },
    // A fenced ```plantuml or ```mermaid block renders as <pre><code class="language-*">…</code></pre>;
    // unwrap the <pre> and render the diagram in its place (a diagram inside a <pre> would be
    // invalid markup, so the wrapper itself is replaced). Other code blocks keep their <pre>.
    pre: ({ children }) => {
      const block = Array.isArray(children) ? children[0] : children;
      const className = React.isValidElement(block)
        ? (block.props as { className?: string }).className
        : undefined;
      if (isPlantUmlClass(className) || isMermaidClass(className)) {
        const raw = React.isValidElement(block)
          ? (block.props as { children?: React.ReactNode }).children
          : '';
        const source = String(raw ?? '').replace(/\n$/, '');
        return isMermaidClass(className) ? (
          <MermaidRenderer source={source} />
        ) : (
          <PlantUmlRenderer source={source} />
        );
      }
      return <pre>{children}</pre>;
    },
  };

  if (!content) return null;

  // Strip HTML comments (e.g. `<!-- errand-report:17 -->`) that react-markdown
  // would otherwise render as visible text.
  content = stripHtmlComments(content);

  // Preprocess: replace standalone blob URLs with `![alt](url)` so the
  // tokenizer below picks them up uniformly.
  const parsedMedia: ParsedMedia[] = media.map((m) => ({
    alt: m.altText,
    url: m.preview,
  }));
  const processedContent = parsedMedia.length > 0 ? inlineBlobMedia(content, parsedMedia) : content;

  const segments = parseMediaSegments(processedContent);

  // The lightbox collection: this body's viewable media (images + PDFs), in
  // content order. The MediaLightbox presents each one full-screen.
  const lightboxItems: LightboxItem[] = lightbox
    ? segments
        .filter((seg): seg is Extract<MediaSegment, { kind: 'media' }> => seg.kind === 'media')
        .flatMap((seg) => {
          const kind = resolveMediaKind(seg, media);
          return kind === 'image' || kind === 'pdf'
            ? [{ src: normalizeUrl(seg.url), alt: seg.alt, kind }]
            : [];
        })
    : [];

  // No media found — render plain markdown (matches prior behavior).
  if (!hasMediaSegment(segments)) {
    return (
      <ReactMarkdown remarkPlugins={[remarkGfm]} components={markdownComponents}>
        {content}
      </ReactMarkdown>
    );
  }

  const elements: React.ReactNode[] = [];
  let viewableIndex = 0;

  for (const seg of segments) {
    if (seg.kind === 'text') {
      if (seg.text?.trim()) {
        // Text ALWAYS renders through ReactMarkdown so inline markdown is
        // parsed: links (`[watch](https://youtu.be/…)`, `[docs](https://…)`),
        // **bold**, `code`, etc. `textFragmentClassName` (used by PostCard) only
        // wraps the fragment to carry the card's text styling — it must never
        // *replace* the markdown parsing, or links would print as raw text.
        const fragment = (
          <ReactMarkdown remarkPlugins={[remarkGfm]} components={markdownComponents}>
            {seg.text}
          </ReactMarkdown>
        );
        elements.push(
          <Fragment key={`text-${elements.length}`}>
            {textFragmentClassName ? (
              <div className={textFragmentClassName}>{fragment}</div>
            ) : (
              fragment
            )}
          </Fragment>,
        );
      }
      continue;
    }

    const kind = resolveMediaKind(seg, media);
    // Lightbox mode: each viewable item (image or PDF), in content order, gets
    // a stable position in the collection plus its "open full-screen" hook —
    // the image's click, or the PDF's ⤢ expand button.
    let onImageClick: (() => void) | undefined;
    let onPdfClick: (() => void) | undefined;
    if (lightbox && (kind === 'image' || kind === 'pdf')) {
      const position = viewableIndex++;
      const open = () => setLightboxIndex(position);
      if (kind === 'image') onImageClick = open;
      else onPdfClick = open;
    }

    elements.push(renderMediaElement(seg, elements.length, kind, { onImageClick, onPdfClick }));
  }

  return (
    <>
      {elements}
      {lightboxIndex !== null && lightboxItems.length > 0 && (
        <MediaLightbox
          items={lightboxItems}
          index={lightboxIndex}
          onNavigate={setLightboxIndex}
          onClose={() => setLightboxIndex(null)}
        />
      )}
    </>
  );
}

/** Resolve a media segment's rendering kind, including the PDF sub-case.
 *  Shared by the render loop (which passes the result on) and the lightbox
 *  image collection, so both classify identically:
 *  - `blob:` (pending) URLs — the MIME type from the pending-media list
 *    (`getKindFromMime`); a pending PDF is flagged via `application/pdf`.
 *  - Server URLs — the extension decides (`getMediaKind`; `isPdfUrl`). */
function resolveMediaKind(
  seg: Extract<MediaSegment, { kind: 'media' }>,
  pending?: PendingMedia[],
): MediaKind {
  const displayUrl = normalizeUrl(seg.url);
  let kind: MediaKind;
  if (displayUrl.startsWith('blob:')) {
    const match = pending?.find((m) => m.preview === seg.url);
    kind = match ? getKindFromMime(match.file.type) : 'image';
  } else {
    kind = getMediaKind(displayUrl);
  }

  // A PDF renders inline (browser viewer) rather than as a download link.
  const isPdf = displayUrl.startsWith('blob:')
    ? pending?.find((m) => m.preview === seg.url)?.file.type === 'application/pdf'
    : isPdfUrl(displayUrl);
  if (isPdf && kind === 'file') kind = 'pdf';
  return kind;
}

/** Render one media segment. Structure + the file glyph live in {@link MediaPreview};
 *  this only hands over this surface's CSS and the optional lightbox hook. */
function renderMediaElement(
  seg: Extract<MediaSegment, { kind: 'media' }>,
  idx: number,
  kind: MediaKind,
  hooks: { onImageClick?: () => void; onPdfClick?: () => void },
): React.ReactNode {
  const displayUrl = normalizeUrl(seg.url);

  return (
    <MediaPreview
      key={`${seg.kind}-${idx}`}
      src={displayUrl}
      kind={kind}
      alt={seg.alt}
      variant="inline"
      onImageClick={hooks.onImageClick}
      onPdfClick={hooks.onPdfClick}
      classes={{
        image: styles.embeddedImage,
        imageClickable: styles.embeddedImageClickable,
        video: styles.embeddedImage,
        audio: styles.embeddedAudio,
        pdf: styles.embeddedPdf,
        pdfWrap: styles.embeddedPdfWrap,
        pdfExpand: styles.pdfExpand,
        file: styles.fileLink,
        fileIcon: styles.fileIcon,
        fileName: styles.fileName,
      }}
    />
  );
}
