/**
 * Mermaid diagram rendering.
 *
 * A fenced ```` ```mermaid ```` code block in post content is rendered **client-side** by
 * the `mermaid` library (imported lazily, so its bundle is only fetched when a diagram is
 * actually shown): the source is fed to `mermaid.render`, which returns the SVG markup the
 * component injects. This is self-contained — no external diagram server — which suits a
 * self-hosted deployment (in contrast with the PlantUML path, which points an `<img>` at a
 * PlantUML server).
 */

/** True when a markdown `<code>` block's class marks it as a Mermaid diagram. */
export function isMermaidClass(className: string | undefined): boolean {
  return !!className && className.includes('language-mermaid');
}
