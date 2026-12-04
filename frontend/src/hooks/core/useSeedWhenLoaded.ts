import { useRef } from 'react';

/**
 * Seed form state exactly once, the first time `source` becomes available.
 *
 * `useState(initial)` cannot seed from an async load — the value isn't there on
 * first mount — so this helper captures the "seed exactly once when the source
 * first appears" idiom. Used by the edit/detail page controllers
 * (`useQuizDetail`, `useQuizQuestionEdit`) to load their form fields from
 * the fetched entity.
 *
 * The seed runs during render (the React "reset local state when a value
 * changes" idiom): the first render where `source` is non-null invokes
 * `seed(source)` exactly once, and later renders are a no-op. The `seed`
 * callback is plain — its identity is irrelevant once seeding has happened, so
 * no memoization is needed.
 *
 * @param source - the async-loaded entity to seed from (null/undefined until loaded).
 * @param seed   - writes the entity's fields into the form's state setters.
 */
export function useSeedWhenLoaded<T>(source: T | null | undefined, seed: (value: T) => void): void {
  const seededRef = useRef(false);
  if (source != null && !seededRef.current) {
    seededRef.current = true;
    seed(source);
  }
}
