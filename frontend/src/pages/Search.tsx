// Presentational component for the Search page (logic lives in useSearchPage).
import styles from './Search.module.css';
import CardGrid from '../components/ui/CardGrid';
import ResourceState from '../components/ui/ResourceState';
import SearchResultCard from '../components/search/SearchResultCard';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { useSearchPage } from '../hooks/pages/useSearchPage';
import { TYPE_META } from '../utils/search';
import ToggleIconButton from '../components/ui/ToggleIconButton';
import SearchField from '../components/ui/SearchField';
import type { SearchType } from '../types';

/** The ten searchable domains, in display order (kept in sync with the hook). */
const CHIP_ORDER: SearchType[] = [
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

/**
 * Global unified search: type a query, optionally narrow to Post / Errand /
 * Occasion, and browse the results in a masonry or single-column grid.
 * The query is seeded from ?q= (set by the global search).
 */
export default function SearchPage() {
  // The shared layout preference (Settings → layout columns): the column count
  // results render at, the page max-width it implies, and the setter wired to
  // the 1–4 select (persisted to settings by the hook itself).
  const layout = usePageLayout();
  const page = useSearchPage();

  // True when there is an active, successful search to render as cards.
  const showGrid = page.hasQuery && page.loading === false && page.error === null;

  const cards = page.hits.map((hit) => (
    <SearchResultCard key={hit.type + '-' + hit.id} hit={hit} subjects={page.subjects} />
  ));

  return (
    <div className={styles.wrap} style={layout.style}>
      <div className={styles.header}>
        <div className={styles.chips}>
          {CHIP_ORDER.map((t) => (
            <ToggleIconButton
              key={t}
              icon={TYPE_META[t].icon}
              pressed={page.activeTypes.has(t)}
              onToggle={() => page.toggleType(t)}
              labelOff={TYPE_META[t].label}
              labelOn={TYPE_META[t].label}
              tone="dim"
              size="sm"
            />
          ))}
          <ToggleIconButton
            icon={'⚑'}
            pressed={page.showReports}
            onToggle={() => page.setShowReports(!page.showReports)}
            labelOff="Show your errand auto-reports"
            labelOn="Hide your errand auto-reports"
            tone="flag"
          />
          <ToggleIconButton
            icon={'💬'}
            pressed={page.showComments}
            onToggle={() => page.setShowComments(!page.showComments)}
            labelOff="Show comment posts"
            labelOn="Hide comment posts"
            tone="dim"
            slashWhenOff
          />
        </div>
        <LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />
        <div className={styles.searchbox}>
          <SearchField
            id="global-search"
            placeholder="Search posts, errands, quizzes, occasions and more..."
            value={page.query}
            onChange={(v) => page.setQuery(v)}
            hint={
              page.hasQuery === false
                ? 'Type at least two characters to search across posts, errands, quizzes, occasions and more.'
                : undefined
            }
          />
        </div>
      </div>
      <div className={styles.grid}>
        {page.hasQuery && (
          <ResourceState
            loading={page.loading}
            error={page.error}
            onRetry={page.refetch}
            errorFallback="Failed to load search results"
            loadingText="Searching..."
          />
        )}
        {showGrid && (
          <CardGrid
            columns={layout.columns}
            gap={16}
            empty={
              page.hits.length === 0 && (
                <p className={styles.hint}>No results for "{page.query.trim()}".</p>
              )
            }
            hasMore={page.hits.length > 0 && page.hasMore}
            loadingMore={page.loadingMore}
            onLoadMore={page.loadMore}
          >
            {cards}
          </CardGrid>
        )}
      </div>
    </div>
  );
}
