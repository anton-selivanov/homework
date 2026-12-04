// A single unified search result card (post, errand, occasion, quiz, question, task,
// answer, proof, assignment or record).
import styles from './SearchResultCard.module.css';
import { useNavigate } from 'react-router-dom';
import SubjectBadge from '../ui/SubjectBadge';
import Badge from '../ui/Badge';
import type { SearchHit, Subject } from '../../types';
import { TYPE_META } from '../../utils/search';

interface SearchResultCardProps {
  hit: SearchHit;
  subjects: Subject[];
}

const CARD_ACCENT: Record<SearchHit['type'], string> = {
  post: styles.cardPost,
  errand: styles.cardErrand,
  occasion: styles.cardOccasion,
  quiz: styles.cardQuiz,
  question: styles.cardQuestion,
  task: styles.cardTask,
  answer: styles.cardAnswer,
  proof: styles.cardProof,
  assignment: styles.cardAssignment,
  record: styles.cardRecord,
};

/** Renders one search hit. When the hit has a route, the whole card is a single
 * link and clicking anywhere on it opens the detail view; hits without a route
 * (assignments, records) render as a plain, non-navigable card. */
export default function SearchResultCard({ hit, subjects }: SearchResultCardProps) {
  const navigate = useNavigate();
  const commentMeta = { icon: String.fromCodePoint(0x1f4ac), label: 'Comment', cls: 'post' };
  const meta = hit.isComment ? commentMeta : TYPE_META[hit.type];
  const subject = hit.subjectId != null ? subjects.find((s) => s.id === hit.subjectId) : undefined;
  const subjectName = hit.subjectName ?? subject?.name ?? undefined;
  const subjectColor = subject?.color;
  const inner = (
    <>
      <div className={styles.header}>
        <span className={styles.badge} title={meta.label} aria-label={meta.label}>
          <span aria-hidden className={styles.badgeIcon}>
            {meta.icon}
          </span>
        </span>
        {subjectName && (
          <SubjectBadge name={subjectName} color={subjectColor} className={styles.subjectBadge} />
        )}
        {hit.isErrandReport && (
          <Badge
            icon={String.fromCodePoint(0x2691)}
            label="report"
            title="Auto-generated errand report"
            tone="neutral"
          />
        )}
      </div>
      <span className={styles.title}>{hit.title}</span>
      {hit.excerpt && <p className={styles.excerpt}>{hit.excerpt}</p>}
      {hit.meta && <p className={styles.meta}>{hit.meta}</p>}
    </>
  );
  const cardClass = styles.card + ' ' + CARD_ACCENT[hit.type];
  const link = hit.link;
  if (link == null) {
    return <div className={cardClass}>{inner}</div>;
  }
  return (
    <a
      className={cardClass}
      href={link}
      onClick={(event) => {
        event.preventDefault();
        navigate(link);
      }}
    >
      {inner}
    </a>
  );
}
