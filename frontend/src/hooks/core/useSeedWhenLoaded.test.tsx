// @vitest-environment happy-dom
/**
 * Tests for `useSeedWhenLoaded` — the "seed form state exactly once when an
 * async-loaded source first appears" helper.
 */
import { describe, it, expect, vi } from 'vitest';
import { renderHook } from '@testing-library/react';
import { useSeedWhenLoaded } from './useSeedWhenLoaded';

describe('useSeedWhenLoaded', () => {
  it('does not seed while the source is absent, then seeds exactly once', () => {
    const seed = vi.fn();
    const { rerender } = renderHook(({ source }) => useSeedWhenLoaded(source, seed), {
      initialProps: { source: null as string | null },
    });

    expect(seed).not.toHaveBeenCalled();

    rerender({ source: 'hello' });
    expect(seed).toHaveBeenCalledTimes(1);
    expect(seed).toHaveBeenCalledWith('hello');

    // Subsequent renders with the same source must NOT re-seed.
    rerender({ source: 'hello' });
    rerender({ source: 'hello' });
    expect(seed).toHaveBeenCalledTimes(1);
  });
});
