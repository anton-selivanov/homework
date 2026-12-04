import { encode } from 'plantuml-encoder';

/**
 * PlantUML diagram rendering.
 *
 * A fenced ```` ```plantuml ```` code block in post content is turned into a diagram
 * image by pointing an `<img>` at a PlantUML server: the source is encoded with the
 * canonical PlantUML text encoding (raw deflate + its base64, via `plantuml-encoder`)
 * and the server renders it to SVG/PNG.
 *
 * The server base is overridable for self-hosting — a `plantuml-server` container
 * serves the same `/svg/<encoded>` path. Set `VITE_PLANTUML_BASE` to e.g.
 * `https://your.host/plantuml` to render locally instead of the public service.
 */
const DEFAULT_PLANTUML_BASE = 'https://www.plantuml.com/plantuml';

/** The PlantUML server base URL (no trailing slash). */
export const PLANTUML_BASE: string = (
  (import.meta.env.VITE_PLANTUML_BASE as string | undefined) || DEFAULT_PLANTUML_BASE
).replace(/\/+$/, '');

/**
 * Build the image URL that renders the given PlantUML source as a diagram.
 * @param source the PlantUML source (`@startuml … @enduml`).
 * @param format `'svg'` (default, crisp + scalable) or `'png'`.
 * @param base the PlantUML server base (defaults to {@link PLANTUML_BASE}; a test can
 * pass a fixed base to make the URL deterministic).
 * @returns the diagram URL, or `''` when the source is blank.
 */
export function plantumlImageUrl(
  source: string,
  format: 'svg' | 'png' = 'svg',
  base: string = PLANTUML_BASE,
): string {
  const trimmed = source.trim();
  if (!trimmed) return '';
  return `${base}/${format}/${encode(trimmed)}`;
}

/** True when a markdown `<code>` block's class marks it as a PlantUML diagram. */
export function isPlantUmlClass(className: string | undefined): boolean {
  return !!className && className.includes('language-plantuml');
}
