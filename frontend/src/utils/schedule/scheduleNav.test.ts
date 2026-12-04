import { describe, it, expect } from 'vitest';
import { buildEditOccasionUrl } from './scheduleNav';

describe('buildEditOccasionUrl', () => {
  it('builds a bare edit URL when no fields are provided', () => {
    expect(buildEditOccasionUrl({})).toBe('/schedule/edit');
  });

  it('encodes returnTo and adds occasionId when editing an existing occasion', () => {
    expect(buildEditOccasionUrl({ occasionId: '42', returnTo: '/schedule' })).toBe(
      '/schedule/edit?occasionId=42&returnTo=%2Fschedule',
    );
  });

  it('includes the time-prefill fields for a new occasion', () => {
    // Only `returnTo` is percent-encoded (it carries `?`/`&`); the date/time
    // fields contain no reserved chars and are emitted raw — matching the
    // original `navigate()` URL construction byte-for-byte.
    expect(
      buildEditOccasionUrl({
        returnTo: '/schedule?week=2026-09-01',
        start: '2026-09-01',
        end: '2026-09-02',
        startTime: '6:00 AM',
        endTime: '7:00 AM',
      }),
    ).toBe(
      '/schedule/edit?returnTo=%2Fschedule%3Fweek%3D2026-09-01&start=2026-09-01&end=2026-09-02' +
        '&startTime=6:00 AM&endTime=7:00 AM',
    );
  });

  it('omits undefined fields', () => {
    expect(buildEditOccasionUrl({ occasionId: '7' })).toBe('/schedule/edit?occasionId=7');
  });
});
