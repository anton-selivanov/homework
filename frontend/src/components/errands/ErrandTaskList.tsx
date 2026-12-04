/**
 * The SIMPLE-errand task checklist, shared by the three `ErrandDetail` modes
 * so the markup (and styling) can never drift between them:
 *   - sealed assignee view → checkboxes enabled (the assignee ticks off the
 *     work), no add/remove, quiet sealed note
 *   - edit mode            → checkboxes enabled, per-task remove + add-a-task
 *     row
 *   - owner view mode      → checkboxes disabled, no add/remove
 *
 * Presentational only: the task state and the toggle/remove/add actions live
 * in `useErrandDetail`; the section card is the shared `ErrandSection` component
 * (the error banner sits inside it), so it matches the sibling Quiz/Habit sections.
 */
import { useState } from 'react';
import type { FormEvent } from 'react';
import { Link } from 'react-router-dom';
import styles from './ErrandTaskList.module.css';
import EmptyState from '../ui/EmptyState';
import type { ErrandTask } from '../../types';
import Button from '../ui/Button';
import IconButton from '../ui/IconButton';
import CheckboxField from '../ui/CheckboxField';

interface ErrandTaskListProps {
  tasks: ErrandTask[];
  /** Checkboxes enabled (sealed + edit); disabled (owner view mode). */
  checkboxEnabled: boolean;
  /** Per-task remove buttons + the add-a-task row (edit mode only). */
  manageable: boolean;
  onToggle: (task: ErrandTask) => void;
  /** Required when `manageable`. */
  onRemove?: (task: ErrandTask) => void;
  /** Update a task's weight (edit mode). */
  onWeightChange?: (task: ErrandTask, weight: number) => void;
  /** Link an existing post as a task's proof (edit mode). */
  onLinkProof?: (task: ErrandTask, proofId: string) => void;
  /** Remove a task's linked proof (edit mode). */
  onUnlinkProof?: (task: ErrandTask) => void;
  /** Current add-a-task input value (required when `manageable`). */
  taskText?: string;
  /** Required when `manageable`. */
  onTaskTextChange?: (value: string) => void;
  /** Submit handler for the add-a-task row (required when `manageable`). */
  onAddTask?: (event: FormEvent) => void;
  /** True while an add-a-task request is in flight. */
  adding?: boolean;
  /** Empty-list message (varies by mode, e.g. the sealed wording). */
  emptyMessage: string;
  /** Quiet note under the list (e.g. the sealed-assignee note). */
  note?: string;
}

export default function ErrandTaskList({
  tasks,
  checkboxEnabled,
  manageable,
  onToggle,
  onRemove,
  onWeightChange,
  onLinkProof,
  onUnlinkProof,
  taskText = '',
  onTaskTextChange,
  onAddTask,
  adding = false,
  emptyMessage,
  note,
}: ErrandTaskListProps) {
  // The inline proof-link mini-form: which task it's open for + the typed id.
  const [proofOpenId, setProofOpenId] = useState<string | null>(null);
  const [proofDraft, setProofDraft] = useState('');

  const openProofForm = (task: ErrandTask) => {
    setProofOpenId(task.id);
    setProofDraft(task.proofId != null ? String(task.proofId) : '');
  };

  const submitProof = (task: ErrandTask, event: FormEvent) => {
    event.preventDefault();
    const proofId = proofDraft.trim();
    if (!proofId) return;
    onLinkProof?.(task, proofId);
    setProofOpenId(null);
    setProofDraft('');
  };

  return (
    <>
      {tasks.map((task) => (
        <div key={task.id} className={`${styles.task} ${task.done ? styles.done : ''}`}>
          <CheckboxField
            label={task.text}
            checked={task.done}
            disabled={!checkboxEnabled}
            onChange={() => onToggle(task)}
            className={styles.taskRow}
          />

          <span className={styles.taskMeta}>
            {manageable ? (
              <span
                className={styles.weightField}
                title="Weight — higher weights count more toward progress"
              >
                <input
                  key={`${task.id}-${task.weight ?? 1}`}
                  type="number"
                  min={1}
                  defaultValue={task.weight ?? 1}
                  aria-label={`Weight for "${task.text}"`}
                  onBlur={(e) => onWeightChange?.(task, Number(e.currentTarget.value))}
                />
              </span>
            ) : (
              task.weight != null &&
              task.weight > 1 && (
                <span className={styles.weightBadge} title={`Weight ×${task.weight}`}>
                  ×{task.weight}
                </span>
              )
            )}

            {task.proofId != null && (
              <Link
                to={`/posts/${task.proofId}`}
                className={styles.proofLink}
                title="Linked proof post"
              >
                🔗 proof
              </Link>
            )}

            {manageable &&
              task.proofId == null &&
              (proofOpenId === task.id ? (
                <form className={styles.proofForm} onSubmit={(e) => submitProof(task, e)}>
                  <input
                    autoFocus
                    type="text"
                    value={proofDraft}
                    placeholder="post id"
                    aria-label="Proof post id"
                    onChange={(e) => setProofDraft(e.currentTarget.value)}
                  />
                  <Button type="submit" variant="ghost" size="sm">
                    Link
                  </Button>
                  <IconButton icon="✕" label="Cancel" onClick={() => setProofOpenId(null)} />
                </form>
              ) : (
                <Button type="button" variant="ghost" size="sm" onClick={() => openProofForm(task)}>
                  + proof
                </Button>
              ))}

            {manageable && task.proofId != null && (
              <IconButton
                icon="✕"
                label="Remove linked proof"
                onClick={() => onUnlinkProof?.(task)}
              />
            )}

            {manageable && (
              <IconButton
                icon="✕"
                label={`Delete task: ${task.text}`}
                onClick={() => onRemove?.(task)}
              />
            )}
          </span>
        </div>
      ))}
      {tasks.length === 0 && <EmptyState message={emptyMessage} />}
      {manageable && onAddTask ? (
        <form className={styles.addTaskRow} onSubmit={onAddTask}>
          <input
            className={styles.addTaskInput}
            value={taskText}
            placeholder="Add a task…"
            onChange={(e) => onTaskTextChange?.(e.target.value)}
          />
          <Button
            type="submit"
            loading={adding}
            loadingLabel="Adding…"
            disabled={!taskText.trim()}
            className={styles.addTaskBtn}
          >
            Add
          </Button>
        </form>
      ) : null}
      {note && <p className={styles.note}>{note}</p>}
    </>
  );
}
