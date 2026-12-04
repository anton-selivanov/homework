// Quizzes (question banks) + the quiz-on-errand link.
//
// Routes through the shared `request()` helper (api/http) so the JWT is
// attached and failures surface as `ApiError` (each screen owns displaying them).
import { request, requestOptional } from './http';
import type {
  Quiz,
  Question,
  QuizCreatePayload,
  QuizUpdatePayload,
  QuestionCreatePayload,
  QuestionUpdatePayload,
  QuestionTake,
  QuizAnswerPayload,
  QuizLinkPayload,
} from '../types';

export const quiz = {
  // -- quizzes -------------------------------------------------------------

  /** GET /quiz — list all quizzes with their question counts. */
  getQuizzes: (): Promise<Quiz[]> => request<Quiz[]>('/quiz'),

  /** GET /quiz/:id — fetch a single quiz; `undefined` on 404. */
  getQuiz: (id: string): Promise<Quiz | undefined> => requestOptional<Quiz>(`/quiz/${id}`),

  /** POST /quiz — create a new quiz. */
  createQuiz: (payload: QuizCreatePayload): Promise<Quiz> =>
    request<Quiz>('/quiz', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  /** PUT /quiz/:id — update a quiz's title/subject (partial). */
  updateQuiz: (id: string, payload: QuizUpdatePayload): Promise<Quiz> =>
    request<Quiz>(`/quiz/${id}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),

  /** DELETE /quiz/:id — delete a quiz (400 if still linked to an errand). */
  deleteQuiz: (id: string): Promise<void> => request<void>(`/quiz/${id}`, { method: 'DELETE' }),

  // -- questions -----------------------------------------------------------

  /** GET /quiz/:quizId/questions — list a quiz's questions. */
  getQuestions: (quizId: string): Promise<Question[]> =>
    request<Question[]>(`/quiz/${quizId}/questions`),

  /** POST /quiz/:quizId/questions — add a question to a quiz. */
  createQuestion: (quizId: string, payload: QuestionCreatePayload): Promise<Question> =>
    request<Question>(`/quiz/${quizId}/questions`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  /** DELETE /quiz/question/:questionId — remove a question from its quiz. */
  deleteQuestion: (questionId: string): Promise<void> =>
    request<void>(`/quiz/question/${questionId}`, { method: 'DELETE' }),

  /** PUT /quiz/question/:questionId — update a question (partial). */
  updateQuestion: (questionId: string, payload: QuestionUpdatePayload): Promise<Question> =>
    request<Question>(`/quiz/question/${questionId}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),

  // -- quiz on errand ------------------------------------------------------

  /** PUT /errand/:id/quiz — link (or re-point) a quiz to a QUIZ errand. */
  linkQuiz: (errandId: string, payload: QuizLinkPayload): Promise<void> =>
    request<void>(`/errand/${errandId}/quiz`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),

  /** GET /errand/:id/quiz/questions — the sanitized questions to take (no answer key). */
  takeQuestions: (errandId: string): Promise<QuestionTake[]> =>
    request<QuestionTake[]>(`/errand/${errandId}/quiz/questions`),

  /** POST /errand/:id/quiz/submit — submit the answers; the server scores them. */
  submitQuiz: (errandId: string, answers: QuizAnswerPayload[]): Promise<void> =>
    request<void>(`/errand/${errandId}/quiz/submit`, {
      method: 'POST',
      body: JSON.stringify({ answers }),
    }),
};
