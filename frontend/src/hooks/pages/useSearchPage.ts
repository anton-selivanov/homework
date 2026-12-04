// Controller hook for the Search page: debounced query, type filtering, and
// client-side infinite scroll (10 results shown, more revealed on scroll).
// (The layout columns live in `usePageLayout`, consumed by the page.)
// No DOM or CSS here, so it stays plain and unit-testable (mirrors usePostsPage).
import { useDeferredValue, useMemo } from 'react';
import { useSearchParams } from 'react-router-dom';
import { search } from '../../api/search';
import { subjects as subjectsApi } from '../../api/subjects';
import { useSettings } from '../../context/SettingsContext';
import { useFetchResource } from '../core/useFetchResource';
import { useVisibleWindow } from '../core/useVisibleWindow';
import type { SearchHit, SearchType, Subject } from '../../types';
import { filterByType, sortByRecency, toHits } from '../../utils/search';

const MIN_QUERY_LENGTH = 2;

/** The ten searchable domains, in display order (the staff-only ones come back empty for READERs). */
const SEARCH_TYPES: SearchType[] = [
  'post',
  'errand',
  'occasion',
  'quiz',
  'question',
  'task',
  'answer',
  'proof',
  'assignment',
  'record',
];

export interface UseSearchPage {
  query: string;
  setQuery: (q: string) => void;
  activeTypes: Set<SearchType>;
  toggleType: (type: SearchType) => void;
  hits: SearchHit[];
  /** All subjects, so each card can resolve a subject's color for its badge. */
  subjects: Subject[];
  /** Whether the caller's own errand auto-reports are included (hidden by default). */
  showReports: boolean;
  setShowReports: (value: boolean) => void;
  /** Whether comment posts are included in the search results (hidden by default). */
  showComments: boolean;
  setShowComments: (value: boolean) => void;
  loading: boolean;
  error: Error | null;
  refetch: () => void;
  hasQuery: boolean;
  /** Infinite scroll: more results exist beyond the visible window. */
  hasMore: boolean;
  /** Infinite scroll: a window extension is in flight. */
  loadingMore: boolean;
  /** Infinite scroll: reveal the next page of results. */
  loadMore: () => void;
  /** Total number of matching results. */
  total: number;
}

/**
 * Drives the Search page: debounces the input, fetches only once the query is long
 * enough, then flattens, filters and orders the results.
 */
export function useSearchPage(): UseSearchPage {
  const { settings } = useSettings();
  // query, the active type filters and the reports toggle all live in the URL, so they
  // survive navigating to a result and back (the back button), a refresh, or sharing.
  const [searchParams, setSearchParams] = useSearchParams();

  const query = searchParams.get('q') ?? '';

  // Active types: all three by default; a ?types= subset overrides that.
  const activeTypes = useMemo<Set<SearchType>>(() => {
    const raw = searchParams.get('types');
    if (raw === null) {
      return new Set(SEARCH_TYPES);
    }
    const parsed = raw
      .split(',')
      .filter((t): t is SearchType => SEARCH_TYPES.includes(t as SearchType));
    return new Set(parsed.length > 0 ? parsed : SEARCH_TYPES);
  }, [searchParams]);

  // Reports toggle: an explicit ?reports= wins; otherwise fall back to the saved setting.
  const reportsParam = searchParams.get('reports');
  const showReports =
    reportsParam === null ? Boolean(settings.showErrandReports) : reportsParam === '1';

  // Comments toggle: an explicit ?comments= wins; otherwise hidden by default.
  const commentsParam = searchParams.get('comments');
  const showComments = commentsParam === '1';

  // Write a filter change back to the URL; `replace` keeps back/forward history clean.
  const updateParams = (mutate: (params: URLSearchParams) => void) => {
    const params = new URLSearchParams(searchParams);
    mutate(params);
    setSearchParams(params, { replace: true });
  };

  const setQuery = (value: string) => {
    updateParams((params) => {
      if (value) {
        params.set('q', value);
      } else {
        params.delete('q');
      }
    });
  };

  const setShowReports = (value: boolean) => {
    updateParams((params) => params.set('reports', value ? '1' : '0'));
  };

  const setShowComments = (value: boolean) => {
    updateParams((params) => {
      if (value) params.set('comments', '1');
      else params.delete('comments');
    });
  };

  const deferredQuery = useDeferredValue(query);
  const trimmed = deferredQuery.trim();
  const hasQuery = trimmed.length >= MIN_QUERY_LENGTH;

  // One full fetch of every matching result (a search result is bounded by the
  // query, and the three sections are already server-side filtered) — then the
  // client windows the combined list for infinite scroll.
  const { data, loading, error, refetch } = useFetchResource(
    () =>
      search.query(trimmed, {
        includeErrandReports: showReports,
        includeComments: showComments,
        size: 100,
      }),
    [trimmed, showReports, showComments],
    { enabled: hasQuery },
  );

  // Subject list for the result badges' colors (mirrors useErrandList / useQuizList).
  const { data: rawSubjects } = useFetchResource(() => subjectsApi.getSubjects(), []);
  const subjects = rawSubjects ?? [];

  const allHits = useMemo(() => {
    if (data == null) {
      return [];
    }
    return sortByRecency(filterByType(toHits(data), activeTypes));
  }, [data, activeTypes]);

  // Client-side infinite scroll over the combined, ordered result list.
  const { visibleItems, hasMore, loadingMore, showMore, total } = useVisibleWindow(
    allHits,
    settings.pageSize ?? 10,
  );

  const toggleType = (type: SearchType) => {
    const next = new Set(activeTypes);
    if (next.has(type)) {
      next.delete(type);
    } else {
      next.add(type);
    }
    updateParams((params) => {
      if (next.size === SEARCH_TYPES.length) {
        params.delete('types');
      } else {
        params.set('types', SEARCH_TYPES.filter((t) => next.has(t)).join(','));
      }
    });
  };

  return {
    query,
    setQuery,
    activeTypes,
    toggleType,
    hits: visibleItems,
    subjects,
    showReports,
    setShowReports,
    showComments,
    setShowComments,
    loading,
    error,
    refetch,
    hasQuery,
    hasMore,
    loadingMore,
    loadMore: showMore,
    total,
  };
}
