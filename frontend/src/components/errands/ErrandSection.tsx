/**
 * A titled content "card" for one errand kind (Tasks / Quiz / Habit).
 *
 * Shared by the `ErrandDetail` page and the sealed `SealedErrandView` so the
 * section chrome (the card + its heading via the shared `ui/SectionHeader`)
 * is defined once and can't drift between the two renderings. The section
 * body — the task checklist, quiz, or habit widgets — is passed as `children`
 * and stays with each surface (their per-kind props differ: sealed vs.
 * editable).
 *
 * Presentational only; styling lives in `ErrandSection.module.css`.
 */
import type { ReactNode } from 'react';
import SectionHeader from '../ui/SectionHeader';
import styles from './ErrandSection.module.css';

interface ErrandSectionProps {
  /**
   * The card heading, e.g. "Tasks" or "Habit". Optional — the QUIZ card omits
   * it because `quiz/QuizSection` renders its own unified `Quiz: …` header row
   * (name + stats + actions on one line) as the card's heading.
   */
  title?: string;
  children: ReactNode;
}

export default function ErrandSection({ title, children }: ErrandSectionProps) {
  return (
    <section className={styles.section}>
      {title ? <SectionHeader title={title} /> : null}
      {children}
    </section>
  );
}
