import { useMemo, useState, useEffect } from 'react';
import { useSearchParams } from 'react-router-dom';
import { posts as postsApi } from '../../api/posts';
import { products as productsApi } from '../../api/products';
import type { Post, Subject } from '../../types';
import { useUser } from '../../context/UserContext';
import { useSettings } from '../../context/SettingsContext';
import { canEdit } from '../../domain/permissions';
import { useFetchResource } from '../core/useFetchResource';
import { usePagedResource } from '../core/usePagedResource';
import { useConfirmDelete } from '../core/useConfirmDelete';
import { useIsMobile } from '../core/useMediaQuery';
import { toPosts, toSubjects } from '../../utils/mapping/productMapping';

export interface UsePostsPageReturn {
  // Subject filter
  selectedSubjectId: string | undefined;
  setSelectedSubjectId: (id: string | undefined) => void;
  /** Whether the feed shows the viewer's errand auto-reports (toggled in the panel). */
  showErrandReports: boolean;
  setShowErrandReports: (value: boolean) => void;
  /** Whether the feed shows comment posts (toggled in the panel). */
  showComments: boolean;
  setShowComments: (value: boolean) => void;
  // Delete flow
  deleteTarget: Post | null;
  setDeleteTarget: (post: Post | null) => void;
  deleteError: string;
  dismissError: () => void;
  handleConfirmDelete: () => Promise<void>;
  // Data
  subjects: Subject[];
  /** Posts loaded so far (accumulated across the paged fetches), newest first. */
  posts: Post[];
  loading: boolean;
  error: Error | null;
  refetch: () => void;
  /** Infinite scroll: the server has more posts than the loaded pages. */
  hasMore: boolean;
  /** Infinite scroll: a page after the first is being appended. */
  loadingMore: boolean;
  /** Infinite scroll: append the next page (no-op unless `hasMore`). */
  loadMore: () => void;
  // Context
  canEdit: boolean;
  isMobile: boolean;
}

/**
 * State + data orchestration for the posts page.
 *
 * Owns the subject filter and the delete flow (the layout columns live in
 * `usePageLayout`),
 * plus the two one-shot fetches (subjects, posts). Kept separate from the
 * presentational `PostsList` page so that page stays JSX-only (mirrors the
 * `useSchedulePage` → `Schedule` split).
 */
export function usePostsPage(): UsePostsPageReturn {
  const { role } = useUser();
  const { settings } = useSettings();
  const canEditRole = canEdit(role);
  const isMobile = useIsMobile();
  const [searchParams, setSearchParams] = useSearchParams();

  // Read initial filter values from URL search params (preserved by browser
  // history when navigating back from a post detail page).
  const [selectedSubjectId, setSelectedSubjectId] = useState<string | undefined>(() => {
    const v = searchParams.get('subject');
    return v || undefined;
  });
  const [showErrandReports, setShowErrandReports] = useState<boolean>(() => {
    return searchParams.get('errandReports') === '1';
  });
  const [showComments, setShowComments] = useState<boolean>(() => {
    return searchParams.get('comments') === '1';
  });
  const [deleteTarget, setDeleteTarget] = useState<Post | null>(null);

  // Seed report visibility (and the default subject) from settings only on
  // first mount (if URL params are absent, settings provide the default).
  const [settingsApplied, setSettingsApplied] = useState(false);
  useEffect(() => {
    if (settingsApplied) return;
    if (
      !searchParams.get('subject') &&
      !searchParams.get('errandReports') &&
      !searchParams.get('comments')
    ) {
      setSelectedSubjectId(settings.defaultSubjectId ?? undefined);
      setShowErrandReports(Boolean(settings.showErrandReports));
    }
    setSettingsApplied(true);
  }, [settings, settingsApplied, searchParams]);

  // Sync filter state to URL search params so browser history preserves it.
  const handleSubjectFilterChange = (id: string | undefined) => {
    setSelectedSubjectId(id);
    const next = new URLSearchParams(searchParams);
    if (id != null) next.set('subject', String(id));
    else next.delete('subject');
    setSearchParams(next, { replace: true });
  };

  const handleShowErrandReportsChange = (value: boolean) => {
    setShowErrandReports(value);
    const next = new URLSearchParams(searchParams);
    if (value) next.set('errandReports', '1');
    else next.delete('errandReports');
    setSearchParams(next, { replace: true });
  };

  const handleShowCommentsChange = (value: boolean) => {
    setShowComments(value);
    const next = new URLSearchParams(searchParams);
    if (value) next.set('comments', '1');
    else next.delete('comments');
    setSearchParams(next, { replace: true });
  };

  // Subjects (the `kind=subject` product rows) are loaded once and never mutated from
  // this page; the feed adapter resolves the badges against them.
  const { data: rawSubjectPage } = useFetchResource(
    () => productsApi.getProducts('subject', undefined, 0, 100),
    [],
  );
  const subjects = useMemo(() => toSubjects(rawSubjectPage?.items ?? []), [rawSubjectPage]);

  // Posts: the feed's reads (refactor plan step 5.3, home-feed slice) travel the
  // 5-table product API — the posts are the `kind=post` rows, server-filtered by the
  // feed's subject id. The feed asks for the plain-post scope (`plain=true`) so errand
  // base rows (indistinguishable `["post"]` products) never surface as posts — the
  // legacy post-list parity (their detail 404s on the plain-post contract). The
  // report/comment toggles filter client-side (the same body markers the legacy
  // server derived those flags from). Server-paged (infinite scroll); `loadMore`
  // appends the next page.
  const {
    items: rawPostRows,
    loading,
    error,
    refetch,
    hasMore,
    loadingMore,
    loadMore,
  } = usePagedResource(
    (page, size) => productsApi.getProducts('post', selectedSubjectId, page, size, true),
    [selectedSubjectId],
    { pageSize: settings.pageSize ?? 10 },
  );
  const posts = useMemo(
    () =>
      toPosts(rawPostRows, rawSubjectPage?.items ?? [], {
        includeErrandReports: showErrandReports,
        includeComments: showComments,
      }),
    [rawPostRows, rawSubjectPage, showErrandReports, showComments],
  );

  // Delete flow: the shared confirm → delete → success/failure idiom (the
  // dialog is driven by `deleteTarget`).
  const {
    confirmDelete: handleConfirmDelete,
    deleteError,
    dismissError,
  } = useConfirmDelete({
    canDelete: deleteTarget != null,
    defaultErrorMessage: 'Failed to delete post',
    onDelete: async () => {
      if (deleteTarget) {
        await postsApi.deletePost(deleteTarget.id);
        refetch();
      }
    },
    onSuccess: () => setDeleteTarget(null),
  });

  return {
    selectedSubjectId,
    setSelectedSubjectId: handleSubjectFilterChange,
    showErrandReports,
    setShowErrandReports: handleShowErrandReportsChange,
    showComments,
    setShowComments: handleShowCommentsChange,
    deleteTarget,
    setDeleteTarget,
    deleteError,
    dismissError,
    handleConfirmDelete,
    subjects,
    posts,
    loading,
    error,
    refetch,
    hasMore,
    loadingMore,
    loadMore,
    canEdit: canEditRole,
    isMobile,
  };
}
