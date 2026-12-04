import type { Post } from '../../types';
import styles from './PostCard.module.css';
import MarkdownMediaRenderer from '../markdown/MarkdownMediaRenderer';
import { formatLocalDate } from '../../utils/timezone';
import { getEditableText } from '../../utils/postText';
import MoreMenu, { type MoreMenuItem } from '../ui/MoreMenu';
import Badge from '../ui/Badge';
import CardHeader from '../ui/CardHeader';
import MetaRow from '../ui/MetaRow';

interface PostCardProps {
  post: Post;
  canEdit: boolean;
  /** Optional: tap-to-open handler (whole card becomes a tap target). */
  onOpen?: () => void;
  onEdit?: () => void;
  onDelete?: () => void;
  /**
   * Whether the viewer may star posts (editor + favourites enabled). Drives the
   * "Add / Remove favourite" item in the "⋯" menu (editors only).
   */
  canFavourite?: boolean;
  /** Whether this post is currently in the viewer's starred list. */
  isFavourite?: boolean;
  /** Toggle this post's starred state. */
  onToggleFavourite?: () => void;
}

export default function PostCard({
  post,
  canEdit,
  onOpen,
  onEdit,
  onDelete,
  canFavourite = false,
  isFavourite = false,
  onToggleFavourite,
}: PostCardProps) {
  const contentToRender = getEditableText(post);
  const formattedDate = formatLocalDate(post.createdAt);
  const clickable = Boolean(onOpen);

  // Build the "⋯" menu from whatever this surface actually supports, so a card
  // never shows a no-op action (e.g. the Favourites page passes no onDelete).
  const menuItems: MoreMenuItem[] = [];
  if (canEdit) {
    if (onEdit) menuItems.push({ icon: '✏️', label: 'Edit', onClick: () => onEdit() });
    if (onDelete)
      menuItems.push({ icon: '🗑️', label: 'Delete', onClick: () => onDelete(), destructive: true });
  }
  if (canFavourite && onToggleFavourite) {
    menuItems.push(
      isFavourite
        ? { icon: '\u{2B50}\uFE0E', label: 'Unfavor', onClick: () => onToggleFavourite() }
        : { icon: '\u{2B50}', label: 'Favor', onClick: () => onToggleFavourite() },
    );
  }
  const showMenu = menuItems.length > 0;

  return (
    <div
      className={`${styles.card} ${clickable ? styles.clickable : ''}`}
      // Whole-card click is a mouse convenience only. The accessible,
      // keyboard-reachable control is the title <button> below — putting
      // role="button" on this container would nest interactive controls (the
      // title button, the ⋯ more button, markdown links), which is invalid
      // for assistive tech.
      onClick={
        clickable
          ? (e) => {
              // Let links and buttons (the ⋯ more button, the title) act on their own.
              const target = e.target as HTMLElement;
              if (target.closest('a') || target.closest('button')) return;
              onOpen?.();
            }
          : undefined
      }
    >
      {/* The header row (title + ⚑/💬 pills + "⋯" menu) renders through the
          shared `ui/CardHeader` — the row look lives in
          ui/CardHeader.module.css; this module keeps the clickable title
          (.titleLink) and the menu's stop-propagation wrapper.
          Edit / Delete (editors) and Add / Remove favourite (editors with
          favourites enabled) live behind a quiet "⋯" menu so the card reads
          as content first; Delete is flagged destructive. */}
      <CardHeader
        title={
          <>
            {post.isErrandReport && (
              <Badge icon="⚑" label="report" title="Auto-generated errand report" />
            )}
            {post.isComment && (
              <Badge
                icon={'\u{1F4AC}'}
                label="comment"
                title={`Comment on ${post.commentParentKind ?? 'entity'} ${post.commentParentId ?? ''}`}
              />
            )}
            {clickable ? (
              <button
                type="button"
                className={styles.titleLink}
                onClick={(e) => {
                  e.stopPropagation();
                  onOpen?.();
                }}
              >
                {post.title}
              </button>
            ) : (
              <span>{post.title}</span>
            )}
          </>
        }
        actions={
          showMenu ? (
            <span onClick={(e) => e.stopPropagation()}>
              <MoreMenu items={menuItems} />
            </span>
          ) : undefined
        }
      />
      {post.subjectName && <p className={styles.subject}>Subject: {post.subjectName}</p>}
      <div className={styles.markdownContent}>
        <MarkdownMediaRenderer
          content={contentToRender}
          textFragmentClassName={styles.markdownTextFragment}
          lightbox
        />
      </div>
      <MetaRow compact spread>
        <span>Author: {post.authorName ?? 'Unknown'}</span>
        <span>Created: {formattedDate}</span>
      </MetaRow>
    </div>
  );
}
