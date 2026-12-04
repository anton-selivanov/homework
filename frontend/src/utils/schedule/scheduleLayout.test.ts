import { describe, it, expect } from 'vitest';
import {
  HOURS,
  GRID_HEIGHT,
  HOUR_PX,
  getWeekDates,
  eventsOverlap,
  getEventLayout,
  getEventStyle,
  clickYToHour,
  shiftWeek,
  createDraftEvent,
  DEFAULT_OCCASION_COLOR,
} from './scheduleLayout';
import { localDateStr, getWeekStartStr } from '../timezone';
import type { TimeEvent } from '../../types';

function ev(partial: Partial<TimeEvent> & { id: string }): TimeEvent {
  return {
    occasionId: '1',
    title: 'T',
    description: '',
    date: '2026-07-12',
    startHour: 9,
    startMinute: 0,
    endHour: 10,
    endMinute: 0,
    ...partial,
  };
}

describe('grid constants', () => {
  it('spans 14 hours from 06:00', () => {
    expect(HOURS).toHaveLength(14);
    expect(HOURS[0]).toBe(6);
    expect(HOURS[13]).toBe(19);
  });

  it('hour pixel height is consistent with grid height', () => {
    expect(GRID_HEIGHT / HOURS.length).toBe(HOUR_PX);
  });
});

describe('createDraftEvent', () => {
  it('builds a blank 1-hour draft on the clicked slot', () => {
    const draft = createDraftEvent('2026-07-12', 9);
    expect(draft.date).toBe('2026-07-12');
    expect(draft.startHour).toBe(9);
    expect(draft.startMinute).toBe(0);
    expect(draft.endHour).toBe(10);
    expect(draft.endMinute).toBe(0);
    // Unsaved: no occasion yet, empty fields, and the shared default color.
    expect(draft.occasionId).toBe('');
    expect(draft.title).toBe('');
    expect(draft.description).toBe('');
    expect(draft.location).toBe('');
    expect(draft.color).toBe(DEFAULT_OCCASION_COLOR);
    // A stable, non-empty client id is assigned.
    expect(draft.id).toBeTruthy();
  });

  it('produces a different id for each draft', () => {
    expect(createDraftEvent('2026-07-12', 9).id).not.toBe(createDraftEvent('2026-07-12', 9).id);
  });
});

describe('getWeekDates', () => {
  it('returns 7 consecutive days starting on Sunday', () => {
    const dates = getWeekDates(new Date(2026, 6, 14));
    expect(dates).toHaveLength(7);
    expect(dates[0].getDay()).toBe(0);
    expect(dates[0].getDate()).toBe(12);
  });
});

describe('eventsOverlap', () => {
  const a = ev({ id: 'a', startHour: 9, endHour: 11 });
  const b = ev({ id: 'b', startHour: 10, endHour: 12 });
  const c = ev({ id: 'c', startHour: 11, endHour: 12 });
  const d = ev({ id: 'd', startHour: 12, endHour: 13 });

  it('true when ranges intersect', () => {
    expect(eventsOverlap(a, b)).toBe(true);
  });

  it('false when they only touch at a boundary', () => {
    expect(eventsOverlap(a, c)).toBe(false);
  });

  it('false when fully disjoint', () => {
    expect(eventsOverlap(a, d)).toBe(false);
  });
});

describe('getEventLayout', () => {
  it('returns an empty map for no events', () => {
    expect(getEventLayout([]).size).toBe(0);
  });

  it('assigns overlapping events to different columns', () => {
    const a = ev({ id: 'a', startHour: 9, endHour: 11 });
    const b = ev({ id: 'b', startHour: 10, endHour: 12 });
    const layout = getEventLayout([a, b]);
    expect(layout.get('a')!.col).not.toBe(layout.get('b')!.col);
    // The second (later-placed) event knows the full column count.
    expect(layout.get('b')!.totalCols).toBe(2);
  });

  it('reuses a column for non-overlapping events', () => {
    const a = ev({ id: 'a', startHour: 9, endHour: 10 });
    const b = ev({ id: 'b', startHour: 11, endHour: 12 });
    const layout = getEventLayout([a, b]);
    expect(layout.get('a')!.col).toBe(0);
    expect(layout.get('b')!.col).toBe(0);
    expect(layout.get('a')!.totalCols).toBe(1);
  });
});

describe('getEventStyle', () => {
  it('computes top and height from time', () => {
    const s = getEventStyle(
      ev({ id: 'x', startHour: 7, startMinute: 0, endHour: 9, endMinute: 0 }),
    );
    expect(s.top).toBe(`${HOUR_PX}px`);
    expect(s.height).toBe(`${2 * HOUR_PX - 2}px`);
  });

  it('full-width style when no layout info is given', () => {
    const s = getEventStyle(ev({ id: 'x' }));
    expect(s.left).toBe('4px');
    expect(s.right).toBe('4px');
  });

  it('column style divides width across columns', () => {
    const s = getEventStyle(ev({ id: 'x' }), { col: 1, totalCols: 2 });
    // Two columns with 0.5% gap on each side → (100 - 1) / 2 = 49.5%
    expect(s.width).toBe('49.5%');
    expect(s.left).toBe('50%');
  });
});

describe('clickYToHour', () => {
  it('maps y=0 to 06:00', () => {
    expect(clickYToHour(0)).toBe(6);
  });
  it('maps one hour down to 07:00', () => {
    expect(clickYToHour(HOUR_PX)).toBe(7);
  });
});

describe('date helpers', () => {
  it('localDateStr produces YYYY-MM-DD from a local date', () => {
    expect(localDateStr(new Date(2026, 6, 12))).toBe('2026-07-12');
  });

  it('getWeekStartStr returns the Sunday of the week', () => {
    expect(getWeekStartStr(new Date(2026, 6, 14))).toBe('2026-07-12');
  });

  it('shiftWeek moves by the given number of weeks', () => {
    expect(shiftWeek('2026-07-12', 1)).toBe('2026-07-19');
    expect(shiftWeek('2026-07-12', -1)).toBe('2026-07-05');
  });
});
