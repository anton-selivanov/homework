// Seed domain: the admin seeder surface — list / run / drop / import / export / delete
// the individual seeders (seed packages). All ADMIN only.

import type { SeedActive, SeedMembers, SeedPackageSummary, SeedResult } from '../types';
import { getToken } from './session';
import { request } from './http';

const API_BASE = '/api';

/** The entity kinds the detail-page 🌱 toggle can capture into a seeder. */
export type SeederKind = 'post' | 'subject' | 'occasion' | 'quiz' | 'errand' | 'user';

export const seed = {
  /** List the available seeders. ADMIN only. */
  listPackages: (): Promise<SeedPackageSummary[]> =>
    request<SeedPackageSummary[]>('/seed/packages'),
  /** The admin's active editable seeder (null id when none). ADMIN only. */
  getActive: (): Promise<SeedActive> => request<SeedActive>('/seed/active'),
  /** Set (or clear, with a null id) the admin's active editable seeder. ADMIN only. */
  setActive: (id: string | null): Promise<SeedActive> =>
    request<SeedActive>('/seed/active', { method: 'PUT', body: JSON.stringify({ id }) }),
  /** Create a fresh empty seeder (private by default). ADMIN only. */
  createPackage: (name?: string, scope?: 'public' | 'private'): Promise<Record<string, unknown>> =>
    request<Record<string, unknown>>('/seed/packages/new', {
      method: 'POST',
      body: JSON.stringify({ name, scope }),
    }),
  /** Move a seeder between its scopes (public ↔ private). ADMIN only. */
  movePackage: (id: string, scope: 'public' | 'private'): Promise<Record<string, unknown>> =>
    request<Record<string, unknown>>(`/seed/packages/${encodeURIComponent(id)}/scope`, {
      method: 'PUT',
      body: JSON.stringify({ scope }),
    }),
  /** Copy a seeder (a new one, `<id>-copy` / `"<name> copy"`). ADMIN only. */
  copyPackage: (id: string): Promise<Record<string, unknown>> =>
    request<Record<string, unknown>>(`/seed/packages/${encodeURIComponent(id)}/copy`, {
      method: 'POST',
    }),
  /** Rename a seeder's visible name (its id is unchanged). ADMIN only. */
  renamePackage: (id: string, name: string): Promise<Record<string, unknown>> =>
    request<Record<string, unknown>>(`/seed/packages/${encodeURIComponent(id)}/rename`, {
      method: 'PUT',
      body: JSON.stringify({ name }),
    }),
  /** Toggle one entity in (add=true) / out (add=false) of a seeder. ADMIN only.
   *  `idKey` addresses the live entity (for add/capture); `nameKey` the stored seed row (for
   *  remove + the membership check) — the seed stores entities by their name / title. */
  toggle: (
    id: string,
    kind: SeederKind,
    idKey: string,
    nameKey: string,
    add: boolean,
  ): Promise<Record<string, unknown>> =>
    request<Record<string, unknown>>(`/seed/packages/${encodeURIComponent(id)}/toggle`, {
      method: 'POST',
      body: JSON.stringify({ kind, id: idKey, name: nameKey, add }),
    }),
  /** A seeder's captured members (per-kind keys). ADMIN only. */
  members: (id: string): Promise<SeedMembers> =>
    request<SeedMembers>(`/seed/packages/${encodeURIComponent(id)}/members`),
  /** Read one seeder (its full JSON). ADMIN only. */
  getPackage: (id: string): Promise<Record<string, unknown>> =>
    request<Record<string, unknown>>(`/seed/packages/${encodeURIComponent(id)}`),
  /**
   * Export one seeder as a downloadable blob — a `.zip` (package.json + media files) for a
   * media package, a `.json` otherwise. Returns the blob + the server's suggested filename.
   * ADMIN only.
   */
  exportPackage: async (id: string): Promise<{ blob: Blob; filename: string }> => {
    const token = getToken();
    const response = await fetch(`${API_BASE}/seed/packages/${encodeURIComponent(id)}/export`, {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
    });
    if (!response.ok) {
      const err = (await response.json().catch(() => ({}))) as { message?: string };
      throw new Error(err.message || `Failed to export '${id}'`);
    }
    const blob = await response.blob();
    const disposition = response.headers.get('Content-Disposition') || '';
    const match = disposition.match(/filename="?([^";]+)"?$/);
    return { blob, filename: match ? match[1] : `${id}.json` };
  },
  /** Apply one seeder (idempotent). ADMIN only. */
  runPackage: (id: string): Promise<SeedResult> =>
    request<SeedResult>(`/seed/packages/${encodeURIComponent(id)}/run`, { method: 'POST' }),
  /** Remove one seeder's content (idempotent). ADMIN only. */
  dropPackage: (id: string): Promise<SeedResult> =>
    request<SeedResult>(`/seed/packages/${encodeURIComponent(id)}/drop`, { method: 'POST' }),
  /**
   * Create / replace a seeder from a raw file — a `.zip` archive (its package.json + media
   * files) or a `.json` body. The backend detects which. ADMIN only.
   */
  importPackage: async (
    file: File,
    scope?: 'public' | 'private',
  ): Promise<Record<string, unknown>> => {
    const token = getToken();
    const bytes = await file.arrayBuffer();
    const qs = scope ? `?scope=${encodeURIComponent(scope)}` : '';
    const response = await fetch(`${API_BASE}/seed/packages/import${qs}`, {
      method: 'POST',
      headers: {
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        'Content-Type': file.type || 'application/octet-stream',
      },
      body: bytes,
    });
    if (!response.ok) {
      const err = (await response.json().catch(() => ({}))) as { message?: string };
      throw new Error(err.message || 'Failed to import the seeder');
    }
    const text = await response.text();
    return text ? (JSON.parse(text) as Record<string, unknown>) : {};
  },
  /** Delete a seeder. ADMIN only. */
  deletePackage: (id: string): Promise<void> =>
    request<void>(`/seed/packages/${encodeURIComponent(id)}`, { method: 'DELETE' }),
};
