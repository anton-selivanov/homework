// Presentational create form for an errand. All field state, the picker
// fetches, validation, and the save flow live in the shared `useErrandForm`
// hook, and the field JSX in the shared `ErrandForm` component — the edit
// form on `ErrandDetail` renders that same component, so the two can never
// drift.
//
// The description body + its media share `MediaContentContext` (the post
// editor's ADR), so the form must run inside the provider.
import { useErrandForm } from '../../hooks/errands/useErrandForm';
import ErrandForm from './ErrandForm';
import { MediaContentProvider } from '../../context/MediaContentProvider';
import { usePostMediaManager } from '../../hooks/posts/usePostMediaManager';

interface ErrandCreatorProps {
  /** Called after a successful create (used by the list page). */
  onCreated?: () => void;
  /** Optional cancel action (closes the create form). */
  onCancel?: () => void;
}

export default function ErrandCreator(props: ErrandCreatorProps) {
  return (
    <MediaContentProvider>
      <ErrandCreatorBody {...props} />
    </MediaContentProvider>
  );
}

function ErrandCreatorBody({ onCreated, onCancel }: ErrandCreatorProps) {
  // Create mode: no errand id yet — media uploads resolve the new id at save time.
  const mediaManager = usePostMediaManager(null);
  const form = useErrandForm({ onSaved: onCreated, mediaManager });

  return <ErrandForm form={form} mediaManager={mediaManager} onCancel={onCancel} />;
}
