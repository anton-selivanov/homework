/**
 * The `/errands` list toolbar (the `PageHeader` `layout="list"` slot): the
 * Author + Assignee filter selects (with per-person counts), the ↺ reset, the
 * 1–4 layout select, and the 🗄️ active/archived toggle. Presentational — the
 * filter state lives in `useErrandList`; the layout columns are the shared
 * `usePageLayout` preference (the page wires them in).
 */
import Button from '../ui/Button';
import FilterSelect from '../ui/FilterSelect';
import LayoutColumnsSelect from '../ui/LayoutColumnsSelect';
import ToggleIconButton from '../ui/ToggleIconButton';
import { staffLabel } from '../../utils/names';
import type { NameDisplay, UserRef } from '../../types';

interface ErrandListToolbarProps {
  staff: UserRef[];
  nameDisplay: NameDisplay | null | undefined;
  ownerFilter: number | null;
  assigneeFilter: number | null;
  ownerCounts: Record<number, number>;
  assigneeCounts: Record<number, number>;
  onOwnerFilterChange: (id: number | null) => void;
  onAssigneeFilterChange: (id: number | null) => void;
  onResetFilters: () => void;
  filtersAtDefault: boolean;
  layoutColumns: number;
  onLayoutColumnsChange: (columns: number) => void;
  showArchived: boolean;
  onShowArchivedChange: (show: boolean) => void;
}

export default function ErrandListToolbar({
  staff,
  nameDisplay,
  ownerFilter,
  assigneeFilter,
  ownerCounts,
  assigneeCounts,
  onOwnerFilterChange,
  onAssigneeFilterChange,
  onResetFilters,
  filtersAtDefault,
  layoutColumns,
  onLayoutColumnsChange,
  showArchived,
  onShowArchivedChange,
}: ErrandListToolbarProps) {
  return (
    <>
      <FilterSelect
        label="Author"
        value={ownerFilter}
        onChange={onOwnerFilterChange}
        allLabel="All"
        options={staff.map((u) => ({
          value: u.id,
          label: staffLabel(u, nameDisplay),
          count: ownerCounts[u.id] ?? 0,
        }))}
      />
      <FilterSelect
        label="Assignee"
        value={assigneeFilter}
        onChange={onAssigneeFilterChange}
        allLabel="All"
        options={staff.map((u) => ({
          value: u.id,
          label: staffLabel(u, nameDisplay),
          count: assigneeCounts[u.id] ?? 0,
        }))}
      />
      <Button
        variant="ghost"
        size="sm"
        onClick={onResetFilters}
        disabled={filtersAtDefault}
        title="Reset author/assignee filters to your defaults"
        ariaLabel="Reset author/assignee filters to your defaults"
      >
        {'\u21BA'}
      </Button>
      <LayoutColumnsSelect value={layoutColumns} onChange={onLayoutColumnsChange} />
      <ToggleIconButton
        icon={'\u{1F5C4}\uFE0F'}
        pressed={showArchived}
        onToggle={() => onShowArchivedChange(!showArchived)}
        labelOff="Showing active — switch to archived"
        labelOn="Showing archived — switch to active"
        tone="dim"
      />
    </>
  );
}
