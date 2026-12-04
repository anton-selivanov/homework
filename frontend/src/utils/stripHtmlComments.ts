/**
 * Strips all HTML comments (`<!-- ... -->`) from markdown content.
 * These are invisible machine markers (e.g. `<!-- errand-report:17 -->`)
 * that `react-markdown` would otherwise render as visible text.
 */
export function stripHtmlComments(content: string): string {
  return content.replace(/<!--[\s\S]*?-->/g, '');
}
