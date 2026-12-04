import { describe, it, expect } from 'vitest';
import {
  MONTH_NAMES,
  getMonthGridDates,
  getMonthLabel,
  shiftMonth,
  shiftYear,
  eventsByDate,
  occasionsByMonth,
} from './monthYear';
import type { Occasion, TimeEvent } from '../../types';

function ev(date: string): TimeEvent {
  return {
    id: `e-${date}`,
    occasionId: '1',
    title: 'T',
    description: '',
    date,
    startHour: 9,
    startMinute: 0,
    endHour: 10,
    endMinute: 0,
  };
}

function occ(start: string, end: string): Occasion {
  return {
    id: '1',
    title: 'T',
    description: '',
    location: '',
    startAt: start,
    endAt: end,
    createdAt: '',
    updatedAt: '',
  };
}

describe('MONTH_NAMES', () => {
  it('has 12 entries starting in January', () => {
    expect(MONTH_NAMES).toHaveLength(12);
    expect(MONTH_NAMES[0]).toBe('January');
    expect(MONTH_NAMES[11]).toBe('December');
  });
});

describe('getMonthGridDates', () => {
  it('returns 42 dates (six full weeks)', () => {
    expect(getMonthGridDates(2026, 6)).toHaveLength(42);
  });

  it('starts on a Sunday and ends on a Saturday', () => {
    const dates = getMonthGridDates(2026, 6);
    expect(dates[0].getDay()).toBe(0);
    expect(dates[dates.length - 1].getDay()).toBe(6);
  });

  it('includes the first of the requested month', () => {
    const hasFirst = getMonthGridDates(2026, 6).some(
      (d) => d.getFullYear() === 2026 && d.getMonth() === 6 && d.getDate() === 1,
    );
    expect(hasFirst).toBe(true);
  });
});

describe('getMonthLabel', () => {
  it('formats as "Month Year"', () => {
    expect(getMonthLabel(2026, 6)).toBe('July 2026');
  });
});

describe('shiftMonth', () => {
  it('steps within the year', () => {
    expect(shiftMonth(2026, 6, -1)).toEqual({ year: 2026, month: 5 });
    expect(shiftMonth(2026, 6, 1)).toEqual({ year: 2026, month: 7 });
  });

  it('carries into the next/previous year at the boundaries', () => {
    expect(shiftMonth(2026, 11, 1)).toEqual({ year: 2027, month: 0 });
    expect(shiftMonth(2026, 0, -1)).toEqual({ year: 2025, month: 11 });
  });
});

describe('shiftYear', () => {
  it('steps by the given number of years', () => {
    expect(shiftYear(2026, 1)).toBe(2027);
    expect(shiftYear(2026, -1)).toBe(2025);
  });
});

describe('eventsByDate', () => {
  it('groups events by their date string', () => {
    const map = eventsByDate([ev('2026-07-01'), ev('2026-07-01'), ev('2026-07-02')]);
    expect(map['2026-07-01']).toHaveLength(2);
    expect(map['2026-07-02']).toHaveLength(1);
    expect(Object.keys(map)).toHaveLength(2);
  });

  it('returns an empty object for no events', () => {
    expect(eventsByDate([])).toEqual({});
  });
});

describe('occasionsByMonth', () => {
  it('counts an occasion once per month it spans, in the requested year', () => {
    const counts = occasionsByMonth(
      [
        occ('2026-07-01T10:00:00', '2026-07-15T10:00:00'), // July only
        occ('2026-06-20T10:00:00', '2026-07-10T10:00:00'), // June + July
        occ('2025-07-01T10:00:00', '2025-07-15T10:00:00'), // wrong year
      ],
      2026,
    );
    expect(counts).toHaveLength(12);
    expect(counts[6]).toBe(2); // both July occurrences
    expect(counts[5]).toBe(1); // the June-July span
    expect(counts[0]).toBe(0);
  });

  it('returns all zeros when nothing falls in the year', () => {
    const counts = occasionsByMonth([occ('2025-01-01T00:00:00', '2025-01-02T00:00:00')], 2026);
    expect(counts.every((c) => c === 0)).toBe(true);
  });
});
