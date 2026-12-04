import { useState } from 'react';
import styles from './PlantUmlRenderer.module.css';
import { plantumlImageUrl } from '../../utils/plantuml';

interface PlantUmlRendererProps {
  /** The PlantUML source (`@startuml … @enduml`). */
  source: string;
}

/**
 * Renders a PlantUML diagram: the source is encoded and served as an `<img>` from a
 * PlantUML server (see `utils/plantuml`). If the image fails to load (offline, or the
 * server is unreachable) it degrades gracefully to the readable source, so the diagram's
 * intent is never lost.
 */
export default function PlantUmlRenderer({ source }: PlantUmlRendererProps) {
  const [failed, setFailed] = useState(false);
  const trimmed = source.trim();

  if (!trimmed) return null;

  if (failed) {
    return (
      <div className={styles.fallback}>
        <div className={styles.fallbackLabel}>Diagram could not be loaded — its source is:</div>
        <pre className={styles.source}>
          <code>{source}</code>
        </pre>
      </div>
    );
  }

  return (
    <div className={styles.diagram}>
      <img
        src={plantumlImageUrl(trimmed)}
        alt="PlantUML diagram"
        className={styles.image}
        loading="lazy"
        decoding="async"
        onError={() => setFailed(true)}
      />
    </div>
  );
}
