/**
 * A single comment and its reply subtree (recursive).
 *
 * Presentational: renders one comment card plus its nested replies. All
 * interaction state (which reply form is open, the shared reply text, the
 * branch color) arrives via the `interaction` surface + props from
 * `useCommentInteractions`. Keeping it stateless means the top-level and reply
 * markup live in one place (they can't drift) and the recursion is easy to test
 * in isolation (see `CommentThread.test.tsx`).
 */
import MarkdownMediaRenderer from '../markdown/MarkdownMediaRenderer';
import MoreMenu from '../ui/MoreMenu';
import Button from '../ui/Button';
import CommentComposer from './CommentComposer';
import { formatLocalDateTime } from '../../utils/timezone';
import { stripReLink, extractReLinkTarget, countDescendants } from '../../utils/commentThreads';
import type { Comment } from '../../types';
import styles from './CommentSection.module.css';

/**
 * The shared interaction surface a comment node renders against. Bound by
 * `CommentSection` from the `useCommentInteractions` return.
 */
export interface CommentInteraction {
  canWrite: boolean;
  posting: boolean;
  /** The one reply form currently open (single-open invariant). */
  replyToId: string | null;
  /** The shared reply text — the one open form binds to this. */
  replyBody: string;
  /** Ref to the one open reply textarea (for focus-on-open). */
  replyRef: React.RefObject<HTMLTextAreaElement | null>;
  setReplyBody: (value: string) => void;
  onReplySubmit: () => void;
  onToggleReply: (id: string) => void;
  onDelete: (comment: Comment) => void;
  onEdit: (id: string) => void;
}

interface CommentThreadProps {
  comment: Comment;
  /** True when this node is a reply (vs. a top-level comment). */
  isReply: boolean;
  /** Replies grouped by the id of the comment they reply to (drives recursion). */
  repliesByParent: Map<string, Comment[]>;
  /** Connector color per branch id (computed once, in pre-order). */
  branchColors: Map<string, string>;
  /** The shared interaction surface. */
  interaction: CommentInteraction;
}

export default function CommentThread({
  comment,
  isReply,
  repliesByParent,
  branchColors,
  interaction,
}: CommentThreadProps) {
  const {
    canWrite,
    posting,
    replyToId,
    replyBody,
    replyRef,
    setReplyBody,
    onReplySubmit,
    onToggleReply,
    onDelete,
    onEdit,
  } = interaction;

  const replies = repliesByParent.get(comment.id) ?? [];
  const branchColor = branchColors.get(comment.id);
  const replyCount = replies.length > 0 ? countDescendants(comment.id, repliesByParent) : 0;
  const replyOpen = replyToId === comment.id;

  return (
    <div className={isReply ? styles.replyItem : styles.thread} data-comment-id={comment.id}>
      {/* The card (header + body + footer + optional reply form). */}
      <div className={isReply ? styles.replyCard : styles.commentCard}>
        <div className={styles.commentHeader}>
          <span className={styles.reLink}>{extractReLinkTarget(comment.content)}</span>
          <span>{comment.authorName ?? 'Unknown'}</span>
          <span>{formatLocalDateTime(comment.updatedAt ?? comment.createdAt)}</span>
          {canWrite && (
            <span className={styles.headerActions}>
              {/* Edit/Delete live behind a quiet "⋯" menu (the same treatment
                  as the post / quiz list cards). */}
              <MoreMenu
                label={`Comment by ${comment.authorName ?? 'Unknown'}`}
                items={[
                  { icon: '✏️', label: 'Edit', onClick: () => onEdit(comment.id) },
                  {
                    icon: '🗑️',
                    label: 'Delete',
                    onClick: () => onDelete(comment),
                    destructive: true,
                  },
                ]}
              />
            </span>
          )}
        </div>
        <div className={styles.commentBody}>
          <MarkdownMediaRenderer content={stripReLink(comment.content)} />
        </div>
        <div className={styles.commentFooter}>
          {replyCount > 0 && <span className={styles.replyCount}>{replyCount} replies</span>}
          {canWrite && (
            <Button
              variant="ghost"
              size="sm"
              className={styles.replyBtn}
              onClick={() => onToggleReply(comment.id)}
            >
              {replyOpen ? 'Cancel' : '↩ Reply'}
            </Button>
          )}
        </div>
        {canWrite && replyOpen && (
          <div className={styles.replyForm}>
            <CommentComposer
              compact
              value={replyBody}
              onChange={setReplyBody}
              placeholder={`Reply to ${comment.authorName ?? 'this comment'}…`}
              submitLabel="Send"
              submittingLabel="Sending…"
              submitting={posting}
              onSubmit={onReplySubmit}
              onClear={() => {
                setReplyBody('');
                onToggleReply(comment.id);
              }}
              ariaLabel="Reply"
              textareaRef={replyRef}
            />
          </div>
        )}
      </div>

      {/* Nested replies (recursive). */}
      {replies.length > 0 && (
        <div className={styles.replies} style={{ borderLeftColor: branchColor }}>
          {replies.map((child) => (
            <CommentThread
              key={child.id}
              comment={child}
              isReply
              repliesByParent={repliesByParent}
              branchColors={branchColors}
              interaction={interaction}
            />
          ))}
        </div>
      )}
    </div>
  );
}
