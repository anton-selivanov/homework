import { describe, it, expect } from 'vitest';
import { staffLabel } from './names';

describe('staffLabel', () => {
  const withNick = { id: 1, username: 'Carol', nickname: 'Car', role: 'EDITOR' };
  const noNick = { id: 2, username: 'reader', nickname: null, role: 'READER' };

  it('shows the username by default', () => {
    expect(staffLabel(withNick, 'DEFAULT')).toBe('Carol');
    expect(staffLabel(withNick, undefined)).toBe('Carol');
    expect(staffLabel(withNick, null)).toBe('Carol');
  });

  it('shows the username in USERNAMES mode', () => {
    expect(staffLabel(withNick, 'USERNAMES')).toBe('Carol');
  });

  it('shows the nickname in NICKNAMES mode', () => {
    expect(staffLabel(withNick, 'NICKNAMES')).toBe('Car');
  });

  it('falls back to the username in NICKNAMES mode when there is no nickname', () => {
    expect(staffLabel(noNick, 'NICKNAMES')).toBe('reader');
  });
});
