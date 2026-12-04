import styles from './PostsControlPanel.module.css';
import type { CSSProperties } from 'react';
import type { Subject } from '../../types';
import LayoutColumnsSelect from '../ui/LayoutColumnsSelect';
import PageHeader from '../ui/PageHeader';
import CreateButton from '../ui/CreateButton';
import Button from '../ui/Button';
import FilterSelect from '../ui/FilterSelect';
import ToggleIconButton from '../ui/ToggleIconButton';

interface PostsControlPanelProps {
  selectedSubjectId: string | undefined;
  /** The shared layout-column count (from `usePageLayout`), shown in the 1–4 select. */
  layoutColumns: number;
  /** The shared page max-width style (from `usePageLayout`) — keeps this title
   *  row's edges aligned with the post cards beneath it. */
  layoutStyle: CSSProperties;
  canEdit: boolean;
  subjects: Subject[];
  /** Whether the feed currently shows the viewer's errand auto-reports. */
  showErrandReports: boolean;
  /** Whether the feed currently shows comment posts. */
  showComments: boolean;
  onSubjectFilterChange: (subjectId: string | undefined) => void;
  onLayoutColumnsChange: (columns: number) => void;
  onShowErrandReportsChange: (value: boolean) => void;
  onShowCommentsChange: (value: boolean) => void;
  onCreatePost: () => void;
}

export default function PostsControlPanel({
  selectedSubjectId,
  layoutColumns,
  layoutStyle,
  canEdit,
  subjects,
  showErrandReports,
  showComments,
  onSubjectFilterChange,
  onLayoutColumnsChange,
  onShowErrandReportsChange,
  onShowCommentsChange,
  onCreatePost,
}: PostsControlPanelProps) {
  return (
    <div className={styles.container} style={layoutStyle}>
      <PageHeader
        title="Posts"
        layout="list"
        toolbar={
          <>
            {/* Subject filter — the shared labelled count-select (empty subjects
              show (0) so they stay discoverable). */}
            <FilterSelect
              id="subjectFilter"
              label="Subject"
              value={selectedSubjectId ?? null}
              onChange={(v) => onSubjectFilterChange(v ?? undefined)}
              allLabel="All Subjects"
              options={subjects.map((s) => ({
                value: s.id,
                label: s.name,
                count: s.postCount ?? 0,
              }))}
            />
            <LayoutColumnsSelect value={layoutColumns} onChange={onLayoutColumnsChange} />
            <ToggleIconButton
              icon={'⚑'}
              pressed={showErrandReports}
              onToggle={() => onShowErrandReportsChange(!showErrandReports)}
              labelOff="Show your errand auto-reports"
              labelOn="Hide your errand auto-reports"
              tone="flag"
            />
            <ToggleIconButton
              icon={'💬'}
              pressed={showComments}
              onToggle={() => onShowCommentsChange(!showComments)}
              labelOff="Show comment posts"
              labelOn="Hide comment posts"
              tone="dim"
              slashWhenOff
            />
            {selectedSubjectId !== undefined && (
              <Button variant="ghost" size="sm" onClick={() => onSubjectFilterChange(undefined)}>
                Clear
              </Button>
            )}
          </>
        }
      >
        {canEdit && (
          <CreateButton
            icon={'\u{1F4C4}\uFE0F'}
            label="New post"
            onClick={onCreatePost}
            className={styles.hideOnMobile}
          />
        )}
      </PageHeader>
    </div>
  );
}
