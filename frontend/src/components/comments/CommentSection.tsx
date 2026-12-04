/**
 * Presentational component: the comments section shown on Post/Errand/Occasion
 * detail pages.
 *
 * A thin view over the `useCommentInteractions` controller: the header, the
 * loading/empty states, the top-level thread list, the new-comment form, and
 * the delete `DeleteConfirm`. Each comment and its reply subtree render through
 * the recursive `CommentThread`. All state and logic (thread structure, branch
 * colors, the reply/delete/edit interactions, the post-action scroll-restore)
 * live in `hooks/posts/useCommentInteractions` — so this component has no local
 * state and nothing to test beyond rendering (see `CommentThread.test.tsx`).
 */
import { Link } from 'react-router-dom';
import styles from './CommentSection.module.css';
import EmptyState from '../ui/EmptyState';
import ResourceState from '../ui/ResourceState';
import SectionHeader from '../ui/SectionHeader';
import CommentThread, { type CommentInteraction } from './CommentThread';
import CommentComposer from './CommentComposer';
import DeleteConfirm from '../ui/DeleteConfirm';
import { useCommentInteractions } from '../../hooks/posts/useCommentInteractions';
import type { EntityKind } from '../../utils/entityNav';

interface CommentSectionProps {
  /** The parent entity's kind: "post" | "errand" | "occasion". */
  parentKind: EntityKind;
  /** The parent entity's id. */
  parentId: string;
  /** The parent's title (for the default comment title). */
  parentTitle?: string;
  /** The parent's subject id (inherited by new comments). */
  parentSubjectId?: string;
}

export default function CommentSection({
  parentKind,
  parentId,
  parentTitle,
  parentSubjectId,
}: CommentSectionProps) {
  const vm = useCommentInteractions({ parentKind, parentId, parentTitle, parentSubjectId });
  const {
    canWrite,
    posting,
    postError,
    fullEditorUrl,
    loading,
    comments,
    body,
    setBody,
    handlePost,
    topLevel,
    repliesByParent,
    branchColors,
    deleteTarget,
    setDeleteTarget,
    confirmDelete,
    dismissPostError,
  } = vm;

  // Bind the shared interaction surface for the recursive `CommentThread`.
  const interaction: CommentInteraction = {
    canWrite,
    posting,
    replyToId: vm.replyToId,
    replyBody: vm.replyBody,
    replyRef: vm.replyRef,
    setReplyBody: vm.setReplyBody,
    onReplySubmit: vm.handleReply,
    onToggleReply: vm.handleToggleReply,
    onDelete: setDeleteTarget,
    onEdit: vm.onEditComment,
  };

  return (
    <section className={styles.section} aria-label="Comments">
      {/* The shared section heading (title + "(N)" count + right-hand action) —
          one look for a section's top row across the app. */}
      <SectionHeader
        title={'💬 Comments'}
        count={comments.length}
        actions={
          canWrite ? (
            <Link
              to={fullEditorUrl}
              className={styles.fullEditorLink}
              title="Open in the full post editor"
            >
              Full editor ↗
            </Link>
          ) : undefined
        }
      />

      {loading && comments.length === 0 && (
        <ResourceState loading loadingText="Loading comments…" />
      )}
      {!loading && comments.length === 0 && (
        <EmptyState icon={'\u{1F4AC}'} message="No comments yet." />
      )}

      {comments.length > 0 && (
        <div className={styles.list}>
          {topLevel.map((c) => (
            <CommentThread
              key={c.id}
              comment={c}
              isReply={false}
              repliesByParent={repliesByParent}
              branchColors={branchColors}
              interaction={interaction}
            />
          ))}
        </div>
      )}

      {canWrite && (
        <form
          className={styles.form}
          onSubmit={(e) => {
            e.preventDefault();
            void handlePost();
          }}
        >
          {postError && <p className={styles.formError}>{postError}</p>}
          <CommentComposer
            value={body}
            onChange={setBody}
            placeholder="Write a comment…"
            submitLabel="Post comment"
            submittingLabel="Posting…"
            submitting={posting}
            onSubmit={() => void handlePost()}
            onClear={() => {
              setBody('');
              dismissPostError();
            }}
            ariaLabel="Comment text"
          />
        </form>
      )}

      {/* Delete confirmation — replaces window.confirm() (project standard). */}
      {deleteTarget && (
        <DeleteConfirm
          entity="Comment"
          message="Delete this comment?"
          onConfirm={confirmDelete}
          onCancel={() => setDeleteTarget(null)}
        />
      )}
    </section>
  );
}
