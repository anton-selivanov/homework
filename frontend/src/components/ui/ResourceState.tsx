/**
 * Shared loading / error presentation for one-shot data loads (the
 * `useFetchResource` `{ data, loading, error }` idiom).
 *
 * Centralizes the "Loading…" and "Error: … (+ Retry)" markup that was
 * previously hand-rolled in Home, Schedule, and EditOccasion. Renders
 * nothing when the load has succeeded and there is no error, so it composes
 * cleanly inside a page's normal layout.
 */
import styles from './ResourceState.module.css';
import { getErrorMessage } from '../../utils/errors';
import Button from './Button';

interface ResourceStateProps {
  loading: boolean;
  /** Present only when the load failed (ignored during `loading`). */
  error?: Error | null;
  /** When present, renders a Retry button in the error state. */
  onRetry?: () => void;
  /** Fallback message when `error` carries no usable text. */
  errorFallback?: string;
  /** Text shown while loading. Defaults to "Loading…". */
  loadingText?: string;
  /** Optional extra class applied to the wrapper element. */
  className?: string;
  /** Label for the Retry button. Defaults to "Retry". */
  retryLabel?: string;
}

export default function ResourceState({
  loading,
  error,
  onRetry,
  errorFallback,
  loadingText = 'Loading…',
  className,
  retryLabel = 'Retry',
}: ResourceStateProps) {
  if (loading) {
    return (
      <div className={`${styles.state} ${className ?? ''}`}>
        <p>{loadingText}</p>
      </div>
    );
  }

  if (error) {
    return (
      <div className={`${styles.state} ${styles.error} ${className ?? ''}`}>
        <p>{getErrorMessage(error, errorFallback)}</p>
        {onRetry && (
          <Button variant="ghost" size="sm" onClick={onRetry}>
            {retryLabel}
          </Button>
        )}
      </div>
    );
  }

  return null;
}
