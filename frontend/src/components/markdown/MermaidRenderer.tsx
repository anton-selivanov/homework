import { useEffect, useState } from 'react';
import styles from './MermaidRenderer.module.css';

interface MermaidRendererProps {
  /** The Mermaid source (e.g. `flowchart\n  A --> B`). */
  source: string;
}

// A fresh, unique id per render call: `mermaid.render` appends a temp node with this id to
// <body> and removes it on completion, so two diagrams must never share an id (a collision
// makes render throw).
let renderCounter = 0;
const nextId = () =>
  `mermaid-${(renderCounter++).toString(36)}-${Math.random().toString(36).slice(2, 8)}`;

/**
 * Renders a Mermaid diagram client-side (the `mermaid` library, loaded on demand — see
 * `utils/mermaid`). While the SVG is being produced it shows a brief placeholder; if the
 * source does not parse (or the library is unavailable) it degrades gracefully to the
 * readable source, so the diagram's intent is never lost.
 */
export default function MermaidRenderer({ source }: MermaidRendererProps) {
  const trimmed = source.trim();
  const [svg, setSvg] = useState<string | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    if (!trimmed) return;
    let cancelled = false;
    setSvg(null);
    setFailed(false);
    const id = nextId();
    import('mermaid')
      .then((mod) => {
        const mermaid = mod.default;
        mermaid.initialize({ startOnLoad: false, securityLevel: 'strict' });
        return mermaid.render(id, trimmed);
      })
      .then(({ svg: rendered }) => {
        if (!cancelled) setSvg(rendered);
      })
      .catch(() => {
        if (!cancelled) setFailed(true);
      })
      .finally(() => {
        // Safety net: remove the temporary <body> node mermaid appends while rendering, in
        // case a failed render left it behind (ids are unique, so this never touches
        // another diagram).
        document.getElementById(id)?.remove();
      });
    return () => {
      cancelled = true;
    };
  }, [trimmed]);

  if (!trimmed) return null;

  if (failed) {
    return (
      <div className={styles.fallback}>
        <div className={styles.fallbackLabel}>Diagram could not be rendered — its source is:</div>
        <pre className={styles.source}>
          <code>{source}</code>
        </pre>
      </div>
    );
  }

  if (!svg) {
    return <div className={styles.loading}>Rendering diagram…</div>;
  }

  return <div className={styles.diagram} dangerouslySetInnerHTML={{ __html: svg }} />;
}
