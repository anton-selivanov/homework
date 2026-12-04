// Subjects domain: CRUD for course/subject records.
import type { Subject } from '../types';
import { request, requestOptional } from './http';

export const subjects = {
  /**
   * GET /subject — list all subjects.
   * @returns the full list of subjects.
   */
  getSubjects: (): Promise<Subject[]> => request<Subject[]>('/subject'),

  /**
   * GET /subject/:id — fetch a single subject.
   * Resolves `undefined` when the subject does not exist (404); throws
   * `ApiError` for any other failure (same "fetch-by-id" contract as the other
   * modules — see `api/README.md`).
   * @param id the subject id.
   * @returns the matching subject, or `undefined` if it does not exist.
   */
  getSubjectById: (id: string): Promise<Subject | undefined> =>
    requestOptional<Subject>(`/subject/${id}`),

  /**
   * POST /subject — create a new subject (EDITOR+).
   * @param name the subject name.
   * @param description an optional description.
   * @param color an optional color (the backend requires one to save).
   * @param parent mark as a parent subject (hidden from kids); parents/ADMINs only.
   * @returns the created subject.
   */
  createSubject: (
    name: string,
    description?: string,
    color?: string,
    parent?: boolean,
  ): Promise<Subject> =>
    request<Subject>('/subject', {
      method: 'POST',
      body: JSON.stringify({ name, description, color, parent }),
    }),

  /**
   * PUT /subject/:id — update an existing subject (EDITOR+).
   * @param id the subject id.
   * @param name the new name.
   * @param description the new description; `undefined` leaves it unchanged.
   * @param color the new color; `undefined` leaves it unchanged.
   * @param parent the parent-subject flag; `undefined` leaves it unchanged.
   * @returns the updated subject.
   */
  updateSubject: (
    id: string,
    name?: string,
    description?: string,
    color?: string,
    parent?: boolean,
  ): Promise<Subject> =>
    request<Subject>(`/subject/${id}`, {
      method: 'PUT',
      body: JSON.stringify({ name, description, color, parent }),
    }),

  /**
   * DELETE /subject/:id — delete a subject (EDITOR+).
   * @param id the subject id.
   */
  deleteSubject: (id: string): Promise<void> =>
    request<void>(`/subject/${id}`, { method: 'DELETE' }),
};
