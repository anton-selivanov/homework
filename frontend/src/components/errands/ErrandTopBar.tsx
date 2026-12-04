/**
 * The editor-path top bar of the errand detail page: the back control, the
 * title, and the action cluster (the 👁 owner-preview toggle, the copy-link,
 * the ✏️ edit / 💾 save toggle, the 🗄️ archive, and the 🗑️ delete).
 *
 * A thin composition of the shared `ui/PageHeader` (`layout="detail"`) — the
 * "back + layout selector · title · actions" chrome is defined once (so it
 * can't drift from the post / occasion / quiz detail bars); this component
 * only supplies the errand-specific action cluster as the bar's children.
 * `ErrandDetail` owns the state and hands in resolved handlers / flags. Icon
 * actions use the
 * shared `ui/IconButton` primitive (one size, hover / focus, and 44px mobile
 * touch target).
 */
import type { ReactNode } from 'react';
import PageHeader from '../ui/PageHeader';
import CopyLinkButton from '../ui/CopyLinkButton';
import IconButton from '../ui/IconButton';

export interface ErrandTopBarProps {
  /** The back-button action (the page's `navigate(...)` / `goBack`). */
  onBack: () => void;
  /** Accessible name for the back button, e.g. "Back to errands". */
  backLabel: string;
  /** The errand title (rendered as the page's <h1>). */
  title: string;
  /** The errand route (`/errands/:id`) — drives the copy-link control. */
  path: string;
  /** True while the inline edit form is open (💾 save shown instead of ✏️). */
  editing: boolean;
  canSave: boolean;
  saving: boolean;
  onEdit: () => void;
  onSave: () => void;
  /** Whether the viewer may archive/unarchive (owner or ADMIN). */
  canArchive: boolean;
  archiving: boolean;
  /** Whether the errand is already archived (toggles 🗄️ / ♻️). */
  archived: boolean;
  onToggleArchive: () => void;
  onDelete: () => void;
  /** The 👁 owner-preview toggle, or `null` when the viewer cannot preview. */
  previewToggle?: ReactNode;
  /** The layout-columns select (page-owned), rendered beside the back button. */
  layoutControl?: ReactNode;
  /** The ★ favourites toggle (page-owned), or `null` when the viewer can't star. */
  favourite?: ReactNode;
}

export default function ErrandTopBar({
  onBack,
  backLabel,
  title,
  path,
  editing,
  canSave,
  saving,
  onEdit,
  onSave,
  canArchive,
  archiving,
  archived,
  onToggleArchive,
  onDelete,
  previewToggle,
  layoutControl,
  favourite,
}: ErrandTopBarProps) {
  return (
    <PageHeader
      layout="detail"
      onBack={onBack}
      backAriaLabel={backLabel}
      leadingSlot={layoutControl}
      title={title}
    >
      {previewToggle}
      <CopyLinkButton path={path} />
      {favourite}
      {editing ? (
        <IconButton
          icon="💾"
          label="Save and return to view"
          onClick={onSave}
          disabled={!canSave || saving}
        />
      ) : (
        <IconButton icon="✏️" label="Edit" onClick={onEdit} />
      )}
      {canArchive && (
        <IconButton
          icon={archived ? '♻️' : '🗄️'}
          label={archived ? 'Unarchive' : 'Archive this instance'}
          onClick={onToggleArchive}
          disabled={archiving}
        />
      )}
      <IconButton icon="🗑️" label="Delete" onClick={onDelete} />
    </PageHeader>
  );
}
