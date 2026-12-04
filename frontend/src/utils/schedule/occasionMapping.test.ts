import { describe, it, expect } from 'vitest';
import { occasionToTimeEvents } from './occasionMapping';
import type { Occasion } from '../../types';

function occasion(partial: Partial<Occasion> & { startAt: string; endAt: string }): Occasion {
  return {
    id: '1',
    title: 'T',
    description: '',
    location: '',
    color: '#111',
    createdAt: '',
    updatedAt: '',
    ...partial,
  };
}

describe('occasionToTimeEvents', () => {
  it('returns [] when start/end are missing', () => {
    const o = occasion({ startAt: '', endAt: '' });
    expect(occasionToTimeEvents(o)).toEqual([]);
  });

  it('produces one event per day for a multi-day occasion', () => {
    const o = occasion({
      startAt: '2026-07-12T09:00:00',
      endAt: '2026-07-14T18:00:00',
    });
    const events = occasionToTimeEvents(o);
    expect(events).toHaveLength(3);
    expect(events.map((e) => e.date)).toEqual(['2026-07-12', '2026-07-13', '2026-07-14']);
  });

  it('clamps the first day start hour to grid minimum when earlier than 06:00 (minute preserved)', () => {
    const o = occasion({
      startAt: '2026-07-12T03:30:00',
      endAt: '2026-07-12T20:00:00',
    });
    const [ev] = occasionToTimeEvents(o);
    // Hour clamped up to 6, minute preserved from real time.
    expect(ev.startHour).toBe(6);
    expect(ev.startMinute).toBe(30);
    expect(ev.realStartHour).toBe(3);
    expect(ev.realStartMinute).toBe(30);
  });

  it('clamps the last day end hour to grid maximum when later than 19:00 (minute preserved)', () => {
    const o = occasion({
      startAt: '2026-07-12T05:00:00',
      endAt: '2026-07-12T21:15:00',
    });
    const [ev] = occasionToTimeEvents(o);
    expect(ev.endHour).toBe(19);
    expect(ev.endMinute).toBe(15);
    expect(ev.realEndHour).toBe(21);
    expect(ev.realEndMinute).toBe(15);
  });

  it('middle days span the full grid window', () => {
    const o = occasion({
      startAt: '2026-07-10T09:00:00',
      endAt: '2026-07-12T18:00:00',
    });
    const events = occasionToTimeEvents(o);
    const middle = events[1];
    expect(middle.startHour).toBe(6);
    expect(middle.startMinute).toBe(0);
    expect(middle.endHour).toBe(19);
    expect(middle.endMinute).toBe(59);
  });
});
