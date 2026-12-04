// Assignment rows → the legacy errand shape the list page renders (refactor plan
// step 5.3, slice 5 — the errand list). The 5-table read API returns raw ticket rows
// (uuid id + per-kind `specs`); the page still renders the legacy `Errand` shape and
// still navigates/deletes by the legacy ids (the write path travels the legacy
// endpoints), so this narrows the raw sections and re-binds the ids through the
// `legacyId` bridge the backend resolves from the ticket's `references.base` (via
// `product_id_map`).
//
// Slice 6 adds the **detail** bridge on top of the same row set: `toErrandDetail`
// (the `ErrandDetailSources` → `Errand` adapter) carries the payloads the list
// deferred — the SIMPLE checklist (the `?kind=task` products + the newest `state`
// record's `answers`), the QUIZ summary (the linked bank + the `score`/`total`
// facts) and the HABIT state (the tick records) — the `record` rows providing
// every mutable payload, per P6.
//
// Reads are deliberately tolerant (D22 — the same rule as `productMapping`): a
// missing or malformed section degrades to the legacy null/empty value instead of
// failing the whole list. The narrowing rules the two adapters share (the id
// bridge, the D22-tolerant `spec*` section accessors, the subject lookup and the
// staff-name lookup) live in `rowBridge.ts` — the single home for them.
import type {
  Assignment,
  Errand,
  ErrandHabit,
  ErrandKind,
  ErrandQuiz,
  ErrandTask,
  Product,
  RecordRow,
  UserRef,
} from '../../types';
import { localDateStr } from '../timezone';
import {
  bridgeId,
  specArray,
  specBoolean,
  specNumber,
  specObject,
  specString,
  staffName,
  subjectsById,
} from './rowBridge';

/** The 5-table obligation kind → the legacy errand kind it came from (D10). */
const KIND_TO_ERRAND: Record<string, ErrandKind> = {
  'task-do': 'SIMPLE',
  'quiz-take': 'QUIZ',
  habit: 'HABIT',
};

/**
 * Assignment rows → the errand list's `Errand` shape:
 * `title` ← `name`, the kind ← the row's first known obligation kind (an unknown or
 * missing kinds list degrades to SIMPLE — the legacy default), `dueAt` / recurrence ←
 * `specs` (`{due, recurrence:{rrule}}`), `archivedAt` ← `specs.archivedAt` (the
 * archive shape slice 5 decided: mutable state in a `specs` field the kind declares —
 * the mirror stamps it from the legacy instance row while the archive write stays
 * legacy), `id` ← the `legacyId` bridge (a row without a legacy source degrades to
 * `0` — it cannot be navigated or deleted while writes are legacy), `ownerId` /
 * `assigneeId` ← `authors`/`assignee` with the names from the staff list, and
 * `description` / the subject badge ← the errand's post base product (the `?kind=post`
 * row whose `legacyId` is the errand id) resolved against the `?kind=subject` rows.
 *
 * The list-only gap: `progress` / `tasks` / `quiz` / `habit` stay empty (the card
 * hides its progress row while the value is absent) — those payloads live on the
 * still-legacy detail read until its own slice.
 * @param assignments the `GET /api/assignment` rows.
 * @param postRows the `?kind=post` product rows (the errands' post bases — description + subject).
 * @param subjectRows the `?kind=subject` product rows the subject badge resolves against.
 * @param staff the staff list (GET /api/user) the owner/assignee names resolve against.
 */
export function toErrands(
  assignments: Assignment[],
  postRows: Product[],
  subjectRows: Product[],
  staff: UserRef[],
): Errand[] {
  const postByLegacy = new Map<string, Product>();
  for (const row of postRows) {
    if (row.legacyId != null) postByLegacy.set(row.legacyId, row);
  }
  const subjectById = subjectsById(subjectRows);
  return assignments.map((row) => errandFor(row, postByLegacy, subjectById, staff));
}

/** One assignment row → the `Errand` shape (the per-row half of {@link toErrands}). */
function errandFor(
  row: Assignment,
  postByLegacy: Map<string, Product>,
  subjectById: Map<string, Product>,
  staff: UserRef[],
): Errand {
  // The errand's post base product (its legacy id is the errand id) carries the
  // description and the subject filing.
  const post = row.legacyId != null ? postByLegacy.get(row.legacyId) : undefined;
  const subject = post?.subjects?.[0] ? subjectById.get(post.subjects[0]) : undefined;
  const ownerId = row.authors?.[0];
  return {
    id: bridgeId(row),
    title: row.name ?? '',
    description: typeof post?.body === 'string' ? post.body : '',
    kind: kindOf(row),
    ownerId,
    ownerName: staffName(staff, ownerId),
    assigneeId: row.assignee,
    assigneeName: staffName(staff, row.assignee),
    subjectId: subject?.legacyId ?? undefined,
    subjectName: subject?.name ?? undefined,
    dueAt: specString(row.specs, 'due'),
    isRecurring: specObject(row.specs, 'recurrence') != null,
    recurrenceRule: specString(specObject(row.specs, 'recurrence'), 'rrule'),
    archivedAt: specString(row.specs, 'archivedAt'),
    createdAt: row.created,
    updatedAt: row.updated,
    tasks: [],
  };
}

/** The row's first known obligation kind; SIMPLE (the legacy default) when none maps. */
function kindOf(row: Assignment): ErrandKind {
  for (const kind of row.kinds ?? []) {
    const mapped = KIND_TO_ERRAND[kind];
    if (mapped) return mapped;
  }
  return 'SIMPLE';
}

// ---------------------------------------------------------------------------
// Slice 6 — the errand detail read (assignment + product + record tables)
// ---------------------------------------------------------------------------

/**
 * The 5-table read surface the errand detail page composes (refactor plan step 5.3,
 * slice 6) — one read per source, all staff-only, all via the read API:
 *
 * - `assignment` — the ticket row (GET /assignment/legacy/:id; structure + the `legacyId`
 *   bridge + the `{due, recurrence, shuffle, archivedAt}` specs).
 * - `postRows` — the `?kind=post` products: the errand's post base (description + subject)
 *   and the auto-report posts (their body carries the `<!-- errand-report:<id> -->` marker).
 * - `subjectRows` — the `?kind=subject` products the subject badge resolves against.
 * - `taskRows` — the `?kind=task` products: the SIMPLE checklist items (structure in
 *   product; the done/proof state stays in the records, P6).
 * - `quizRows` — the `?kind=quiz` products: the linked quiz bank (`references.members`
 *   is the question count).
 * - `records` — the ticket's autofacts (GET /record?assignment=…): the checklist's
 *   done/proof states (`state` records), the quiz takes (`submission`/`score` records),
 *   and the habit ticks (`completion` records).
 * - `staff` — the GET /user list the owner/assignee names resolve against.
 */
export interface ErrandDetailSources {
  assignment: Assignment;
  postRows: Product[];
  subjectRows: Product[];
  taskRows: Product[];
  quizRows: Product[];
  staff: UserRef[];
  records: RecordRow[];
}

/**
 * The 5-table detail sources → the legacy `Errand` shape the detail page renders (the
 * re-point of the legacy `GET /api/errand/:id` read). The page still navigates, edits
 * and deletes by the legacy ids (the write path travels the legacy endpoints), so the
 * ids here are re-bound through the `legacyId` bridge — the tasks keep their legacy
 * `id` (the write hooks call the legacy task endpoints by it), the quiz keeps its
 * legacy `quizId`, and the habit's `proofPostId` is the legacy post id the records carry.
 *
 * Reads are deliberately tolerant (D22): a missing or malformed section degrades to
 * the legacy null/empty value instead of failing the whole page.
 */
export function toErrandDetail(sources: ErrandDetailSources): Errand {
  const { assignment } = sources;
  const kind = kindOf(assignment);
  const legacyId = bridgeId(assignment);

  // The errand's post base product (its legacy id is the errand id) carries the
  // description and the subject filing — the same rule as the list (slice 5).
  const base = legacyId != null ? sources.postRows.find((p) => p.legacyId === legacyId) : undefined;
  const subject = base?.subjects?.[0]
    ? subjectById(sources.subjectRows, base.subjects[0])
    : undefined;

  const tasks = kind === 'SIMPLE' ? simpleTasks(sources, base) : [];
  const quiz =
    kind === 'QUIZ' ? quizSummary(sources, specBoolean(assignment.specs, 'shuffle')) : undefined;
  const habit = kind === 'HABIT' ? habitState(sources.records) : undefined;
  const ownerId = assignment.authors?.[0];

  return {
    id: legacyId,
    title: assignment.name ?? '',
    description: typeof base?.body === 'string' ? base.body : '',
    kind,
    ownerId,
    ownerName: staffName(sources.staff, ownerId),
    assigneeId: assignment.assignee,
    assigneeName: staffName(sources.staff, assignment.assignee),
    subjectId: subject?.legacyId ?? undefined,
    subjectName: subject?.name ?? undefined,
    dueAt: specString(assignment.specs, 'due'),
    isRecurring: specObject(assignment.specs, 'recurrence') != null,
    recurrenceRule: specString(specObject(assignment.specs, 'recurrence'), 'rrule'),
    archivedAt: specString(assignment.specs, 'archivedAt'),
    createdAt: assignment.created,
    updatedAt: assignment.updated,
    reportPostId: reportPostIdFor(sources.postRows, legacyId),
    progress: progressFor(kind, tasks, quiz, habit),
    tasks,
    quiz,
    habit,
  };
}

/** The `?kind=subject` row for a product id (undefined when absent). */
function subjectById(subjectRows: Product[], id: string): Product | undefined {
  return subjectRows.find((s) => s.id === id);
}

/**
 * The SIMPLE checklist (the `?kind=task` products whose base link names the errand's
 * post base), ordered by their `specs.order`. The per-task done/proof state comes from
 * the newest `state` record's `answers` array (P6 — state in record); a task with no
 * state entry degrades to not-done (the legacy default).
 */
function simpleTasks(sources: ErrandDetailSources, base: Product | undefined): ErrandTask[] {
  const stateByTask = latestTaskStates(sources.records);
  return sources.taskRows
    .filter((t) => (base ? referencesContain(t.references, base.id) : t.legacyId != null))
    .map((t) => {
      const state = t.legacyId != null ? stateByTask.get(t.legacyId) : undefined;
      return {
        id: t.legacyId ?? t.id,
        orderNumber: specNumber(t.specs, 'order'),
        text: t.name ?? '',
        done: state?.done ?? false,
        weight: specNumber(t.specs, 'weight'),
        proofId: state?.proofId,
      };
    })
    .sort(
      (a, b) =>
        (a.orderNumber ?? Number.MAX_SAFE_INTEGER) - (b.orderNumber ?? Number.MAX_SAFE_INTEGER),
    );
}

/** One task-state entry of a `state` record's `details.answers` array. */
interface TaskStateEntry {
  id?: unknown;
  done?: unknown;
  proofId?: unknown;
}

/**
 * The checklist's current done/proof states: the newest `state` record (most recent
 * `occurred`) whose `details.answers` is an array of task-state entries — keyed by the
 * legacy task id (the bridge id the legacy write path still addresses by). A record
 * with a missing or malformed `answers` is skipped, never fatal (D22).
 */
function latestTaskStates(records: RecordRow[]): Map<string, { done: boolean; proofId?: string }> {
  const ordered = [...records].sort((a, b) => (a.occurred < b.occurred ? 1 : -1));
  let entries: unknown[] | undefined;
  for (const r of ordered) {
    const answers = specArray(r.details, 'answers');
    if (answers) {
      entries = answers;
      break;
    }
  }
  const out = new Map<string, { done: boolean; proofId?: string }>();
  if (!entries) return out;
  for (const raw of entries) {
    const entry = (raw ?? {}) as TaskStateEntry;
    if (typeof entry.id !== 'string') continue;
    out.set(entry.id, {
      done: entry.done === true,
      proofId: typeof entry.proofId === 'string' ? entry.proofId : undefined,
    });
  }
  return out;
}

/** Whether a product's `references` (a JSON array, or an object of edge lists) names the id. */
function referencesContain(references: unknown, id: string): boolean {
  if (Array.isArray(references)) return references.some((v) => v === id);
  if (references && typeof references === 'object') {
    return Object.values(references).some((v) =>
      Array.isArray(v) ? v.some((x) => x === id) : false,
    );
  }
  return false;
}

/**
 * The QUIZ summary: the linked quiz bank (the assignment's `references.quiz` product),
 * the question count from the quiz's `references.members`, the shuffle flag from the
 * assignment's specs, and the submission history — the records carrying a `score` +
 * `total` fact (the quiz takes the recorders write). Absent sections degrade to the
 * legacy nulls (D22).
 */
function quizSummary(
  sources: ErrandDetailSources,
  shuffle: boolean | undefined,
): ErrandQuiz | undefined {
  const quizProductId = assignmentQuizRef(sources.assignment);
  const quiz = quizProductId ? sources.quizRows.find((q) => q.id === quizProductId) : undefined;
  if (!quiz) return undefined;

  const submissions = sources.records
    .map((r) => {
      const score = specNumber(r.details, 'score');
      const total = specNumber(r.details, 'total');
      return score != null && total != null ? { score, total, occurred: r.occurred } : null;
    })
    .filter((s): s is { score: number; total: number; occurred: string } => s !== null)
    .sort((a, b) => (a.occurred < b.occurred ? 1 : -1));

  const last = submissions[0];
  const members = specArray(quiz.references, 'members') ?? [];
  return {
    quizId: quiz.legacyId ?? quiz.id,
    quizTitle: quiz.name ?? undefined,
    questionCount: members.length,
    shuffle: shuffle === true ? true : undefined,
    submissionCount: submissions.length,
    lastSubmission: last
      ? {
          // The record row is a 5-table UUID; the UI only renders the score /
          // total, so the id degrades to an empty string.
          id: '',
          submittedAt: last.occurred,
          totalCount: last.total,
          score: last.score,
        }
      : null,
  };
}

/** The quiz product id the assignment references (`references.quiz[0]`), or undefined. */
function assignmentQuizRef(assignment: Assignment): string | undefined {
  const refs = (assignment.references ?? {}) as { quiz?: unknown };
  if (Array.isArray(refs.quiz) && typeof refs.quiz[0] === 'string') return refs.quiz[0];
  return undefined;
}

/**
 * The HABIT state derived from the ticket's tick records (the `completion` records the
 * recorder writes, plus the legacy `state` copies the boot mirror made for earlier
 * ticks): `currentStreak` is the newest tick's recorded `details.streak` (the recorder
 * derives it from records, not a counter), `longestStreak` the longest consecutive-day
 * run of the distinct tick days (UTC — the recorder's own rule), `doneToday` /
 * `proofPostId` from the newest tick. No ticks degrades to the legacy `null` habit.
 */
function habitState(records: RecordRow[]): ErrandHabit | undefined {
  const ticks = records
    .filter((r) => r.event === 'completion' || r.event === 'state')
    .sort((a, b) => (a.occurred < b.occurred ? 1 : -1));
  if (ticks.length === 0) return undefined;

  const days = new Set(ticks.map((t) => t.occurred.slice(0, 10)));
  const today = localDateStr();
  const newest = ticks[0];

  return {
    currentStreak: specNumber(newest.details, 'streak') ?? 1,
    longestStreak: longestRun(days),
    lastCompletedAt: newest.occurred.slice(0, 10),
    doneToday: days.has(today),
    proofPostId: specString(newest.details, 'proofPostId'),
  };
}

/** The longest consecutive-day run over a set of ISO dates (0 for an empty set). */
function longestRun(days: Set<string>): number {
  if (days.size === 0) return 0;
  const sorted = [...days].sort();
  let longest = 1;
  let run = 1;
  for (let i = 1; i < sorted.length; i += 1) {
    const gap =
      new Date(`${sorted[i]}T00:00:00Z`).getTime() -
      new Date(`${sorted[i - 1]}T00:00:00Z`).getTime();
    run = gap === 24 * 60 * 60 * 1000 ? run + 1 : 1;
    longest = Math.max(longest, run);
  }
  return longest;
}

/**
 * The progress bar's value — the legacy rules (the backend's `TaskProgress`):
 * SIMPLE = the weighted done fraction (a missing or non-positive weight counts as 1),
 * QUIZ = the last submission's score, HABIT = 1 when done today, 0 otherwise.
 */
function progressFor(
  kind: ErrandKind,
  tasks: ErrandTask[],
  quiz: ErrandQuiz | undefined,
  habit: ErrandHabit | undefined,
): number {
  if (kind === 'QUIZ') {
    return quiz?.lastSubmission?.score ?? 0;
  }
  if (kind === 'HABIT') {
    return habit?.doneToday === true ? 1 : 0;
  }
  if (tasks.length === 0) return 0;
  const weightOf = (w?: number) => (w != null && w > 0 ? w : 1);
  const total = tasks.reduce((sum, t) => sum + weightOf(t.weight), 0);
  const done = tasks.filter((t) => t.done).reduce((sum, t) => sum + weightOf(t.weight), 0);
  return total === 0 ? 0 : done / total;
}

/**
 * The newest auto-report post id for the errand: the post product whose body carries
 * the invisible machine marker `<!-- errand-report:<errandId> -->` (the same marker the
 * backend's awareness index scans for), newest first by `created`.
 */
function reportPostIdFor(postRows: Product[], errandId: string): string | undefined {
  if (!errandId) return undefined;
  const marker = /^\s*<!--\s*errand-report:([\w-]+)\s*-->/;
  let latest: Product | undefined;
  for (const row of postRows) {
    if (typeof row.body !== 'string') continue;
    const match = marker.exec(row.body);
    if (!match || match[1] !== errandId) continue;
    if (!latest || row.created > latest.created) latest = row;
  }
  return latest?.legacyId ?? undefined;
}
