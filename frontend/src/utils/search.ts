// Pure helpers that turn a SearchResponse into a single, ordered, filterable list
// of hits. No React or DOM, so these run and are unit-tested in a plain node env.
import type { SearchHit, SearchResponse, SearchType } from '../types';
import { entityPath } from './entityNav';
import { formatLocalDate } from './timezone';

/** Icon, label and CSS class for each search domain (shared by the chips and the card). */
export const TYPE_META: Record<SearchType, { icon: string; label: string; cls: string }> = {
  post: { icon: String.fromCodePoint(0x1f4c4), label: 'Post', cls: 'post' },
  errand: { icon: String.fromCodePoint(0x1f4cb), label: 'Errand', cls: 'errand' },
  occasion: { icon: String.fromCodePoint(0x1f4c5), label: 'Occasion', cls: 'occasion' },
  quiz: { icon: String.fromCodePoint(0x1f9ee), label: 'Quiz', cls: 'quiz' },
  question: { icon: String.fromCodePoint(0x2753), label: 'Question', cls: 'question' },
  task: { icon: String.fromCodePoint(0x2611, 0xfe0f), label: 'Task', cls: 'task' },
  answer: { icon: String.fromCodePoint(0x270d, 0xfe0f), label: 'Answer', cls: 'answer' },
  proof: { icon: String.fromCodePoint(0x2705), label: 'Proof', cls: 'proof' },
  assignment: { icon: String.fromCodePoint(0x1f4cc), label: 'Assignment', cls: 'assignment' },
  record: { icon: String.fromCodePoint(0x1f9fe), label: 'Record', cls: 'record' },
};

/**
 * Turn raw markdown/HTML content into a clean, short plain-text excerpt: drop HTML
 * comments (the errand-report marker), unwrap links to their visible label, and strip
 * heading, task-list and emphasis markers so no invisible syntax shows through.
 * (Shared with `productMapping` — the home-feed adapter uses it for `Post.excerpt`.)
 */
export function excerptOf(raw: string): string {
  if (!raw) {
    return '';
  }
  const text = raw
    .replace(/<!--[\s\S]*?-->/g, ' ') // drop HTML comments (errand-report marker)
    .replace(/!?\[([^\]]*)\]\([^)]*\)/g, '$1') // markdown links/images -> their visible label
    .replace(/^\s{0,3}#{1,6}\s+/gm, ' ') // drop heading markers (## ...)
    .replace(/^\s*[-*+]\s+\[([ xX])\]\s*/gm, (_m, box) => (box.trim() === '' ? '☐ ' : '✓ ')) // task-list boxes -> check/pending
    .replace(/[*_`]/g, ''); // strip emphasis / code markers
  return text.replace(/\s+/g, ' ').trim().slice(0, 220);
}
/** Flatten a SearchResponse into one ordered list of display-ready hits. */
export function toHits(response: SearchResponse): SearchHit[] {
  const hits: SearchHit[] = [];
  for (const post of response.posts?.items ?? []) {
    hits.push({
      type: 'post',
      id: post.id,
      title: post.title,
      excerpt: excerptOf(post.content ?? ''),
      meta: 'Created ' + formatLocalDate(post.createdAt),
      recency: post.createdAt,
      link: entityPath('post', post.id),
      subjectId: post.subjectId,
      subjectName: post.subjectName,
      isErrandReport: post.isErrandReport,
      isComment: post.isComment,
    });
  }
  for (const errand of response.errands?.items ?? []) {
    hits.push({
      type: 'errand',
      id: errand.id,
      title: errand.title,
      excerpt: excerptOf(errand.description ?? ''),
      meta: [errand.kind, errand.dueAt ? 'Due ' + formatLocalDate(errand.dueAt) : '']
        .filter(Boolean)
        .join(' '),
      recency: errand.dueAt ?? errand.updatedAt ?? errand.createdAt,
      link: entityPath('errand', errand.id),
      subjectId: errand.subjectId,
      subjectName: errand.subjectName,
    });
  }
  for (const occasion of response.occasions?.items ?? []) {
    hits.push({
      type: 'occasion',
      id: occasion.id,
      title: occasion.title,
      excerpt: excerptOf(occasion.description ?? ''),
      meta: [occasion.location, formatLocalDate(occasion.startAt)].filter(Boolean).join(' '),
      recency: occasion.startAt,
      link: entityPath('occasion', occasion.id),
      subjectId: occasion.subjectId,
    });
  }
  for (const quiz of response.quizzes?.items ?? []) {
    hits.push({
      type: 'quiz',
      id: quiz.id,
      title: quiz.title,
      excerpt: '',
      meta: [quiz.subjectName, quiz.questionCount != null ? quiz.questionCount + ' questions' : '']
        .filter(Boolean)
        .join(' '),
      recency: '',
      link: '/quiz/' + quiz.id,
      subjectId: quiz.subjectId,
      subjectName: quiz.subjectName,
    });
  }
  for (const question of response.questions?.items ?? []) {
    const optionText = (question.options ?? [])
      .map((option) => option.text ?? '')
      .filter(Boolean)
      .join(' | ');
    hits.push({
      type: 'question',
      id: question.id,
      title: question.prompt ?? '',
      excerpt: optionText,
      meta: 'Question',
      recency: '',
      link: question.quizId != null ? '/quiz/' + question.quizId : undefined,
    });
  }
  for (const task of response.tasks?.items ?? []) {
    hits.push({
      type: 'task',
      id: task.id,
      title: task.text ?? '',
      excerpt: '',
      meta: 'Checklist item',
      recency: '',
      link: task.errandId != null ? entityPath('errand', task.errandId) : undefined,
    });
  }
  for (const answer of response.answers?.items ?? []) {
    hits.push({
      type: 'answer',
      id: answer.id,
      title: answer.name ?? '',
      excerpt: answer.value ?? '',
      meta: 'Submitted answer',
      recency: '',
      link: answer.quizId != null ? '/quiz/' + answer.quizId : undefined,
    });
  }
  for (const proof of response.proofs?.items ?? []) {
    hits.push({
      type: 'proof',
      id: proof.id,
      title: proof.name ?? '',
      excerpt: proof.note ?? '',
      meta: 'Habit proof',
      recency: '',
      link: proof.evidencePostId != null ? entityPath('post', proof.evidencePostId) : undefined,
    });
  }
  for (const assignment of response.assignments?.items ?? []) {
    hits.push({
      type: 'assignment',
      id: assignment.id,
      title: assignment.name ?? '',
      excerpt: (assignment.kinds ?? []).join(', '),
      meta: '',
      recency: assignment.updated ?? assignment.created ?? '',
    });
  }
  for (const record of response.records?.items ?? []) {
    const details =
      record.details == null
        ? ''
        : typeof record.details === 'string'
          ? record.details
          : JSON.stringify(record.details);
    hits.push({
      type: 'record',
      id: record.id,
      title: record.event ?? '',
      excerpt: details.slice(0, 220),
      meta: '',
      recency: record.occurred ?? '',
    });
  }

  return hits;
}

/** Keep only hits of the given types (an empty set matches nothing). */
export function filterByType(hits: SearchHit[], types: Set<SearchType>): SearchHit[] {
  return hits.filter((hit) => types.has(hit.type));
}

/** Newest first by recency; ties broken by title for stable ordering. */
export function sortByRecency(hits: SearchHit[]): SearchHit[] {
  return [...hits].sort((a, b) => {
    const at = Date.parse(a.recency) || 0;
    const bt = Date.parse(b.recency) || 0;
    if (bt !== at) {
      return bt - at;
    }
    return a.title.localeCompare(b.title);
  });
}
