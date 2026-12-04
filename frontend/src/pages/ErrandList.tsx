/**
 * /errands — list staff errands (EDITOR+) and create a new one inline.
 *
 * Thin presentational page: loading, the filters (author / assignee with
 * per-person counters), the due-date sort, and the create toggle all live in
 * `useErrandList`. The create form is delegated to the presentational
 * `ErrandCreator` component, each card to `errands/ErrandCard`, and the
 * filter/action toolbar to `errands/ErrandListToolbar`.
 */
import { Link } from 'react-router-dom';
import styles from './ErrandList.module.css';
import EmptyState from '../components/ui/EmptyState';
import { useErrandList } from '../hooks/errands/useErrandList';
import { usePageLayout } from '../hooks/core/usePageLayout';
import ResourceState from '../components/ui/ResourceState';
import InlineBanner from '../components/ui/InlineBanner';
import CardGrid from '../components/ui/CardGrid';
import PageHeader from '../components/ui/PageHeader';
import ErrandCreator from '../components/errands/ErrandCreator';
import ErrandCard from '../components/errands/ErrandCard';
import ErrandListToolbar from '../components/errands/ErrandListToolbar';
import CreateButton from '../components/ui/CreateButton';
import { useSettings } from '../context/SettingsContext';

export default function ErrandList() {
  const {
    errands,
    loading,
    loadError,
    refetch,
    showCreator,
    setShowCreator,
    staff,
    ownerFilter,
    setOwnerFilter,
    assigneeFilter,
    setAssigneeFilter,
    resetFilters,
    filtersAtDefault,
    ownerCounts,
    assigneeCounts,
    subjects,
    showArchived,
    setShowArchived,
    canArchive,
    archiveErrand,
    unarchiveErrand,
    archivingId,
    archiveError,
    dismissArchiveError,
    hasMore,
    loadingMore,
    loadMore,
  } = useErrandList();
  // The shared layout preference (Settings → layout columns): the column count
  // the list renders at, the page max-width it implies, and the setter wired
  // to the header's 1–4 select (persisted to settings by the hook itself).
  const layout = usePageLayout();
  // The viewer's name-display setting — drives the Author/Assignee filter labels.
  const { settings } = useSettings();

  // The card list — rendered the same way in both layout modes, so the two
  // branches below only differ in the wrapper (masonry vs. single column).
  const errandCards = errands.map((errand) => {
    // Subject badge — the subject's own color as the background (from
    // the subjects list the hook loads), white/ink text for contrast;
    // falls back to the CSS default indigo when it has no color.
    const subjectColor =
      errand.subjectId != null ? subjects.find((s) => s.id === errand.subjectId)?.color : undefined;
    return (
      <ErrandCard
        key={errand.id}
        errand={errand}
        subjectColor={subjectColor}
        archived={showArchived}
        canArchive={canArchive(errand)}
        archiving={archivingId === errand.id}
        onArchive={archiveErrand}
        onUnarchive={unarchiveErrand}
      />
    );
  });

  return (
    <div className={styles.container} style={layout.style}>
      <PageHeader
        title="Errands"
        layout="list"
        toolbar={
          <ErrandListToolbar
            staff={staff}
            nameDisplay={settings.nameDisplay}
            ownerFilter={ownerFilter}
            assigneeFilter={assigneeFilter}
            ownerCounts={ownerCounts}
            assigneeCounts={assigneeCounts}
            onOwnerFilterChange={setOwnerFilter}
            onAssigneeFilterChange={setAssigneeFilter}
            onResetFilters={resetFilters}
            filtersAtDefault={filtersAtDefault}
            layoutColumns={layout.columns}
            onLayoutColumnsChange={layout.setColumns}
            showArchived={showArchived}
            onShowArchivedChange={setShowArchived}
          />
        }
      >
        <Link to="/quiz" className={styles.quizBtn} title="Quizzes" aria-label="Quizzes">
          <span aria-hidden="true">{'\u{1F9E9}'}</span>
        </Link>
        <CreateButton
          icon={'\u{1F4CB}'}
          label="New errand"
          active={showCreator}
          activeLabel="Close"
          onClick={() => setShowCreator(!showCreator)}
        />
      </PageHeader>

      {archiveError && (
        <InlineBanner tone="error" message={archiveError} onDismiss={dismissArchiveError} />
      )}

      {showCreator && (
        <ErrandCreator
          onCreated={() => {
            setShowCreator(false);
            refetch();
          }}
          onCancel={() => setShowCreator(false)}
        />
      )}

      {(loading || loadError) && (
        <ResourceState
          loading={loading}
          error={loadError}
          onRetry={refetch}
          errorFallback="Failed to load errands"
        />
      )}

      {!loading && (
        <div className={styles.list}>
          <CardGrid
            columns={layout.columns}
            gap={16}
            empty={
              errands.length === 0 && <EmptyState icon={'\u{1F4CB}'} message="No errands yet." />
            }
            hasMore={errandCards.length > 0 && hasMore}
            loadingMore={loadingMore}
            onLoadMore={loadMore}
          >
            {errandCards}
          </CardGrid>
        </div>
      )}
    </div>
  );
}
