import { describe, expect, it } from 'vitest';
import { readableTextOn } from './subjectColor';

describe('readableTextOn', () => {
  it('picks white text on dark colors', () => {
    expect(readableTextOn('#1e40af')).toBe('#ffffff');
    expect(readableTextOn('#3b82f6')).toBe('#ffffff');
  });

  it('picks ink text on light colors', () => {
    expect(readableTextOn('#fde68a')).toBe('#1f2937');
    expect(readableTextOn('#ffffff')).toBe('#1f2937');
  });

  it('handles 3-digit hex', () => {
    expect(readableTextOn('#fff')).toBe('#1f2937');
    expect(readableTextOn('#000')).toBe('#ffffff');
  });

  it('returns undefined for missing/unparseable values', () => {
    expect(readableTextOn(undefined)).toBeUndefined();
    expect(readableTextOn('red')).toBeUndefined();
    expect(readableTextOn('#zzz')).toBeUndefined();
  });
});
