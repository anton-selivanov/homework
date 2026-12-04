/**
 * The errand body sections (non-sealed): renders the single section matching
 * `errand.kind` — the SIMPLE task checklist (interactive in edit mode), the
 * QUIZ-errand quiz link, or the HABIT body.
 *
 * Presentational dispatch so the detail page and the sealed view share the
 * same `ErrandTaskList` / `quiz/QuizSection` / `HabitSection` building blocks
 * (see this directory's README → "Why the pieces are shared"). State and
 * actions live in the `useErrandDetail` controller (via `useErrandDetailMode`).
 */
import styles from './ErrandKindContent.module.css';
import type { Errand } from '../../types';
import type { UseErrandTasksReturn } from '../../hooks/errands/useErrandTasks';
import ErrandSection from './ErrandSection';
import ErrandTaskList from './ErrandTaskList';
import HabitSection from './HabitSection';
import QuizSection from '../quiz/QuizSection';
import InlineBanner from '../ui/InlineBanner';

interface ErrandKindContentProps {
  errand: Errand;
  /** Edit mode: the SIMPLE task checklist becomes manageable. */
  editing: boolean;
  /** The `useErrandTasks` slice (SIMPLE task checklist state + actions). */
  tasks: UseErrandTasksReturn;
  /** Called after a quiz is linked / re-linked to the errand (the page refetches). */
  onQuizLinked: () => void;
  /** Called after an inline quiz submit (the page refetches). */
  onQuizSubmitted?: () => void;
}

export default function ErrandKindContent({
  errand,
  editing,
  tasks,
  onQuizLinked,
  onQuizSubmitted,
}: ErrandKindContentProps) {
  const {
    taskError,
    dismissTaskError,
    toggleTask,
    removeTask,
    addTask,
    updateTaskWeight,
    linkTaskProof,
    unlinkTaskProof,
    taskText,
    setTaskText,
    adding,
  } = tasks;
  return (
    <div className={styles.content}>
      {errand.kind === 'SIMPLE' && (
        <ErrandSection title="Tasks">
          {editing && taskError && (
            <InlineBanner tone="error" message={taskError} onDismiss={dismissTaskError} />
          )}
          <ErrandTaskList
            tasks={errand.tasks}
            checkboxEnabled={editing}
            manageable={editing}
            onToggle={(task) => void toggleTask(task)}
            onRemove={(task) => void removeTask(task)}
            onWeightChange={(task, weight) => void updateTaskWeight(task, weight)}
            onLinkProof={(task, postId) => void linkTaskProof(task, postId)}
            onUnlinkProof={(task) => void unlinkTaskProof(task)}
            taskText={taskText}
            onTaskTextChange={setTaskText}
            onAddTask={addTask}
            adding={adding}
            emptyMessage={editing ? 'No tasks yet — add the first one below.' : 'No tasks yet.'}
          />
        </ErrandSection>
      )}

      {errand.kind === 'QUIZ' && (
        // No `title` — `QuizSection` renders its own unified `Quiz: …` header
        // row (name + stats + actions on one line) as the card's heading.
        <ErrandSection>
          <QuizSection
            errandId={errand.id}
            initialQuiz={errand.quiz ?? null}
            errandSubjectId={errand.subjectId ?? null}
            onLinked={onQuizLinked}
            onSubmitted={onQuizSubmitted}
            canLink={editing}
          />
        </ErrandSection>
      )}

      {errand.kind === 'HABIT' && (
        <ErrandSection title="Habit">
          <HabitSection
            errandId={errand.id}
            habit={errand.habit ?? null}
            reportPostId={errand.reportPostId ?? null}
          />
        </ErrandSection>
      )}
    </div>
  );
}
