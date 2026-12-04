/**
 * Centralized error-message helpers.
 *
 * `getErrorMessage` returns a human-friendly message for any thrown value.
 * Auth-related failures (401/403) are mapped to a generic
 * "Incorrect username or password" to avoid leaking details.
 */

/**
 * Return the numeric HTTP status if the thrown value carries one (e.g. the
 * `ApiError` thrown by `api/http.ts`), else `null`. Duck-typed so this util
 * stays free of any `api/` import (no layering inversion, no import cycle).
 */
function httpStatusOf(error: unknown): number | null {
  if (error && typeof error === 'object' && 'status' in error) {
    const status = (error as { status: unknown }).status;
    if (typeof status === 'number' && Number.isInteger(status)) return status;
  }
  return null;
}

/**
 * Returns true when the error looks like an auth failure (401 / 403).
 *
 * Classified by HTTP status when available (the reliable signal — see
 * `ApiError`), falling back to the message text for plain-string failures.
 */
export function isAuthError(error: unknown): boolean {
  const status = httpStatusOf(error);
  if (status === 401 || status === 403) return true;

  const msg =
    typeof error === 'string'
      ? error
      : error instanceof Error
        ? error.message
        : String(error ?? '');

  return (
    msg.includes('401') ||
    msg.includes('403') ||
    msg.includes('Forbidden') ||
    msg.includes('Unauthorized')
  );
}

/**
 * Returns a user-friendly message for any thrown value.
 *
 * @param error    The thrown value (Error, string, or unknown).
 * @param fallback Optional message used when `error` carries no usable text.
 */
export function getErrorMessage(error: unknown, fallback?: string): string {
  const msg =
    error instanceof Error
      ? error.message
      : typeof error === 'string'
        ? error
        : String(error ?? '');

  if (isAuthError(error)) {
    return 'Incorrect username or password. Please try again.';
  }
  if (msg.includes('network') || msg.includes('fetch') || msg.includes('Failed to fetch')) {
    return 'Unable to connect to the server. Please check your internet connection and try again.';
  }
  if (msg.length > 0) {
    return msg;
  }
  return fallback ?? 'An unexpected error occurred. Please try again.';
}

/**
 * Build the error thrown when one or more media uploads fail. Single source of
 * truth for the message so the wording stays identical whether the failure is
 * detected in the service layer (`rewriteMediaReferences`) or the upload hook
 * (`useMediaUpload`).
 */
export function failedMediaError(names: string[]): Error {
  return new Error(`Some media failed to upload: ${names.join(', ')}. Please try again.`);
}
