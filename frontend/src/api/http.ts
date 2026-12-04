// Shared HTTP layer for the study platform API.
//
// All resource modules (auth, subjects, posts, occasion, media) route through
// `request()` and `upload()` so header construction (token) and
// error normalization are defined once. Errors are thrown as `ApiError` (an
// `Error` carrying the numeric HTTP `status`) and each screen owns how it
// displays them — there is no global error side-channel.
//
// - `request<T>(url, options)` — JSON request. Sets `Content-Type: application/json`
//   only when a body is present (and the caller hasn't set its own).
// - `upload<T>(url, formData, options?)` — multipart upload. Does NOT set
//   `Content-Type` so the browser fills in the boundary automatically.

import { getToken } from './session';

/**
 * Relative base for all API calls. The app always runs behind a proxy that maps
 * `/api` (and `/uploads`) to the backend (Vite dev proxy in dev, Nginx in prod),
 * so no absolute origin is needed at runtime.
 */
const API_BASE = '/api';

/** Build the common auth headers from the central session store. */
function buildAuthHeaders(extra?: Record<string, string>): Record<string, string> {
  const headers: Record<string, string> = { ...(extra ?? {}) };

  const token = getToken();
  if (token) headers['Authorization'] = `Bearer ${token}`;

  return headers;
}

/**
 * A failed API request. Extends `Error` with the numeric HTTP status so
 * consumers (notably `utils/errors.ts`) can classify failures — e.g. masking
 * 401/403 auth failures — by status code rather than by sniffing message text.
 */
export class ApiError extends Error {
  /** The HTTP status code of the failed response (e.g. 401, 403, 500). */
  readonly status: number;
  constructor(message: string, status: number) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

/**
 * Normalize a failed response into a thrown `ApiError` with a clean message.
 *
 * The message is taken from the JSON body (`message` field) when present;
 * otherwise we fall back to a generic phrase. Callers surface this via
 * `utils/errors.ts → getErrorMessage`, which owns the user-facing wording.
 */
async function toError(response: Response): Promise<never> {
  const errorData = await response.json().catch(() => ({}) as { message?: string });
  throw new ApiError(
    errorData.message || `Request failed: ${response.statusText}`,
    response.status,
  );
}

/**
 * Read a successful response body. `204 No Content` / endpoints with no body
 * resolve to `undefined`; otherwise the body is parsed as JSON.
 */
async function parseJsonResponse<T>(response: Response): Promise<T> {
  const text = await response.text();
  if (!text) return undefined as unknown as T;
  return JSON.parse(text) as T;
}

/**
 * Perform a JSON request. A `Content-Type: application/json` header is added
 * only when a request body is present; a caller-supplied `Content-Type`
 * (e.g. for `FormData` or a custom type) always takes precedence.
 */
export async function request<T>(url: string, options: RequestInit = {}): Promise<T> {
  const callerHeaders =
    options.headers && typeof options.headers === 'object' && !Array.isArray(options.headers)
      ? (options.headers as Record<string, string>)
      : undefined;

  // Only set Content-Type: application/json when a body is present; GET/HEAD
  // requests with no body must not carry a JSON content type.
  const hasBody = options.body !== undefined;
  const base: Record<string, string> = hasBody ? { 'Content-Type': 'application/json' } : {};

  const headers = buildAuthHeaders({ ...base, ...callerHeaders });

  const response = await fetch(`${API_BASE}${url}`, { ...options, headers });

  if (!response.ok) {
    return toError(response);
  }

  return parseJsonResponse<T>(response);
}

/**
 * A GET that resolves `undefined` when the response is a 404 — the app's
 * "fetch-by-id" contract: a missing entity is a state, not a failure. Any
 * other failure throws `ApiError` as usual.
 *
 * The per-domain `get*ById` methods are built on this so the 404 handling
 * lives here once instead of being copy-pasted into every module.
 */
export async function requestOptional<T>(url: string): Promise<T | undefined> {
  try {
    return await request<T>(url);
  } catch (err) {
    if (err instanceof ApiError && err.status === 404) return undefined;
    throw err;
  }
}

/**
 * Perform a multipart upload. Does NOT set `Content-Type` so the browser
 * supplies the `multipart/form-data` boundary.
 */
export async function upload<T>(
  url: string,
  formData: FormData,
  options: RequestInit = {},
): Promise<T> {
  const headers = buildAuthHeaders();
  const response = await fetch(`${API_BASE}${url}`, {
    ...options,
    method: options.method ?? 'POST',
    headers,
    body: formData,
  });

  if (!response.ok) {
    return toError(response);
  }

  return parseJsonResponse<T>(response);
}
