import { describe, it, expect } from 'vitest';
import { isAuthError, getErrorMessage } from './errors';

describe('isAuthError', () => {
  it.each(['401 Unauthorized', '403 Forbidden', 'Unauthorized', 'Forbidden'])(
    'detects auth failure: %s',
    (msg) => {
      expect(isAuthError(new Error(msg))).toBe(true);
      expect(isAuthError(msg)).toBe(true);
    },
  );

  it('does not flag unrelated failures', () => {
    expect(isAuthError(new Error('Request failed'))).toBe(false);
    expect(isAuthError('boom')).toBe(false);
  });

  it('detects auth failure by HTTP status (ApiError shape)', () => {
    // The status is the reliable signal even when the message text is opaque.
    expect(isAuthError({ message: 'Invalid credentials', status: 401 })).toBe(true);
    expect(isAuthError({ message: 'Invalid credentials', status: 403 })).toBe(true);
    expect(isAuthError({ message: 'Request failed', status: 500 })).toBe(false);
  });
});

describe('getErrorMessage', () => {
  it('masks auth failures to a generic message', () => {
    expect(getErrorMessage(new Error('401 Unauthorized'))).toBe(
      'Incorrect username or password. Please try again.',
    );
    expect(getErrorMessage(new Error('403 Forbidden'))).toBe(
      'Incorrect username or password. Please try again.',
    );
  });

  it('masks auth failures by status even when the message is opaque', () => {
    expect(getErrorMessage({ message: 'Invalid credentials', status: 401 })).toBe(
      'Incorrect username or password. Please try again.',
    );
  });

  it('maps network failures to a connection message', () => {
    expect(getErrorMessage(new Error('Failed to fetch'))).toContain('connect to the server');
    expect(getErrorMessage(new Error('network error'))).toContain('connect to the server');
  });

  it('returns the error text for other failures', () => {
    expect(getErrorMessage(new Error('Something went wrong'))).toBe('Something went wrong');
  });

  it('returns the fallback when the error carries no text', () => {
    expect(getErrorMessage(new Error(''), 'Custom fallback')).toBe('Custom fallback');
    expect(getErrorMessage(null, 'Custom fallback')).toBe('Custom fallback');
  });

  it('returns a generic message when there is no text and no fallback', () => {
    expect(getErrorMessage(new Error(''))).toBe('An unexpected error occurred. Please try again.');
  });
});
