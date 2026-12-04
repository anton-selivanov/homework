/**
 * Create / edit an occasion (calendar event) on a full page.
 *
 * Presentational only: form state, save flow, and navigation live in
 * `hooks/useOccasionForm`; the field markup lives in
 * `components/occasions/OccasionForm` (the shared form component, mirroring
 * `errands/ErrandForm` and `post-editor/PostEditorForm`). The page keeps the
 * chrome (container / back button / title / action group / layout selector)
 * and renders `<OccasionForm>`. Save failures surface through
 * `InlineBanner` for consistency with the rest of the app.
 */
import type { Occasion } from '../types';
import styles from './EditOccasion.module.css';
import InlineBanner from '../components/ui/InlineBanner';
import ResourceState from '../components/ui/ResourceState';
import { MediaContentProvider } from '../context/MediaContentProvider';
import { usePostMediaManager } from '../hooks/posts/usePostMediaManager';
import PageHeader from '../components/ui/PageHeader';
import IconButton from '../components/ui/IconButton';
import FavouriteButton from '../components/ui/FavouriteButton';
import CopyLinkButton from '../components/ui/CopyLinkButton';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import OccasionForm from '../components/occasions/OccasionForm';
import { useEditOccasionPage } from '../hooks/occasions/useEditOccasionPage';
import { useOccasionForm } from '../hooks/occasions/useOccasionForm';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { useFavourite } from '../hooks/favourites/useFavourite';

/**
 * Thin presentational body. All state and the save flow live in
 * `useOccasionForm`; the page chrome (top bar + action group) is styled in the
 * co-located CSS module, and the field card is `components/occasions/OccasionForm`.
 */
interface EditOccasionFormProps {
  existingOccasion: Occasion | null;
  returnTo: string | null;
  initialStart?: string;
  initialEnd?: string;
  initialStartTime?: string;
  initialEndTime?: string;
  onNavigate: (path: string) => void;
}

function EditOccasionForm(props: EditOccasionFormProps) {
  const { existingOccasion } = props;
  // The description body is shared with the media layer via MediaContentContext,
  // so the form (and its `useOccasionForm` save) must run inside the provider.
  return (
    <MediaContentProvider initialContent={existingOccasion?.description ?? ''}>
      <EditOccasionFormBody {...props} />
    </MediaContentProvider>
  );
}

function EditOccasionFormBody({
  existingOccasion,
  returnTo,
  initialStart,
  initialEnd,
  initialStartTime,
  initialEndTime,
  onNavigate,
}: EditOccasionFormProps) {
  const occasionId = existingOccasion?.id ?? null;
  const mediaManager = usePostMediaManager(occasionId);
  const form = useOccasionForm(existingOccasion, {
    returnTo,
    onNavigate,
    initialStart,
    initialEnd,
    initialStartTime,
    initialEndTime,
    mediaManager,
  });
  // Shared layout preference — the page width follows the user's chosen column
  // count, so this page reads at the same width as the list pages.
  const layout = usePageLayout();
  // Personal favourites (editors who enabled it): the ★ — only shown for an
  // existing (saved) occasion (gated on `existingOccasion` in the actions below).
  const { canFavourite, isFavourite, toggleFavourite } = useFavourite();

  return (
    <div className={styles.container} style={layout.style}>
      {/* The shared top bar (`layout="center"` — the grid-centred title the
          other edit pages use). Back = cancel; the 💾 stays active (never
          fogged) — validation surfaces through the error banner. */}
      <PageHeader
        layout="center"
        onBack={form.handleCancel}
        backAriaLabel="Cancel"
        leadingSlot={<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />}
        title={form.isEditing ? 'Edit Occasion' : 'Add Occasion'}
      >
        {existingOccasion && (
          <CopyLinkButton path={`/schedule/occasion?occasionId=${existingOccasion.id}`} />
        )}
        {existingOccasion && canFavourite && (
          <FavouriteButton
            isFavourite={isFavourite(existingOccasion.id)}
            onToggle={() => toggleFavourite(existingOccasion.id)}
          />
        )}
        <IconButton icon="↩️" label="Cancel" onClick={form.handleCancel} />
        <IconButton
          icon="💾"
          label={form.isEditing ? 'Update' : 'Save'}
          onClick={form.handleSave}
        />
      </PageHeader>

      {form.saveError && (
        <InlineBanner tone="error" message={form.saveError} onDismiss={form.clearErrors} />
      )}

      <OccasionForm form={form} mediaManager={mediaManager} columns={layout.columns} />
    </div>
  );
}

/**
 * Route entry point: uses `useEditOccasionPage` to resolve dependencies
 * and renders the presentational EditOccasionForm.
 */
export default function EditOccasion() {
  const {
    existingOccasion,
    loading,
    returnTo,
    initialStart,
    initialEnd,
    initialStartTime,
    initialEndTime,
    navigate,
  } = useEditOccasionPage();
  // Shared layout preference for the loading placeholder's width (the loaded
  // form below uses its own instance of the same hook).
  const layout = usePageLayout();

  if (loading && existingOccasion === null) {
    return (
      <div className={styles.container} style={layout.style}>
        <PageHeader
          layout="center"
          onBack={() => navigate(returnTo || '/schedule')}
          backAriaLabel="Back to Schedule"
          title="Occasion"
        />
        <ResourceState loading loadingText="Loading…" />
      </div>
    );
  }

  return (
    <EditOccasionForm
      existingOccasion={existingOccasion}
      returnTo={returnTo}
      initialStart={initialStart}
      initialEnd={initialEnd}
      initialStartTime={initialStartTime}
      initialEndTime={initialEndTime}
      onNavigate={navigate}
    />
  );
}
