import { describe, it, expect } from 'vitest';
import {
  toLocalDateComponents,
  formatLocalDate,
  formatLocalTime,
  amPmTo24h,
  getWeekStartStr,
  localDateStr,
  localToIso,
  formatHourMinute,
  dateTimeFieldToIso,
} from './timezone';

describe('localDateStr', () => {
  it('returns the local YYYY-MM-DD for a Date', () => {
    const d = new Date(2026, 6, 5); // July 5, 2026 (local)
    expect(localDateStr(d)).toBe('2026-07-05');
  });

  it("defaults to today's local date", () => {
    const now = new Date();
    expect(localDateStr()).toBe(localDateStr(now));
  });
});

describe('localToIso', () => {
  it('builds a zero-padded API datetime preserving the local date and time', () => {
    const iso = localToIso('2026-07-19', 9, 0);
    expect(iso).toMatch(/^2026-07-19T09:00:00[+-]\d{2}:\d{2}$/);
  });

  it('pads single-digit hours and minutes', () => {
    const iso = localToIso('2026-12-03', 13, 30);
    expect(iso).toMatch(/^2026-12-03T13:30:00[+-]\d{2}:\d{2}$/);
  });

  it("always carries a numeric UTC offset (never a bare 'Z')", () => {
    expect(localToIso('2026-01-01', 0, 0)).toMatch(/[+-]\d{2}:\d{2}$/);
  });
});

describe('toLocalDateComponents', () => {
  it('falls back to today at 08:00 when input is empty', () => {
    const { date, time } = toLocalDateComponents(null);
    expect(time).toBe('08:00');
    expect(date).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  });

  it('falls back when the input is unparseable', () => {
    const { date, time } = toLocalDateComponents('not-a-date');
    expect(time).toBe('08:00');
    expect(date).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  });

  it('returns zero-padded date and time for a valid ISO string', () => {
    const { date, time } = toLocalDateComponents('2026-07-12T09:05:00Z');
    expect(date).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    expect(time).toMatch(/^\d{2}:\d{2}$/);
  });
});

describe('formatLocalDate', () => {
  it('returns an em dash when absent', () => {
    expect(formatLocalDate(null)).toBe('—');
  });

  it('returns an em dash when unparseable', () => {
    expect(formatLocalDate('nope')).toBe('—');
  });

  it('formats a valid date with year, month, day', () => {
    const out = formatLocalDate('2026-07-12T00:00:00Z');
    expect(out).toMatch(/2026/);
  });
});

describe('formatLocalTime', () => {
  it('returns an em dash when absent', () => {
    expect(formatLocalTime(undefined)).toBe('—');
  });

  it('formats a valid time as HH:MM', () => {
    const out = formatLocalTime('2026-07-12T14:30:00Z');
    expect(out).toMatch(/\d{1,2}:\d{2}/);
  });
});

describe('amPmTo24h', () => {
  it('AM hours stay the same (except 12 AM → 00)', () => {
    expect(amPmTo24h('09', '00', 'AM')).toBe('09:00');
    expect(amPmTo24h('12', '00', 'AM')).toBe('00:00');
  });

  it('PM hours add 12 (except 12 PM stays 12)', () => {
    expect(amPmTo24h('01', '30', 'PM')).toBe('13:30');
    expect(amPmTo24h('12', '00', 'PM')).toBe('12:00');
  });
});

describe('getWeekStartStr', () => {
  const ref = new Date(2026, 6, 15); // a fixed LOCAL date (July 15, 2026)

  it('returns a valid YYYY-MM-DD string', () => {
    expect(getWeekStartStr(ref)).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  });

  it('maps to the local Sunday of the same week (timezone-independent)', () => {
    const sunday = getWeekStartStr(ref);
    expect(new Date(sunday + 'T00:00:00').getDay()).toBe(0);
  });

  it('is idempotent: a week-start maps to itself', () => {
    const sunday = getWeekStartStr(ref);
    expect(getWeekStartStr(new Date(sunday + 'T00:00:00'))).toBe(sunday);
  });

  it('defaults to the current week', () => {
    expect(getWeekStartStr()).toBe(getWeekStartStr(new Date()));
  });
});

describe('formatHourMinute', () => {
  it('zero-pads single-digit hours and minutes', () => {
    expect(formatHourMinute(9, 5)).toBe('09:05');
  });

  it('passes through already-padded values', () => {
    expect(formatHourMinute(14, 30)).toBe('14:30');
  });
});

describe('dateTimeFieldToIso', () => {
  it('converts a 12-hour field to an ISO-8601 API datetime with an offset', () => {
    const iso = dateTimeFieldToIso({ date: '2026-07-19', time: '09:00', period: 'AM' });
    expect(iso).toMatch(/^2026-07-19T09:00:00[+-]\d{2}:\d{2}$/);
  });

  it('maps a 12-hour PM field to the 24-hour hour', () => {
    const iso = dateTimeFieldToIso({ date: '2026-07-19', time: '01:30', period: 'PM' });
    expect(iso).toMatch(/^2026-07-19T13:30:00[+-]\d{2}:\d{2}$/);
  });
});
