// @vitest-environment happy-dom
/**
 * Smoke tests for the recursive `CommentThread` comment node.
 *
 * `CommentThread` is presentational (no API, no providers), so a plain render
 * with a stub `interaction` surface is enough. These tests guard the card
 * markup, the recursive reply rendering, the read/write gating, and the reply
 * / edit / delete callbacks.
 */
import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen, cleanup, fireEvent } from '@testing-library/react';
import CommentThread, { type CommentInteraction } from './CommentThread';
import { groupComments, assignBranchColors } from '../../utils/commentThreads';
import type { Comment } from '../../types';

function makeComment(id: string, content = `body ${id}`): Comment {
  return {
    id,
    title: `Comment ${id}`,
    content,
    authorName: `user${id}`,
    createdAt: '2025-01-01T00:00:00Z',
  };
}

function makeInteraction(overrides: Partial<CommentInteraction> = {}): CommentInteraction {
  return {
    canWrite: false,
    posting: false,
    replyToId: null,
    replyBody: '',
    replyRef: { current: null },
    setReplyBody: vi.fn(),
    onReplySubmit: vi.fn(),
    onToggleReply: vi.fn(),
    onDelete: vi.fn(),
    onEdit: vi.fn(),
    ...overrides,
  };
}

/** Render the top-level threads for a flat comment list (mirrors CommentSection). */
function renderThreads(comments: Comment[], interaction: CommentInteraction = makeInteraction()) {
  const thread = groupComments(comments, '99');
  return render(
    <div>
      {thread.topLevel.map((c) => (
        <CommentThread
          key={c.id}
          comment={c}
          isReply={false}
          repliesByParent={thread.repliesByParent}
          branchColors={assignBranchColors(thread)}
          interaction={interaction}
        />
      ))}
    </div>,
  );
}

afterEach(cleanup);

describe('CommentThread', () => {
  it('renders a comment card with the author and the (Re-link-stripped) body', () => {
    renderThreads([makeComment('1', 'Hello world')]);
    expect(screen.getByText('user1')).toBeTruthy();
    expect(screen.getByText('Hello world')).toBeTruthy();
  });

  it('strips the leading [Re] link from the body but shows it in the header', () => {
    renderThreads([makeComment('1', '[Re](/posts/99)\n\nstripped body')]);
    expect(screen.getByText('stripped body')).toBeTruthy();
    expect(screen.getByText('/posts/99')).toBeTruthy();
  });

  it('renders nested replies recursively and the reply count', () => {
    const top = makeComment('1', '[Re](/posts/99)\n\ntop body');
    const r1 = makeComment('11', '[Re](/posts/1)\n\nreply body');
    r1.commentParentId = '1';
    renderThreads([top, r1]);
    expect(screen.getByText('top body')).toBeTruthy();
    expect(screen.getByText('reply body')).toBeTruthy();
    expect(screen.getByText('1 replies')).toBeTruthy();
  });

  it('shows the Edit/Delete actions as a ⋯ menu trigger only when the user can write', () => {
    renderThreads([makeComment('1')], makeInteraction({ canWrite: true }));
    const trigger = screen.getByRole('button', { name: 'Comment by user1' });
    expect(trigger.getAttribute('aria-haspopup')).toBe('menu');
    // Closed by default; the items appear once the menu is opened.
    expect(screen.queryByRole('menuitem', { name: 'Edit' })).toBeNull();
    fireEvent.click(trigger);
    expect(screen.getByRole('menuitem', { name: 'Edit' })).toBeTruthy();
    expect(screen.getByRole('menuitem', { name: 'Delete' })).toBeTruthy();
  });

  it('hides the Edit/Delete actions for read-only users', () => {
    renderThreads([makeComment('1')], makeInteraction({ canWrite: false }));
    expect(screen.queryByRole('button', { name: 'Comment by user1' })).toBeNull();
  });

  it('calls onToggleReply with the comment id when Reply is clicked', () => {
    const onToggleReply = vi.fn();
    renderThreads([makeComment('1')], makeInteraction({ canWrite: true, onToggleReply }));
    fireEvent.click(screen.getByRole('button', { name: /Reply/ }));
    expect(onToggleReply).toHaveBeenCalledWith('1');
  });

  it('wires the Edit / Delete menu items to onEdit / onDelete', () => {
    const onEdit = vi.fn();
    const onDelete = vi.fn();
    const c = makeComment('7');
    renderThreads([c], makeInteraction({ canWrite: true, onEdit, onDelete }));
    const trigger = () => screen.getByRole('button', { name: 'Comment by user7' });
    fireEvent.click(trigger());
    fireEvent.click(screen.getByRole('menuitem', { name: 'Edit' }));
    expect(onEdit).toHaveBeenCalledWith('7');
    // The menu closes after a choice — reopen it for Delete.
    fireEvent.click(trigger());
    fireEvent.click(screen.getByRole('menuitem', { name: 'Delete' }));
    expect(onDelete).toHaveBeenCalledWith(c);
  });
});
